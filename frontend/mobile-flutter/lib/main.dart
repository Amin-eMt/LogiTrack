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
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xff006b61)),
      useMaterial3: true,
      scaffoldBackgroundColor: const Color(0xfff3f6f8),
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
        setState(() {
          _accessToken = claims == null ? null : token;
          _idToken = result.idToken;
          _claims = claims;
          _tab = claims?.isCarrier == true ? 0 : 1;
          _message = _accessToken == null
              ? 'Jeton ou identité invalide.'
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
  int _tab = 0;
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
      title: const Text('LogiTrack'),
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
                        _tab = 0;
                      });
                    }
                  },
            icon: const Icon(Icons.logout),
            tooltip: 'Déconnexion',
          ),
      ],
    ),
    body: SafeArea(
      child: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          if (_accessToken == null) ...[
            const Icon(Icons.local_shipping_outlined, size: 64),
            const SizedBox(height: 16),
            Text(
              'Espace chauffeur',
              style: Theme.of(context).textTheme.headlineMedium,
            ),
            const Text('Accédez à vos missions et transmettez votre position.'),
            const SizedBox(height: 24),
            FilledButton(
              onPressed: _busy ? null : _login,
              child: const Text('Se connecter'),
            ),
          ] else if (_tab == 0 && _claims?.isCarrier == true) ...[
            Text(
              'Mission de transport',
              style: Theme.of(context).textTheme.headlineSmall,
            ),
            const SizedBox(height: 12),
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
                title: const Text('Coordonnées manuelles pour les essais'),
                children: [
                  TextField(
                    controller: _latitude,
                    keyboardType: const TextInputType.numberWithOptions(
                      decimal: true,
                      signed: true,
                    ),
                    decoration: const InputDecoration(labelText: 'Latitude'),
                  ),
                  TextField(
                    controller: _longitude,
                    keyboardType: const TextInputType.numberWithOptions(
                      decimal: true,
                      signed: true,
                    ),
                    decoration: const InputDecoration(labelText: 'Longitude'),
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
                  DropdownMenuItem(value: 'BREAKDOWN', child: Text('Panne')),
                  DropdownMenuItem(value: 'DELAY', child: Text('Retard')),
                  DropdownMenuItem(
                    value: 'DAMAGED_GOODS',
                    child: Text('Marchandise endommagée'),
                  ),
                  DropdownMenuItem(value: 'OTHER', child: Text('Autre')),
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
    bottomNavigationBar: _accessToken == null || _claims?.isCarrier != true
        ? null
        : NavigationBar(
            selectedIndex: _tab,
            onDestinationSelected: (index) => setState(() {
              _tab = index;
              _message = '';
            }),
            destinations: const [
              NavigationDestination(
                icon: Icon(Icons.route_outlined),
                label: 'Mission',
              ),
              NavigationDestination(
                icon: Icon(Icons.notifications_outlined),
                label: 'Notifications',
              ),
            ],
          ),
  );
}
