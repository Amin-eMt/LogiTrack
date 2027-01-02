import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';

import 'api_errors.dart';
import 'mobile_ui.dart';

class CarrierFleetSetupCard extends StatefulWidget {
  const CarrierFleetSetupCard({
    super.key,
    required this.gateway,
    required this.accessToken,
    required this.refreshAccessToken,
    required this.onSessionExpired,
    required this.onCompleted,
  });

  final String gateway;
  final String accessToken;
  final Future<String?> Function() refreshAccessToken;
  final VoidCallback onSessionExpired;
  final VoidCallback onCompleted;

  @override
  State<CarrierFleetSetupCard> createState() => _CarrierFleetSetupCardState();
}

class _CarrierFleetSetupCardState extends State<CarrierFleetSetupCard> {
  final _form = GlobalKey<FormState>();
  final _plate = TextEditingController();
  final _capacity = TextEditingController();
  String _accessToken = '';
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _accessToken = widget.accessToken;
  }

  @override
  void didUpdateWidget(covariant CarrierFleetSetupCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.accessToken != widget.accessToken) {
      _accessToken = widget.accessToken;
    }
  }

  @override
  void dispose() {
    _plate.dispose();
    _capacity.dispose();
    super.dispose();
  }

  Future<(int, String)> _send(String token) async {
    final client = HttpClient()
      ..connectionTimeout = const Duration(seconds: 10);
    try {
      final request = await client.postUrl(
        Uri.parse('${widget.gateway}/api/transporteurs/onboarding'),
      );
      request.headers
        ..set(HttpHeaders.authorizationHeader, 'Bearer $token')
        ..contentType = ContentType.json;
      request.write(
        jsonEncode({
          'immatriculation': _plate.text.trim(),
          'capaciteKg': int.parse(_capacity.text.trim()),
        }),
      );
      final response = await request.close().timeout(
        const Duration(seconds: 20),
      );
      final body = await utf8.decoder
          .bind(response)
          .join()
          .timeout(const Duration(seconds: 20));
      return (response.statusCode, body);
    } finally {
      client.close(force: true);
    }
  }

  Future<void> _submit() async {
    if (_busy || !(_form.currentState?.validate() ?? false)) return;
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      var (status, body) = await _send(_accessToken);
      if (status == HttpStatus.unauthorized) {
        final refreshed = await widget.refreshAccessToken();
        if (refreshed == null) {
          widget.onSessionExpired();
          return;
        }
        _accessToken = refreshed;
        (status, body) = await _send(refreshed);
      }
      if (status == HttpStatus.unauthorized) {
        widget.onSessionExpired();
        return;
      }
      if (status < 200 || status >= 300) {
        throw ApiFailure(status);
      }
      final result = jsonDecode(body);
      if (result is! Map<String, dynamic> ||
          result['vehicleId'] is! String ||
          (result['vehicleId'] as String).isEmpty) {
        throw const ApiFailure(HttpStatus.badGateway);
      }
      widget.onCompleted();
    } on ApiFailure catch (failure) {
      if (mounted) setState(() => _error = failure.message);
    } on TimeoutException {
      if (mounted) {
        setState(() => _error = 'Le service Fleet ne répond pas. Réessayez.');
      }
    } on SocketException {
      if (mounted) {
        setState(() => _error = 'Connexion à la passerelle impossible.');
      }
    } on FormatException {
      if (mounted) {
        setState(() => _error = 'La capacité doit être un nombre entier.');
      }
    } catch (_) {
      if (mounted) {
        setState(
          () =>
              _error = 'Enregistrement impossible. Vérifiez les informations.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => PortalCard(
    child: Form(
      key: _form,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Icon(Icons.local_shipping_outlined, size: 34, color: teal),
          const SizedBox(height: 14),
          Text(
            'Finalisez votre profil transporteur',
            style: Theme.of(context).textTheme.headlineMedium,
          ),
          const SizedBox(height: 8),
          const Text(
            'Enregistrez votre véhicule personnel dans Fleet. Après cette étape, vous pourrez proposer des offres et recevoir les missions acceptées.',
          ),
          const SizedBox(height: 20),
          TextFormField(
            controller: _plate,
            enabled: !_busy,
            textCapitalization: TextCapitalization.characters,
            decoration: const InputDecoration(labelText: 'Immatriculation'),
            validator: (value) => value == null || value.trim().isEmpty
                ? 'Saisissez l’immatriculation du véhicule.'
                : null,
          ),
          const SizedBox(height: 12),
          TextFormField(
            controller: _capacity,
            enabled: !_busy,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(
              labelText: 'Capacité maximale (kg)',
            ),
            validator: (value) {
              final capacity = int.tryParse(value?.trim() ?? '');
              return capacity == null || capacity <= 0
                  ? 'Saisissez une capacité entière supérieure à 0.'
                  : null;
            },
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Text(_error!, style: const TextStyle(color: Color(0xffa94737))),
          ],
          const SizedBox(height: 18),
          FilledButton.icon(
            onPressed: _busy ? null : _submit,
            icon: _busy
                ? const SizedBox(
                    width: 18,
                    height: 18,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.verified_outlined),
            label: Text(_busy ? 'Enregistrement…' : 'Enregistrer mon véhicule'),
          ),
        ],
      ),
    ),
  );
}
