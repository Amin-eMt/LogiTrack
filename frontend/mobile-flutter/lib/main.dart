import 'dart:convert';
import 'dart:io';
import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_appauth/flutter_appauth.dart';

import 'device_location.dart';
import 'session_claims.dart';
import 'api_errors.dart';
import 'mobile_ui.dart';
import 'registration_page.dart';
import 'shipment_marketplace.dart';

const issuer = String.fromEnvironment(
  'KEYCLOAK_ISSUER',
  defaultValue: 'http://localhost:8180/realms/logitrack',
);
const gateway = String.fromEnvironment(
  'GATEWAY_URL',
  defaultValue: 'http://localhost:5000',
);
const redirectUri = 'com.logitrack.mobile:/oauth2redirect';

class SessionExpired implements Exception {
  const SessionExpired();
}

void main() => runApp(const LogiTrackApp());

class LogiTrackApp extends StatelessWidget {
  const LogiTrackApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'LogiTrack',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: teal, primary: teal),
      useMaterial3: true,
      scaffoldBackgroundColor: const Color(0xfff3f6f8),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(10),
          borderSide: const BorderSide(color: border),
        ),
      ),
      cardTheme: CardThemeData(
        color: Colors.white,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: const BorderSide(color: border),
        ),
      ),
    ),
    home: const LoginPage(),
  );
}

class LoginPage extends StatefulWidget {
  const LoginPage({super.key});

  @override
  State<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends State<LoginPage> {
  final _auth = const FlutterAppAuth();
  String? _accessToken;
  String? _idToken;
  SessionClaims? _claims;
  String _message = '';
  bool _busy = false;

  Future<void> _openRegistration(RegistrationActor actor) async {
    final login = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => RegistrationPage(
          actor: actor,
          endpoint: '$gateway/api/registrations',
        ),
      ),
    );
    if (mounted && login == true) await _login();
  }

  Future<void> _login() async {
    setState(() {
      _busy = true;
      _message = '';
    });
    try {
      final result = await _auth.authorizeAndExchangeCode(
        AuthorizationTokenRequest(
          'logitrack-mobile',
          redirectUri,
          issuer: issuer,
          scopes: const ['openid', 'profile', 'email'],
          allowInsecureConnections: kDebugMode,
        ),
      );
      if (mounted) {
        final token = result.accessToken;
        final claims = token == null
            ? null
            : SessionClaims.fromAccessToken(token);
        final allowed = claims?.isClient == true || claims?.isCarrier == true;
        setState(() {
          _accessToken = allowed ? token : null;
          _idToken = allowed ? result.idToken : null;
          _claims = allowed ? claims : null;
          _tab = claims?.isCarrier == true ? -1 : 0;
          _message = !allowed
              ? 'Cette application est réservée aux expéditeurs et transporteurs.'
              : 'Connexion réussie.';
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() => _message = 'Connexion annulée ou impossible.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _logout() async {
    setState(() => _busy = true);
    try {
      if (_idToken != null) {
        await _auth.endSession(
          EndSessionRequest(
            issuer: issuer,
            idTokenHint: _idToken,
            postLogoutRedirectUrl: redirectUri,
            allowInsecureConnections: kDebugMode,
          ),
        );
      }
      if (mounted) setState(() => _message = 'Déconnexion réussie.');
    } catch (_) {
      if (mounted) setState(() => _message = 'Session locale effacée.');
    } finally {
      if (mounted) {
        setState(() {
          _accessToken = null;
          _idToken = null;
          _claims = null;
          _busy = false;
        });
      }
    }
  }

  Future<dynamic> _api(
    String path, {
    Map<String, dynamic>? body,
    String method = 'GET',
  }) async {
    final client = HttpClient();
    client.connectionTimeout = const Duration(seconds: 10);
    try {
      final uri = Uri.parse('$gateway$path');
      final request = await client.openUrl(method, uri);
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $_accessToken',
      );
      if (body != null) {
        request.headers.contentType = ContentType.json;
        request.write(jsonEncode(body));
      }
      final response = await request.close().timeout(
        const Duration(seconds: 20),
      );
      final content = await utf8.decoder
          .bind(response)
          .join()
          .timeout(const Duration(seconds: 20));
      if (response.statusCode == 401) throw const SessionExpired();
      if (response.statusCode < 200 || response.statusCode >= 300) {
        throw ApiFailure(response.statusCode);
      }
      return content.isEmpty ? null : jsonDecode(content);
    } finally {
      client.close(force: true);
    }
  }

  final _shipment = TextEditingController();
  final _latitude = TextEditingController();
  final _longitude = TextEditingController();
  final _incidentDescription = TextEditingController();
  String _incidentType = 'BREAKDOWN';
  int _tab = -1;
  String? _activeShipment;
  List<Map<String, dynamic>> _notifications = [];
  int _notificationPage = 0;
  int _notificationTotal = 0;
  static const _pageSize = 20;
  final _location = DeviceLocation();

  @override
  void dispose() {
    _shipment.dispose();
    _latitude.dispose();
    _longitude.dispose();
    _incidentDescription.dispose();
    super.dispose();
  }

  Future<void> _perform(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _message = '';
    });
    try {
      await action();
    } on SessionExpired {
      if (mounted) {
        setState(() {
          _accessToken = _idToken = null;
          _claims = null;
          _activeShipment = null;
          _notifications = [];
          _tab = 0;
          _message = 'Session expirée. Connectez-vous à nouveau.';
        });
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _message = switch (error.code) {
            'location_denied' =>
              'Autorisez la localisation pour envoyer une position.',
            'location_disabled' => 'Activez la localisation du téléphone.',
            'location_timeout' =>
              'Position introuvable. Réessayez à l’extérieur.',
            _ => 'La localisation est indisponible sur cet appareil.',
          },
        );
      }
    } on ApiFailure catch (error) {
      if (mounted) setState(() => _message = error.message);
    } on TimeoutException {
      if (mounted) {
        setState(() => _message = 'Le service ne répond pas. Réessayez.');
      }
    } on SocketException {
      if (mounted) {
        setState(() => _message = 'Connexion à la passerelle impossible.');
      }
    } on HttpException {
      if (mounted) {
        setState(() => _message = 'La communication avec le service a échoué.');
      }
    } catch (_) {
      if (mounted) {
        setState(() => _message = 'Service inaccessible ou réponse invalide.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _startMission() async {
    final id = _shipment.text.trim();
    if (!RegExp(
      r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$',
    ).hasMatch(id)) {
      setState(
        () => _message = 'Saisissez un identifiant d’expédition valide.',
      );
      return;
    }
    await _perform(() async {
      await _api('/api/tracking/$id/start', method: 'POST');
      if (mounted) {
        setState(() {
          _activeShipment = id;
          _message = 'Mission démarrée.';
        });
      }
    });
  }

  Future<void> _sendPosition() async {
    final lat = double.tryParse(_latitude.text.replaceAll(',', '.'));
    final lon = double.tryParse(_longitude.text.replaceAll(',', '.'));
    if (_activeShipment == null ||
        lat == null ||
        lon == null ||
        !lat.isFinite ||
        !lon.isFinite ||
        lat.abs() > 90 ||
        lon.abs() > 180) {
      setState(() => _message = 'Latitude ou longitude invalide.');
      return;
    }
    await _perform(() async {
      await _api(
        '/api/tracking/$_activeShipment/positions',
        method: 'POST',
        body: {
          'latitude': lat,
          'longitude': lon,
          'measuredAtUtc': DateTime.now().toUtc().toIso8601String(),
        },
      );
      if (mounted) setState(() => _message = 'Position envoyée.');
    });
  }

  Future<void> _sendDevicePosition() async {
    final shipment = _activeShipment;
    if (shipment == null) return;
    await _perform(() async {
      final position = await _location.currentPosition();
      await _api(
        '/api/tracking/$shipment/positions',
        method: 'POST',
        body: position.toTrackingPayload(),
      );
      if (mounted) setState(() => _message = 'Position du téléphone envoyée.');
    });
  }

  Future<void> _reportIncident() async {
    final shipment = _activeShipment;
    final description = _incidentDescription.text.trim();
    if (shipment == null) return;
    if (description.isEmpty || description.length > 2000) {
      setState(() => _message = 'Décrivez l’incident (1 à 2000 caractères).');
      return;
    }
    await _perform(() async {
      final result = await _api(
        '/api/incidents',
        method: 'POST',
        body: {
          'shipmentId': shipment,
          'type': _incidentType,
          'description': description,
        },
      );
      if (mounted) {
        setState(() {
          _incidentDescription.clear();
          final id = result is Map<String, dynamic> ? result['id'] : null;
          _message = id is String
              ? 'Incident signalé · $id'
              : 'Incident signalé.';
        });
      }
    });
  }

  Future<void> _loadNotifications() => _perform(() async {
    final result = await _api(
      '/api/notifications?page=$_notificationPage&size=$_pageSize',
    );
    if (result is! Map<String, dynamic> || result['items'] is! List) {
      throw const FormatException('Format de notifications invalide');
    }
    if (mounted) {
      setState(() {
        _notifications = (result['items'] as List)
            .whereType<Map<String, dynamic>>()
            .toList();
        _notificationTotal = result['totalItems'] is int
            ? result['totalItems'] as int
            : _notifications.length;
        _message = _notifications.isEmpty
            ? 'Aucune notification.'
            : 'Notifications actualisées.';
      });
    }
  });

  Future<void> _markRead(String id) => _perform(() async {
    await _api('/api/notifications/$id/read', method: 'PUT');
    if (mounted) {
      setState(() {
        _notifications = _notifications
            .map(
              (item) => item['id'] == id
                  ? {
                      ...item,
                      'readAt': DateTime.now().toUtc().toIso8601String(),
                    }
                  : item,
            )
            .toList();
        _message = 'Notification marquée comme lue.';
      });
    }
  });

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      backgroundColor: navy,
      foregroundColor: Colors.white,
      toolbarHeight: 70,
      title: const Row(
        children: [
          BrandMark(),
          SizedBox(width: 12),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'LogiTrack',
                style: TextStyle(fontSize: 21, fontWeight: FontWeight.w700),
              ),
              Text(
                'Transport routier',
                style: TextStyle(fontSize: 12, color: Color(0xff9cb5c2)),
              ),
            ],
          ),
        ],
      ),
      actions: [
        if (_accessToken != null)
          IconButton(
            onPressed: _busy
                ? null
                : () async {
                    await _logout();
                    if (mounted) {
                      setState(() {
                        _activeShipment = null;
                        _notifications = [];
                        _notificationPage = _notificationTotal = 0;
                        _tab = -1;
                      });
                    }
                  },
            icon: const Icon(Icons.logout),
            tooltip: 'Déconnexion',
          ),
      ],
    ),
    body: SafeArea(
      child: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 620),
          child: ListView(
            padding: const EdgeInsets.fromLTRB(18, 22, 18, 28),
            children: [
              const Text(
                'PORTAIL LOGITRACK',
                style: TextStyle(
                  color: teal,
                  fontSize: 11,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 1.2,
                ),
              ),
              const SizedBox(height: 16),
              if (_accessToken == null || _tab == -1) ...[
                const PortalHero(),
                const SizedBox(height: 24),
              ],
              if (_accessToken == null) ...[
                PortalCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        'Espace chauffeur',
                        style: Theme.of(context).textTheme.headlineMedium,
                      ),
                      const Text(
                        'Accédez à vos missions et transmettez votre position.',
                      ),
                      const SizedBox(height: 24),
                      FilledButton(
                        onPressed: _busy ? null : _login,
                        child: const Text('Se connecter'),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 22),
                const Text(
                  'Nouveau sur LogiTrack?',
                  style: TextStyle(
                    color: ink,
                    fontSize: 21,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 12),
                PortalFeature(
                  icon: Icons.person_outline,
                  title: 'Inscription expéditeur',
                  description: 'Créer un compte pour publier des demandes.',
                  onTap: () => _openRegistration(RegistrationActor.client),
                ),
                const SizedBox(height: 10),
                PortalFeature(
                  icon: Icons.local_shipping_outlined,
                  title: 'Inscription transporteur',
                  description: 'Créer un compte et enregistrer votre véhicule.',
                  onTap: () => _openRegistration(RegistrationActor.carrier),
                ),
              ] else if (_tab == -1) ...[
                const Text(
                  'VOS FONCTIONNALITÉS',
                  style: TextStyle(
                    color: teal,
                    fontSize: 11,
                    fontWeight: FontWeight.w800,
                    letterSpacing: 1.2,
                  ),
                ),
                const SizedBox(height: 6),
                const Text(
                  'Espace de travail',
                  style: TextStyle(
                    color: ink,
                    fontSize: 27,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 16),
                PortalFeature(
                  icon: Icons.search_outlined,
                  title: 'Demandes de transport',
                  description: 'Parcourir les trajets et envoyer une offre.',
                  onTap: () => setState(() {
                    _tab = 0;
                    _message = '';
                  }),
                ),
                const SizedBox(height: 10),
                PortalFeature(
                  icon: Icons.route_outlined,
                  title: 'Mission de transport',
                  description:
                      'Démarrer une mission et envoyer votre position.',
                  onTap: () => setState(() {
                    _tab = 0;
                    _message = '';
                  }),
                ),
                const SizedBox(height: 12),
                PortalFeature(
                  icon: Icons.notifications_outlined,
                  title: 'Notifications',
                  description: 'Consulter les messages de votre compte.',
                  color: const Color(0xff6743a2),
                  background: const Color(0xffede3fc),
                  onTap: () {
                    setState(() {
                      _tab = 1;
                      _message = '';
                    });
                    _loadNotifications();
                  },
                ),
              ] else if (_tab == 0 && _claims != null) ...[
                ShipmentMarketplace(
                  gateway: gateway,
                  accessToken: _accessToken!,
                  subject: _claims!.subject,
                  isCarrier: _claims!.isCarrier,
                  onOpenMission: (shipmentId) => setState(() {
                    _tab = 1;
                    _shipment.text = shipmentId;
                    _message = 'Expédition sélectionnée. Démarrez la mission quand le chauffeur est prêt.';
                  }),
                ),
              ] else if (_tab == 1 && _claims?.isCarrier == true) ...[
                Text(
                  'Mission de transport',
                  style: const TextStyle(
                    color: ink,
                    fontSize: 27,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 16),
                PortalCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      if (_activeShipment == null)
                        TextField(
                          controller: _shipment,
                          decoration: const InputDecoration(
                            labelText: 'Identifiant de l’expédition',
                            border: OutlineInputBorder(),
                          ),
                        ),
                      const SizedBox(height: 12),
                      if (_activeShipment == null)
                        FilledButton(
                          onPressed: _busy ? null : _startMission,
                          child: const Text('Démarrer la mission'),
                        ),
                      if (_activeShipment != null) ...[
                        Text('Mission active · $_activeShipment'),
                        OutlinedButton(
                          onPressed: _busy
                              ? null
                              : () => setState(() {
                                  _activeShipment = null;
                                  _shipment.clear();
                                  _message = '';
                                }),
                          child: const Text('Quitter cet affichage'),
                        ),
                        const SizedBox(height: 24),
                        Text(
                          'Position GPS',
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                        const Text(
                          'La position est envoyée uniquement lorsque vous appuyez sur le bouton.',
                        ),
                        FilledButton.icon(
                          onPressed: _busy ? null : _sendDevicePosition,
                          icon: const Icon(Icons.my_location),
                          label: const Text('Envoyer ma position'),
                        ),
                        ExpansionTile(
                          title: const Text(
                            'Coordonnées manuelles pour les essais',
                          ),
                          children: [
                            TextField(
                              controller: _latitude,
                              keyboardType:
                                  const TextInputType.numberWithOptions(
                                    decimal: true,
                                    signed: true,
                                  ),
                              decoration: const InputDecoration(
                                labelText: 'Latitude',
                              ),
                            ),
                            TextField(
                              controller: _longitude,
                              keyboardType:
                                  const TextInputType.numberWithOptions(
                                    decimal: true,
                                    signed: true,
                                  ),
                              decoration: const InputDecoration(
                                labelText: 'Longitude',
                              ),
                            ),
                            const SizedBox(height: 12),
                            FilledButton(
                              onPressed: _busy ? null : _sendPosition,
                              child: const Text('Envoyer ces coordonnées'),
                            ),
                          ],
                        ),
                        const SizedBox(height: 20),
                        Text(
                          'Signaler un incident',
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                        const SizedBox(height: 8),
                        const Text(
                          'Le signalement est réservé au chauffeur affecté à cette mission active.',
                        ),
                        const SizedBox(height: 12),
                        DropdownButtonFormField<String>(
                          initialValue: _incidentType,
                          decoration: const InputDecoration(
                            labelText: 'Type d’incident',
                            border: OutlineInputBorder(),
                          ),
                          items: const [
                            DropdownMenuItem(
                              value: 'BREAKDOWN',
                              child: Text('Panne'),
                            ),
                            DropdownMenuItem(
                              value: 'DELAY',
                              child: Text('Retard'),
                            ),
                            DropdownMenuItem(
                              value: 'DAMAGED_GOODS',
                              child: Text('Marchandise endommagée'),
                            ),
                            DropdownMenuItem(
                              value: 'OTHER',
                              child: Text('Autre'),
                            ),
                          ],
                          onChanged: _busy
                              ? null
                              : (value) {
                                  if (value != null) {
                                    setState(() => _incidentType = value);
                                  }
                                },
                        ),
                        const SizedBox(height: 12),
                        TextField(
                          controller: _incidentDescription,
                          minLines: 3,
                          maxLines: 5,
                          maxLength: 2000,
                          decoration: const InputDecoration(
                            labelText: 'Description',
                            hintText: 'Décrivez ce qui s’est passé…',
                            border: OutlineInputBorder(),
                            alignLabelWithHint: true,
                          ),
                        ),
                        const SizedBox(height: 8),
                        FilledButton.icon(
                          onPressed: _busy ? null : _reportIncident,
                          icon: const Icon(Icons.warning_amber_rounded),
                          label: const Text('Envoyer le signalement'),
                        ),
                      ],
                    ],
                  ),
                ),
              ] else ...[
                Text(
                  'Notifications',
                  style: Theme.of(context).textTheme.headlineSmall,
                ),
                OutlinedButton(
                  onPressed: _busy ? null : _loadNotifications,
                  child: const Text('Actualiser'),
                ),
                for (final item in _notifications)
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${item['title'] ?? 'Notification'}',
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                          Text('${item['body'] ?? ''}'),
                          if (item['readAt'] == null && item['id'] is String)
                            TextButton(
                              onPressed: _busy
                                  ? null
                                  : () => _markRead(item['id'] as String),
                              child: const Text('Marquer comme lue'),
                            ),
                        ],
                      ),
                    ),
                  ),
                if (_notificationTotal > _pageSize)
                  Row(
                    children: [
                      IconButton(
                        onPressed: _busy || _notificationPage == 0
                            ? null
                            : () {
                                setState(() => _notificationPage--);
                                _loadNotifications();
                              },
                        icon: const Icon(Icons.chevron_left),
                        tooltip: 'Page précédente',
                      ),
                      Text('Page ${_notificationPage + 1}'),
                      IconButton(
                        onPressed:
                            _busy ||
                                (_notificationPage + 1) * _pageSize >=
                                    _notificationTotal
                            ? null
                            : () {
                                setState(() => _notificationPage++);
                                _loadNotifications();
                              },
                        icon: const Icon(Icons.chevron_right),
                        tooltip: 'Page suivante',
                      ),
                    ],
                  ),
              ],
              if (_busy) const LinearProgressIndicator(),
              if (_message.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 16),
                  child: Semantics(liveRegion: true, child: Text(_message)),
                ),
            ],
          ),
        ),
      ),
    ),
    bottomNavigationBar: _accessToken == null || _claims == null
        ? null
        : NavigationBar(
            backgroundColor: navy,
            indicatorColor: const Color(0xff174958),
            selectedIndex: _claims!.isCarrier ? _tab + 1 : (_tab == 0 ? 0 : 1),
            labelTextStyle: WidgetStateProperty.resolveWith(
              (states) => TextStyle(
                color: states.contains(WidgetState.selected)
                    ? mint
                    : const Color(0xffd5e5eb),
                fontWeight: FontWeight.w600,
                fontSize: 12,
              ),
            ),
            onDestinationSelected: (index) {
              if (_busy) return;
              final nextTab = _claims!.isCarrier
                  ? index - 1
                  : (index == 0 ? 0 : 2);
              setState(() {
                _tab = nextTab;
                _message = '';
              });
              if (_tab == 2) _loadNotifications();
            },
            destinations: _claims!.isCarrier
                ? const [
                    NavigationDestination(
                      icon: Icon(Icons.home_outlined, color: Color(0xffd5e5eb)),
                      selectedIcon: Icon(Icons.home, color: mint),
                      label: 'Accueil',
                    ),
                    NavigationDestination(
                      icon: Icon(
                        Icons.search_outlined,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.search, color: mint),
                      label: 'Demandes',
                    ),
                    NavigationDestination(
                      icon: Icon(
                        Icons.route_outlined,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.route, color: mint),
                      label: 'Mission',
                    ),
                    NavigationDestination(
                      icon: Icon(
                        Icons.notifications_outlined,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.notifications, color: mint),
                      label: 'Notifications',
                    ),
                  ]
                : const [
                    NavigationDestination(
                      icon: Icon(
                        Icons.inventory_2_outlined,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.inventory_2, color: mint),
                      label: 'Mes demandes',
                    ),
                    NavigationDestination(
                      icon: Icon(
                        Icons.notifications_outlined,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.notifications, color: mint),
                      label: 'Notifications',
                    ),
                  ],
          ),
  );
}
