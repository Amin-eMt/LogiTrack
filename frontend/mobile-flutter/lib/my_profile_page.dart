import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';

import 'api_errors.dart';
import 'mobile_ui.dart';

class MyProfilePage extends StatefulWidget {
  const MyProfilePage({
    super.key,
    required this.gateway,
    required this.accessToken,
    required this.refreshAccessToken,
    required this.onSessionExpired,
    required this.isCarrier,
  });

  final String gateway;
  final String accessToken;
  final Future<String?> Function() refreshAccessToken;
  final VoidCallback onSessionExpired;
  final bool isCarrier;

  @override
  State<MyProfilePage> createState() => _MyProfilePageState();
}

class _MyProfilePageState extends State<MyProfilePage> {
  final _firstName = TextEditingController();
  final _lastName = TextEditingController();
  final _emailController = TextEditingController();
  final _plate = TextEditingController();
  final _capacity = TextEditingController();
  String _accessToken = '';
  String _email = '';
  String _loadedPlate = '';
  int? _loadedCapacity;
  bool _loading = true;
  bool _saving = false;
  String? _error;
  String? _notice;

  @override
  void initState() {
    super.initState();
    _accessToken = widget.accessToken;
    unawaited(_load());
  }

  @override
  void didUpdateWidget(covariant MyProfilePage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.accessToken != widget.accessToken) {
      _accessToken = widget.accessToken;
      unawaited(_load());
    }
  }

  @override
  void dispose() {
    _firstName.dispose();
    _lastName.dispose();
    _emailController.dispose();
    _plate.dispose();
    _capacity.dispose();
    super.dispose();
  }

  Future<(int, String)> _send(
    String method,
    String token, {
    String? body,
  }) async {
    final client = HttpClient()
      ..connectionTimeout = const Duration(seconds: 10);
    try {
      final request = await client.openUrl(
        method,
        Uri.parse('${widget.gateway}/api/utilisateurs/me'),
      );
      request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
      if (body != null) {
        request.headers.contentType = ContentType.json;
        request.write(body);
      }
      final response = await request.close().timeout(
        const Duration(seconds: 20),
      );
      final content = await utf8.decoder
          .bind(response)
          .join()
          .timeout(const Duration(seconds: 20));
      return (response.statusCode, content);
    } finally {
      client.close(force: true);
    }
  }

  Future<String> _request(String method, {String? body}) async {
    var (status, content) = await _send(method, _accessToken, body: body);
    if (status == HttpStatus.unauthorized) {
      final refreshed = await widget.refreshAccessToken();
      if (refreshed == null) {
        widget.onSessionExpired();
        throw const ApiFailure(HttpStatus.unauthorized);
      }
      _accessToken = refreshed;
      (status, content) = await _send(method, refreshed, body: body);
    }
    if (status == HttpStatus.unauthorized) {
      widget.onSessionExpired();
      throw const ApiFailure(HttpStatus.unauthorized);
    }
    if (status < 200 || status >= 300) throw ApiFailure(status);
    return content;
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
      _notice = null;
    });
    try {
      final result = jsonDecode(await _request('GET')) as Map<String, dynamic>;
      _firstName.text = '${result['prenom'] ?? ''}';
      _lastName.text = '${result['nom'] ?? ''}';
      _email = '${result['email'] ?? ''}';
      _emailController.text = _email;
      if (widget.isCarrier) {
        _plate.text = '${result['immatriculation'] ?? ''}';
        _capacity.text = '${result['capaciteKg'] ?? ''}';
        _loadedPlate = _plate.text.trim().toUpperCase();
        _loadedCapacity = int.tryParse(_capacity.text.trim());
      }
    } on ApiFailure catch (failure) {
      if (mounted) setState(() => _error = failure.message);
    } on SocketException {
      if (mounted) {
        setState(() => _error = 'Connexion au service de profil impossible.');
      }
    } on TimeoutException {
      if (mounted) {
        setState(() => _error = 'Le service de profil ne répond pas.');
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Impossible de charger votre profil.');
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    if (_saving) return;
    if (_firstName.text.trim().isEmpty || _lastName.text.trim().isEmpty) {
      setState(() => _error = 'Le prénom et le nom sont obligatoires.');
      return;
    }
    final capacity = widget.isCarrier
        ? int.tryParse(_capacity.text.trim())
        : null;
    if (widget.isCarrier &&
        (_plate.text.trim().isEmpty || capacity == null || capacity <= 0)) {
      setState(
        () => _error = 'Vérifiez l’immatriculation et la capacité du véhicule.',
      );
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
      _notice = null;
    });
    try {
      final vehicleChanged =
          widget.isCarrier &&
          (_plate.text.trim().toUpperCase() != _loadedPlate ||
              capacity != _loadedCapacity);
      final payload = <String, dynamic>{
        'prenom': _firstName.text.trim(),
        'nom': _lastName.text.trim(),
        // Do not send an unchanged vehicle with a name-only update. Fleet
        // correctly rejects vehicle edits while it is reserved by a mission.
        if (vehicleChanged) ...{
          'immatriculation': _plate.text.trim(),
          'capaciteKg': capacity,
        },
      };
      await _request('PUT', body: jsonEncode(payload));
      if (vehicleChanged) {
        _loadedPlate = _plate.text.trim().toUpperCase();
        _loadedCapacity = capacity;
      }
      if (mounted) setState(() => _notice = 'Votre profil a été mis à jour.');
    } on ApiFailure catch (failure) {
      if (mounted) {
        setState(
          () => _error = failure.status == HttpStatus.conflict
              ? 'Le véhicule est réservé par une mission active. Modifiez-le après la fin de la mission.'
              : failure.message,
        );
      }
    } on SocketException {
      if (mounted) {
        setState(() => _error = 'Connexion au service de profil impossible.');
      }
    } on TimeoutException {
      if (mounted) {
        setState(() => _error = 'Le service de profil ne répond pas.');
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'La mise à jour du profil a échoué.');
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Text('Mon profil', style: Theme.of(context).textTheme.headlineMedium),
      const SizedBox(height: 6),
      Text(
        widget.isCarrier
            ? 'Vos coordonnées et les informations de votre véhicule.'
            : 'Consultez et mettez à jour vos coordonnées expéditeur.',
      ),
      const SizedBox(height: 16),
      PortalCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (_loading) const LinearProgressIndicator(),
            TextFormField(
              controller: _firstName,
              enabled: !_loading && !_saving,
              textInputAction: TextInputAction.next,
              decoration: const InputDecoration(labelText: 'Prénom'),
            ),
            const SizedBox(height: 12),
            TextFormField(
              controller: _lastName,
              enabled: !_loading && !_saving,
              textInputAction: TextInputAction.next,
              decoration: const InputDecoration(labelText: 'Nom'),
            ),
            const SizedBox(height: 12),
            TextFormField(
              controller: _emailController,
              readOnly: true,
              decoration: const InputDecoration(
                labelText: 'E-mail Keycloak',
                helperText: 'Modifiez l’adresse e-mail depuis la gestion du compte Keycloak.',
              ),
            ),
            if (widget.isCarrier) ...[
              const SizedBox(height: 22),
              Text(
                'Mon véhicule',
                style: Theme.of(context).textTheme.titleLarge,
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _plate,
                enabled: !_loading && !_saving,
                textCapitalization: TextCapitalization.characters,
                decoration: const InputDecoration(labelText: 'Immatriculation'),
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _capacity,
                enabled: !_loading && !_saving,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Capacité maximale (kg)',
                ),
              ),
            ],
            if (_error != null) ...[
              const SizedBox(height: 14),
              Text(_error!, style: const TextStyle(color: Color(0xffa94737))),
            ],
            if (_notice != null) ...[
              const SizedBox(height: 14),
              Text(
                _notice!,
                style: const TextStyle(
                  color: teal,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
            const SizedBox(height: 18),
            OutlinedButton.icon(
              onPressed: _loading || _saving ? null : _load,
              icon: const Icon(Icons.refresh),
              label: const Text('Actualiser'),
            ),
            const SizedBox(height: 8),
            FilledButton.icon(
              onPressed: _loading || _saving ? null : _save,
              icon: _saving
                  ? const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.save_outlined),
              label: Text(
                _saving ? 'Enregistrement…' : 'Enregistrer les modifications',
              ),
            ),
          ],
        ),
      ),
    ],
  );
}
