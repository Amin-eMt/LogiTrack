import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';

import 'mobile_ui.dart';

enum RegistrationActor { client, carrier }

extension RegistrationActorLabels on RegistrationActor {
  String get label =>
      this == RegistrationActor.client ? 'expéditeur' : 'transporteur';
  String get apiValue =>
      this == RegistrationActor.client ? 'CLIENT' : 'TRANSPORTEUR';
}

class RegistrationFailure implements Exception {
  const RegistrationFailure(this.status);
  final int status;

  String get message => switch (status) {
    400 => 'Vérifiez les informations saisies.',
    409 => 'Cette adresse ou immatriculation est déjà utilisée.',
    429 => 'Trop de tentatives. Réessayez dans une minute.',
    _ => 'Inscription indisponible. Vérifiez la passerelle et réessayez plus tard.',
  };
}

typedef RegistrationSubmit = Future<void> Function(
  Map<String, dynamic> payload,
);

Future<void> submitRegistration(
  String endpoint,
  Map<String, dynamic> payload,
) async {
  final client = HttpClient()..connectionTimeout = const Duration(seconds: 10);
  try {
    final request = await client.postUrl(Uri.parse(endpoint));
    request.headers.contentType = ContentType.json;
    request.write(jsonEncode(payload));
    final response = await request.close().timeout(const Duration(seconds: 20));
    final status = response.statusCode;
    await response.drain<void>().timeout(const Duration(seconds: 20));
    if (status != 201) throw RegistrationFailure(status);
  } finally {
    client.close(force: true);
  }
}

class RegistrationPage extends StatefulWidget {
  const RegistrationPage({
    super.key,
    required this.actor,
    required this.endpoint,
    this.submit,
  });
  final RegistrationActor actor;
  final String endpoint;
  final RegistrationSubmit? submit;

  @override
  State<RegistrationPage> createState() => _RegistrationPageState();
}

class _RegistrationPageState extends State<RegistrationPage> {
  final _form = GlobalKey<FormState>();
  final _firstName = TextEditingController();
  final _lastName = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirmation = TextEditingController();
  final _plate = TextEditingController();
  final _capacity = TextEditingController();
  bool _busy = false;
  bool _complete = false;
  bool _hidePassword = true;
  String? _error;

  bool get _carrier => widget.actor == RegistrationActor.carrier;

  @override
  void dispose() {
    for (final controller in [
      _firstName,
      _lastName,
      _email,
      _password,
      _confirmation,
      _plate,
      _capacity,
    ]) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> _submit() async {
    if (_busy || !_form.currentState!.validate()) return;
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _error = null;
    });
    final payload = <String, dynamic>{
      'prenom': _firstName.text.trim(),
      'nom': _lastName.text.trim(),
      'email': _email.text.trim(),
      'password': _password.text,
      'type': widget.actor.apiValue,
      if (_carrier) 'immatriculation': _plate.text.trim(),
      if (_carrier) 'capaciteKg': int.parse(_capacity.text.trim()),
    };
    try {
      await (widget.submit ??
          (data) => submitRegistration(widget.endpoint, data))(payload);
      if (!mounted) return;
      _password.clear();
      _confirmation.clear();
      setState(() => _complete = true);
    } on RegistrationFailure catch (error) {
      if (mounted) setState(() => _error = error.message);
    } catch (_) {
      if (mounted) {
        setState(
          () => _error =
              'Inscription indisponible. Vérifiez la connexion et réessayez.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String? _required(String? value) => value == null || value.trim().isEmpty
      ? 'Ce champ est obligatoire.'
      : null;

  Widget _field(
    TextEditingController controller,
    String label, {
    int? maxLength,
    TextInputType? keyboard,
    bool obscure = false,
    Widget? suffix,
    String? Function(String?)? validate,
  }) => Padding(
    padding: const EdgeInsets.only(bottom: 14),
    child: TextFormField(
      controller: controller,
      enabled: !_busy,
      obscureText: obscure,
      keyboardType: keyboard,
      maxLength: maxLength,
      decoration: InputDecoration(
        labelText: label,
        suffixIcon: suffix,
        counterText: '',
      ),
      validator: validate ?? _required,
    ),
  );

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      backgroundColor: navy,
      foregroundColor: Colors.white,
      title: const Text('LogiTrack'),
    ),
    body: SafeArea(
      child: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 620),
          child: ListView(
            padding: const EdgeInsets.all(18),
            children: [
              const Text(
                'NOUVEAU COMPTE',
                style: TextStyle(
                  color: teal,
                  fontSize: 11,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 1.2,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                'Inscription ${widget.actor.label}',
                style: const TextStyle(
                  color: ink,
                  fontSize: 27,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 18),
              PortalCard(
                child: _complete
                    ? Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          const Icon(
                            Icons.check_circle_outline,
                            color: teal,
                            size: 42,
                          ),
                          const SizedBox(height: 10),
                          const Text(
                            'Votre compte est créé.',
                            style: TextStyle(
                              color: ink,
                              fontSize: 20,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 14),
                          FilledButton(
                            onPressed: () => Navigator.of(context).pop(true),
                            child: const Text('Se connecter'),
                          ),
                        ],
                      )
                    : Form(
                        key: _form,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            _field(_firstName, 'Prénom', maxLength: 100),
                            _field(_lastName, 'Nom', maxLength: 100),
                            _field(
                              _email,
                              'E-mail',
                              maxLength: 255,
                              keyboard: TextInputType.emailAddress,
                              validate: (value) =>
                                  value == null ||
                                      !RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$')
                                          .hasMatch(value.trim())
                                  ? 'Saisissez une adresse e-mail valide.'
                                  : null,
                            ),
                            _field(
                              _password,
                              'Mot de passe',
                              maxLength: 128,
                              obscure: _hidePassword,
                              suffix: IconButton(
                                tooltip: _hidePassword ? 'Afficher' : 'Masquer',
                                onPressed: () => setState(
                                  () => _hidePassword = !_hidePassword,
                                ),
                                icon: Icon(
                                  _hidePassword
                                      ? Icons.visibility_outlined
                                      : Icons.visibility_off_outlined,
                                ),
                              ),
                              validate: (value) =>
                                  value == null || value.length < 8
                                  ? 'Au moins 8 caractères.'
                                  : null,
                            ),
                            _field(
                              _confirmation,
                              'Confirmer le mot de passe',
                              obscure: _hidePassword,
                              validate: (value) => value != _password.text
                                  ? 'Les mots de passe ne correspondent pas.'
                                  : null,
                            ),
                            if (_carrier) ...[
                              const Text(
                                'Votre véhicule',
                                style: TextStyle(
                                  color: ink,
                                  fontSize: 19,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              const SizedBox(height: 12),
                              _field(_plate, 'Immatriculation', maxLength: 20),
                              _field(
                                _capacity,
                                'Capacité maximale (kg)',
                                keyboard: TextInputType.number,
                                validate: (value) {
                                  final n = int.tryParse(value?.trim() ?? '');
                                  return n == null || n <= 0 || n > 2147483647
                                      ? 'Saisissez une capacité entière positive.'
                                      : null;
                                },
                              ),
                            ],
                            if (_error != null) ...[
                              Semantics(
                                liveRegion: true,
                                child: Text(
                                  _error!,
                                  style: const TextStyle(
                                    color: Color(0xff882c1d),
                                  ),
                                ),
                              ),
                              const SizedBox(height: 12),
                            ],
                            if (_busy) const LinearProgressIndicator(),
                            FilledButton(
                              onPressed: _busy ? null : _submit,
                              child: const Text('Créer mon compte'),
                            ),
                          ],
                        ),
                      ),
              ),
            ],
          ),
        ),
      ),
    ),
  );
}
