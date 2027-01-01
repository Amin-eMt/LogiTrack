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
import 'my_profile_page.dart';
import 'registration_page.dart';
import 'shipment_marketplace.dart';
import 'shipment_tracking_page.dart';

const _configuredIssuer = String.fromEnvironment('KEYCLOAK_ISSUER');
const _configuredGateway = String.fromEnvironment('GATEWAY_URL');
final _localHost = defaultTargetPlatform == TargetPlatform.android
    ? '10.0.2.2'
    : 'localhost';
final issuer = _configuredIssuer.isNotEmpty
    ? _configuredIssuer
    // Keycloak and the Java APIs use this canonical issuer. The Android
    // emulator reaches the host Keycloak through `adb reverse tcp:8180 tcp:8180`.
    : 'http://localhost:8180/realms/logitrack';
final gateway = _configuredGateway.isNotEmpty
    ? _configuredGateway
    : 'http://$_localHost:5000';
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
      useMaterial3: true,
      colorScheme: const ColorScheme.light(
        primary: teal,
        onPrimary: Colors.white,
        secondary: mint,
        onSecondary: navy,
        surface: Colors.white,
        onSurface: ink,
        error: Color(0xffa94737),
        onError: Colors.white,
      ),
      scaffoldBackgroundColor: const Color(0xfff3f6f8),
      appBarTheme: const AppBarTheme(
        backgroundColor: navy,
        foregroundColor: Colors.white,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        scrolledUnderElevation: 0,
        toolbarHeight: 72,
        titleTextStyle: TextStyle(
          color: Colors.white,
          fontSize: 20,
          fontWeight: FontWeight.w700,
          letterSpacing: -.2,
        ),
      ),
      textTheme: const TextTheme(
        headlineLarge: TextStyle(
          color: ink,
          fontSize: 30,
          height: 1.12,
          fontWeight: FontWeight.w800,
          letterSpacing: -.7,
        ),
        headlineMedium: TextStyle(
          color: ink,
          fontSize: 25,
          height: 1.15,
          fontWeight: FontWeight.w800,
          letterSpacing: -.4,
        ),
        titleLarge: TextStyle(
          color: ink,
          fontSize: 20,
          fontWeight: FontWeight.w700,
          letterSpacing: -.2,
        ),
        titleMedium: TextStyle(
          color: ink,
          fontSize: 16,
          fontWeight: FontWeight.w700,
        ),
        bodyLarge: TextStyle(color: ink, fontSize: 16, height: 1.5),
        bodyMedium: TextStyle(color: muted, fontSize: 14, height: 1.45),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        contentPadding: const EdgeInsets.symmetric(
          horizontal: 16,
          vertical: 17,
        ),
        labelStyle: const TextStyle(color: muted),
        hintStyle: const TextStyle(color: Color(0xff8a9ca5)),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(color: border),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(color: border),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(color: teal, width: 1.5),
        ),
        errorBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(color: Color(0xffa94737)),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          minimumSize: const Size(0, 52),
          padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 14),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(15),
          ),
          textStyle: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          minimumSize: const Size(0, 50),
          padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 13),
          foregroundColor: teal,
          side: const BorderSide(color: Color(0xffb8d6d2)),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(15),
          ),
          textStyle: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
        ),
      ),
      cardTheme: CardThemeData(
        color: Colors.white,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(20),
          side: const BorderSide(color: border),
        ),
      ),
      navigationBarTheme: const NavigationBarThemeData(
        height: 76,
        elevation: 10,
        backgroundColor: navy,
        indicatorColor: Color(0xff174958),
        surfaceTintColor: Colors.transparent,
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

class _LoginPageState extends State<LoginPage> with WidgetsBindingObserver {
  final _auth = const FlutterAppAuth();
  String? _accessToken;
  String? _refreshToken;
  DateTime? _accessTokenExpiresAt;
  Future<String?>? _refreshInFlight;
  String? _idToken;
  SessionClaims? _claims;
  bool? _carrierFleetReady;
  String _message = '';
  bool _busy = false;
  Timer? _gpsTimer;
  Timer? _inboxTimer;
  bool _gpsSharing = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _inboxTimer = Timer.periodic(const Duration(seconds: 10), (_) {
      if (!mounted || _busy || _accessToken == null) return;
      if (_claims?.isCarrier == true && _carrierFleetReady == true && _tab == 1) {
        unawaited(_loadAssignedMissions());
      } else if (_tab == 2) {
        unawaited(_loadNotifications());
      }
    });
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed && _activeShipment != null) {
      _startGpsSharing();
    } else if (state != AppLifecycleState.resumed) {
      _stopGpsSharing();
    }
  }

  void _startGpsSharing() {
    final shipmentId = _activeShipment;
    if (shipmentId == null || _gpsTimer != null) return;
    _gpsSharing = true;
    unawaited(_sendDevicePosition(automatic: true));
    _gpsTimer = Timer.periodic(const Duration(seconds: 10), (_) {
      if (_activeShipment == shipmentId && !_busy) {
        unawaited(_sendDevicePosition(automatic: true));
      }
    });
    if (mounted) setState(() {});
  }

  void _stopGpsSharing() {
    _gpsTimer?.cancel();
    _gpsTimer = null;
    _gpsSharing = false;
  }

  Future<void> _openRegistration(RegistrationActor actor) async {
    final login = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => RegistrationPage(
          actor: actor,
          endpoint: '$gateway/api/registrations',
        ),
      ),
    );
    if (mounted && login == true) await _login(actor);
  }

  Future<void> _login(RegistrationActor expectedActor) async {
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
          promptValues: const ['login'],
          allowInsecureConnections: kDebugMode,
        ),
      );
      if (mounted) {
        final token = result.accessToken;
        final claims = token == null
            ? null
            : SessionClaims.fromAccessToken(token);
        final hasExpectedRole = expectedActor == RegistrationActor.client
            ? claims?.isClient == true
            : claims?.isCarrier == true;
        final allowed = claims?.isClient == true || claims?.isCarrier == true;
        setState(() {
          _accessToken = hasExpectedRole ? token : null;
          _refreshToken = hasExpectedRole ? result.refreshToken : null;
          _accessTokenExpiresAt = hasExpectedRole
              ? result.accessTokenExpirationDateTime
              : null;
          _idToken = hasExpectedRole ? result.idToken : null;
          _claims = hasExpectedRole ? claims : null;
          _carrierFleetReady = hasExpectedRole && claims?.isCarrier == true
              ? null
              : true;
          _tab = hasExpectedRole && claims?.isCarrier == true ? -1 : 0;
          _message = !allowed
              ? 'Cette application est réservée aux expéditeurs et transporteurs.'
              : !hasExpectedRole
              ? 'Ce compte est un ${claims?.isCarrier == true ? 'transporteur' : 'expéditeur'}. Choisissez l’espace correspondant.'
              : '';
        });
        if (hasExpectedRole && claims?.isCarrier == true) {
          await _checkCarrierFleet();
        }
      }
    } catch (error) {
      debugPrint('OIDC login failed: ${error.runtimeType}');
      if (error is PlatformException) {
        debugPrint('OIDC platform error code: ${error.code}');
      }
      if (mounted) {
        setState(() => _message = 'Connexion annulée ou impossible.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _checkCarrierFleet() async {
    try {
      final profile = await _api('/api/transporteurs/onboarding');
      final ready =
          profile is Map<String, dynamic> &&
          profile['vehicleId'] is String &&
          (profile['vehicleId'] as String).isNotEmpty;
      if (mounted) setState(() => _carrierFleetReady = ready);
    } on ApiFailure catch (error) {
      if (mounted) {
        if (error.status == HttpStatus.notFound) {
          setState(() => _carrierFleetReady = false);
        } else {
          setState(() {
            _carrierFleetReady = null;
            _message =
                'Vérification Fleet impossible (HTTP ${error.status}). Réessayez.';
          });
        }
      }
    } on SessionExpired {
      _expireSession();
    } on SocketException {
      if (mounted) {
        setState(() {
          _carrierFleetReady = null;
          _message = 'Connexion au service Fleet impossible. Vérifiez que les services sont démarrés.';
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          _carrierFleetReady = null;
          _message = 'Vérification du profil Fleet impossible. Réessayez.';
        });
      }
    }
  }

  Future<String?> _refreshAccessToken() {
    final inFlight = _refreshInFlight;
    if (inFlight != null) return inFlight;
    final refreshToken = _refreshToken;
    if (refreshToken == null || refreshToken.isEmpty) {
      return Future.value(null);
    }
    final operation = _refreshAccessTokenOnce(refreshToken);
    _refreshInFlight = operation;
    return operation.whenComplete(() => _refreshInFlight = null);
  }

  Future<String?> _refreshAccessTokenOnce(String refreshToken) async {
    try {
      final result = await _auth.token(
        TokenRequest(
          'logitrack-mobile',
          redirectUri,
          issuer: issuer,
          refreshToken: refreshToken,
          scopes: const ['openid', 'profile', 'email'],
          allowInsecureConnections: kDebugMode,
        ),
      );
      final token = result.accessToken;
      final claims = token == null
          ? null
          : SessionClaims.fromAccessToken(token);
      if (token == null ||
          claims == null ||
          (!claims.isClient && !claims.isCarrier)) {
        return null;
      }
      if (!mounted) return null;
      setState(() {
        _accessToken = token;
        _refreshToken = result.refreshToken ?? refreshToken;
        _accessTokenExpiresAt = result.accessTokenExpirationDateTime;
        _claims = claims;
      });
      return token;
    } catch (_) {
      return null;
    }
  }

  Future<void> _logout() async {
    _stopGpsSharing();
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
          _refreshToken = null;
          _accessTokenExpiresAt = null;
          _idToken = null;
          _claims = null;
          _carrierFleetReady = null;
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
      Future<(int, String)> send(String token) async {
        final request = await client.openUrl(
          method,
          Uri.parse('$gateway$path'),
        );
        request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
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
        return (response.statusCode, content);
      }

      var token = _accessToken;
      if (token == null) throw const SessionExpired();
      final expiresAt = _accessTokenExpiresAt;
      if (expiresAt != null &&
          !expiresAt.isAfter(DateTime.now().add(const Duration(seconds: 30)))) {
        token = await _refreshAccessToken();
        if (token == null) throw const SessionExpired();
      }
      var (status, content) = await send(token);
      if (status == HttpStatus.unauthorized) {
        final refreshedToken = await _refreshAccessToken();
        if (refreshedToken == null) throw const SessionExpired();
        (status, content) = await send(refreshedToken);
      }
      if (status == HttpStatus.unauthorized) throw const SessionExpired();
      if (status < 200 || status >= 300) {
        throw ApiFailure(status);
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
  List<Map<String, dynamic>> _assignedMissions = [];
  int _notificationPage = 0;
  int _notificationTotal = 0;
  static const _pageSize = 20;
  final _location = DeviceLocation();

  @override
  void dispose() {
    _stopGpsSharing();
    WidgetsBinding.instance.removeObserver(this);
    _inboxTimer?.cancel();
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
      _expireSession();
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

  void _expireSession() {
    _stopGpsSharing();
    if (!mounted) return;
    setState(() {
      _accessToken = _idToken = null;
      _refreshToken = null;
      _accessTokenExpiresAt = null;
      _claims = null;
      _activeShipment = null;
      _notifications = [];
      _assignedMissions = [];
      _tab = 0;
      _message = 'Session refusée. Reconnectez-vous à votre espace.';
    });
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
    if (_activeShipment == id) _startGpsSharing();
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

  Future<void> _sendDevicePosition({bool automatic = false}) async {
    final shipment = _activeShipment;
    if (shipment == null || (automatic && _busy)) return;
    await _perform(() async {
      final position = await _location.currentPosition();
      await _api(
        '/api/tracking/$shipment/positions',
        method: 'POST',
        body: position.toTrackingPayload(),
      );
      if (mounted && !automatic) {
        setState(() => _message = 'Position du téléphone envoyée.');
      }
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

  Future<void> _loadAssignedMissions() => _perform(() async {
    final result = await _api('/api/shipments/missions?page=0&size=100');
    if (result is! Map<String, dynamic> || result['items'] is! List) {
      throw const FormatException('Format des missions invalide');
    }
    if (mounted) {
      setState(() {
        _assignedMissions = (result['items'] as List)
            .whereType<Map<String, dynamic>>()
            .where(
              (item) =>
                  item['status'] != 'CANCELLED' && item['status'] != 'DELIVERED' &&
                  item['shipmentId'] is String,
            )
            .toList();
        _message = _assignedMissions.isEmpty
            ? 'Aucune mission ne vous a encore été attribuée.'
            : 'Vos missions attribuées sont à jour.';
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
                        'Connectez-vous à votre espace.',
                        style: Theme.of(context).textTheme.headlineMedium,
                      ),
                      const Text(
                        'Choisissez votre profil. Votre compte sera vérifié avant l’ouverture des fonctionnalités correspondantes.',
                      ),
                      const SizedBox(height: 20),
                      FilledButton(
                        onPressed: _busy
                            ? null
                            : () => _login(RegistrationActor.client),
                        child: const Text('Continuer comme expéditeur'),
                      ),
                      const SizedBox(height: 10),
                      OutlinedButton.icon(
                        onPressed: _busy
                            ? null
                            : () => _login(RegistrationActor.carrier),
                        icon: const Icon(Icons.local_shipping_outlined),
                        label: const Text('Continuer comme transporteur'),
                      ),
                      const SizedBox(height: 10),
                      OutlinedButton.icon(
                        onPressed: _busy
                            ? null
                            : () => _openRegistration(RegistrationActor.client),
                        icon: const Icon(Icons.person_add_alt_1_outlined),
                        label: const Text('S’inscrire'),
                      ),
                    ],
                  ),
                ),
              ] else if (_claims?.isCarrier == true &&
                  _carrierFleetReady == false) ...[
                PortalCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const Icon(Icons.assignment_ind_outlined, color: teal, size: 36),
                      const SizedBox(height: 16),
                      const Text('Votre dossier nécessite une vérification', style: TextStyle(fontSize: 22, fontWeight: FontWeight.w700)),
                      const SizedBox(height: 12),
                      const Text('Votre véhicule est enregistré lors de l’inscription. Si votre compte a déjà été validé, contactez l’administration pour rétablir votre dossier.'),
                      const SizedBox(height: 16),
                      OutlinedButton(onPressed: _busy ? null : _checkCarrierFleet, child: const Text('Vérifier mon dossier')),
                    ],
                  ),
                ),
              ] else if (_claims?.isCarrier == true &&
                  _carrierFleetReady == null) ...[
                PortalCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const Icon(
                        Icons.sync_problem_outlined,
                        size: 34,
                        color: teal,
                      ),
                      const SizedBox(height: 14),
                      Text(
                        'Vérification Fleet',
                        style: Theme.of(context).textTheme.headlineMedium,
                      ),
                      const SizedBox(height: 8),
                      const Text(
                        'L’application n’a pas pu vérifier votre véhicule. Réessayez lorsque les services seront disponibles.',
                      ),
                      const SizedBox(height: 16),
                      FilledButton.icon(
                        onPressed: _busy ? null : _checkCarrierFleet,
                        icon: const Icon(Icons.refresh),
                        label: const Text('Réessayer'),
                      ),
                    ],
                  ),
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
                  refreshAccessToken: _refreshAccessToken,
                  onSessionExpired: _expireSession,
                  subject: _claims!.subject,
                  isCarrier: _claims!.isCarrier,
                  onOpenMission: (shipmentId) async {
                    setState(() {
                      _tab = 1;
                      _shipment.text = shipmentId;
                      _message = '';
                    });
                    await _loadAssignedMissions();
                  },
                  onOpenTracking:
                      (
                        shipmentId,
                        origin,
                        destination,
                        originLatitude,
                        originLongitude,
                        destinationLatitude,
                        destinationLongitude,
                      ) {
                        Navigator.of(context).push(
                          MaterialPageRoute<void>(
                            builder: (_) => ShipmentTrackingPage(
                              gateway: gateway,
                              accessToken: _accessToken!,
                              refreshAccessToken: _refreshAccessToken,
                              onSessionExpired: _expireSession,
                              shipmentId: shipmentId,
                              origin: origin,
                              destination: destination,
                              originLatitude: originLatitude,
                              originLongitude: originLongitude,
                              destinationLatitude: destinationLatitude,
                              destinationLongitude: destinationLongitude,
                            ),
                          ),
                        );
                      },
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
                if (_activeShipment == null && _assignedMissions.isEmpty) ...[
                  PortalCard(
                    child: const Text(
                      'Aucune mission attribuée pour le moment. Après acceptation de votre offre par un client, la mission apparaîtra ici.',
                      style: TextStyle(color: muted, height: 1.45),
                    ),
                  ),
                ],
                for (final mission in _assignedMissions)
                  if (mission['shipmentId'] != _activeShipment)
                    PortalCard(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Text(
                            '${mission['origin']} → ${mission['destination']}',
                            style: const TextStyle(
                              color: ink,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 8),
                          const Text(
                            'Votre offre a été acceptée par le client.',
                          ),
                          const SizedBox(height: 12),
                          FilledButton.icon(
                            onPressed: _busy
                                ? null
                                : () {
                                    _shipment.text =
                                        mission['shipmentId'] as String;
                                    _startMission();
                                  },
                            icon: const Icon(Icons.play_arrow_rounded),
                            label: const Text('Démarrer la mission'),
                          ),
                        ],
                      ),
                    ),
                if (_activeShipment == null)
                  OutlinedButton.icon(
                    onPressed: _busy ? null : _loadAssignedMissions,
                    icon: const Icon(Icons.refresh),
                    label: const Text('Actualiser mes missions'),
                  ),
                if (_activeShipment != null)
                  PortalCard(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const Text('Mission démarrée'),
                        Text(
                          _gpsSharing
                              ? 'Partage GPS actif · actualisation toutes les 10 secondes'
                              : 'Partage GPS suspendu',
                          style: TextStyle(
                            color: _gpsSharing ? teal : muted,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        OutlinedButton(
                          onPressed: _busy
                              ? null
                              : () {
                                  _stopGpsSharing();
                                  setState(() {
                                    _activeShipment = null;
                                    _shipment.clear();
                                    _message = '';
                                  });
                                },
                          child: const Text('Quitter cet affichage'),
                        ),
                        const SizedBox(height: 24),
                        Text(
                          'Position GPS',
                          style: Theme.of(context).textTheme.titleLarge,
                        ),
                        const Text(
                          'Le GPS est partagé automatiquement tant que la mission est ouverte au premier plan.',
                        ),
                        FilledButton.icon(
                          onPressed: _busy ? null : _sendDevicePosition,
                          icon: const Icon(Icons.my_location),
                          label: const Text('Envoyer ma position maintenant'),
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
                          'Le signalement est réservé au transporteur affecté à cette mission active.',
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
                    ),
                  ),
              ] else if (_tab == 3) ...[
                MyProfilePage(
                  key: ValueKey('profile-${_claims!.subject}'),
                  gateway: gateway,
                  accessToken: _accessToken!,
                  refreshAccessToken: _refreshAccessToken,
                  onSessionExpired: _expireSession,
                  isCarrier: _claims!.isCarrier,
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
                          if (item['type'] == 'TransportStarted' &&
                              item['shipmentId'] is String)
                            FilledButton.tonalIcon(
                              onPressed: () {
                                Navigator.of(context).push(
                                  MaterialPageRoute<void>(
                                    builder: (_) => ShipmentTrackingPage(
                                      gateway: gateway,
                                      accessToken: _accessToken!,
                                      refreshAccessToken: _refreshAccessToken,
                                      onSessionExpired: _expireSession,
                                      shipmentId: item['shipmentId'] as String,
                                      origin: 'Départ',
                                      destination: 'Arrivée',
                                    ),
                                  ),
                                );
                              },
                              icon: const Icon(Icons.map_outlined),
                              label: const Text('Suivre sur la carte'),
                            ),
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
    bottomNavigationBar:
        _accessToken == null ||
            _claims == null ||
            (_claims!.isCarrier && _carrierFleetReady != true)
        ? null
        : NavigationBar(
            backgroundColor: navy,
            indicatorColor: const Color(0xff174958),
            selectedIndex: _claims!.isCarrier
                ? _tab + 1
                : switch (_tab) {
                    0 => 0,
                    2 => 1,
                    3 => 2,
                    _ => 0,
                  },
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
                  : switch (index) {
                      0 => 0,
                      1 => 2,
                      _ => 3,
                    };
              setState(() {
                _tab = nextTab;
                _message = '';
              });
              if (_tab == 2) _loadNotifications();
              if (_claims!.isCarrier && _tab == 1) _loadAssignedMissions();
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
                    NavigationDestination(
                      icon: Icon(
                        Icons.person_outline,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.person, color: mint),
                      label: 'Profil',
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
                    NavigationDestination(
                      icon: Icon(
                        Icons.person_outline,
                        color: Color(0xffd5e5eb),
                      ),
                      selectedIcon: Icon(Icons.person, color: mint),
                      label: 'Profil',
                    ),
                  ],
          ),
  );
}
