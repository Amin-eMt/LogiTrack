import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_appauth/flutter_appauth.dart';

const issuer = String.fromEnvironment(
  'KEYCLOAK_ISSUER',
  defaultValue: 'http://localhost:8180/realms/logitrack',
);
const gateway = String.fromEnvironment(
  'GATEWAY_URL',
  defaultValue: 'http://localhost:5000',
);
const redirectUri = 'com.logitrack.mobile:/oauth2redirect';

void main() => runApp(const LogiTrackApp());

class LogiTrackApp extends StatelessWidget {
  const LogiTrackApp({super.key});

  @override
  Widget build(BuildContext context) => const MaterialApp(home: LoginPage());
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
        setState(() {
          _accessToken = result.accessToken;
          _idToken = result.idToken;
          _message = _accessToken == null
              ? 'Jeton absent.'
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
          _busy = false;
        });
      }
    }
  }

  Future<void> _checkApi() async {
    final client = HttpClient();
    try {
      final request = await client.getUrl(Uri.parse('$gateway/auth/check'));
      request.headers.set(
        HttpHeaders.authorizationHeader,
        'Bearer $_accessToken',
      );
      final response = await request.close();
      await response.drain<void>();
      if (mounted) {
        setState(() => _message = 'Passerelle HTTP ${response.statusCode}.');
      }
    } catch (_) {
      if (mounted) setState(() => _message = 'Passerelle inaccessible.');
    } finally {
      client.close(force: true);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('LogiTrack')),
    body: Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(_message),
          if (_accessToken == null)
            ElevatedButton(
              onPressed: _busy ? null : _login,
              child: const Text('Se connecter'),
            )
          else ...[
            ElevatedButton(
              onPressed: _busy ? null : _checkApi,
              child: const Text('Vérifier la passerelle'),
            ),
            ElevatedButton(
              onPressed: _busy ? null : _logout,
              child: const Text('Se déconnecter'),
            ),
          ],
        ],
      ),
    ),
  );
}
