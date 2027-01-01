import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:file_picker/file_picker.dart';

import 'mobile_ui.dart';

enum RegistrationActor { client, carrier }

String _documentMimeType(String name) {
  final extension = name.split('.').last.toLowerCase();
  return switch (extension) {
    'pdf' => 'application/pdf',
    'jpg' || 'jpeg' => 'image/jpeg',
    'png' => 'image/png',
    _ => 'application/octet-stream',
  };
}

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

typedef RegistrationSubmit = Future<int> Function(
  Map<String, dynamic> payload,
  PlatformFile? document,
);

Future<int> submitRegistration(
  String endpoint,
  Map<String, dynamic> payload,
  PlatformFile? document,
) async {
  final client = HttpClient()..connectionTimeout = const Duration(seconds: 10);
  try {
    final request = await client.postUrl(Uri.parse(endpoint));
    if (payload['type'] == 'TRANSPORTEUR') {
      if (document?.bytes == null) throw const RegistrationFailure(400);
      final boundary = 'LogiTrack${DateTime.now().microsecondsSinceEpoch}';
      request.headers.set(
        HttpHeaders.contentTypeHeader,
        'multipart/form-data; boundary=$boundary',
      );
      request.write('--$boundary\r\n');
      request.write('Content-Disposition: form-data; name="registration"\r\n');
      request.write('Content-Type: application/json; charset=utf-8\r\n\r\n');
      request.write(jsonEncode(payload));
      request.write('\r\n--$boundary\r\n');
      request.write(
        'Content-Disposition: form-data; name="document"; filename="${document!.name.replaceAll('"', '')}"\r\n',
      );
      request.write(
        'Content-Type: ${_documentMimeType(document.name)}\r\n\r\n',
      );
      request.add(document.bytes!);
      request.write('\r\n--$boundary--\r\n');
    } else {
      request.headers.contentType = ContentType.json;
      request.write(jsonEncode(payload));
    }
    final response = await request.close().timeout(const Duration(seconds: 20));
    final status = response.statusCode;
    await response.drain<void>().timeout(const Duration(seconds: 20));
    final expected = payload['type'] == 'TRANSPORTEUR' ? 202 : 201;
    if (status != expected) throw RegistrationFailure(status);
    return status;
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
    this.pickDocument,
  });
  final RegistrationActor actor;
  final String endpoint;
  final RegistrationSubmit? submit;
  final Future<PlatformFile?> Function()? pickDocument;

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
  PlatformFile? _document;
  bool _busy = false;
  bool _complete = false;
  bool _hidePassword = true;
  String? _error;
  late RegistrationActor _actor = widget.actor;

  bool get _carrier => _actor == RegistrationActor.carrier;

  Future<void> _pickDocument() async {
    final picked = widget.pickDocument != null
        ? await widget.pickDocument!()
        : (await FilePicker.platform.pickFiles(
            type: FileType.custom,
            allowedExtensions: const ['pdf', 'jpg', 'jpeg', 'png'],
            withData: true,
          ))?.files.single;
    if (!mounted || picked == null) return;
    if (picked.size > 5 * 1024 * 1024 || picked.bytes == null) {
      setState(() {
        _document = null;
        _error = 'Choisissez un PDF ou une image de 5 Mio maximum.';
      });
      return;
    }
    setState(() {
      _document = picked;
      _error = null;
    });
  }

  void _selectActor(RegistrationActor actor) {
    if (_busy || _actor == actor) return;
    setState(() {
      _actor = actor;
      _error = null;
      _complete = false;
    });
    _form.currentState?.reset();
  }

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
      'type': _actor.apiValue,
      if (_carrier) 'immatriculation': _plate.text.trim(),
      if (_carrier) 'capaciteKg': int.parse(_capacity.text.trim()),
    };
    try {
      if (_carrier && _document == null && widget.submit == null) {
        setState(() => _error = 'Joignez votre permis ou justificatif.');
        return;
      }
      await (widget.submit ??
          (data, document) => submitRegistration(
            widget.endpoint,
            data,
            document,
          ))(payload, _document);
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
      title: const Row(
        children: [
          BrandMark(),
          SizedBox(width: 12),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text('LogiTrack'),
              Text(
                'Créer un compte',
                style: TextStyle(fontSize: 12, color: Color(0xff9cb5c2)),
              ),
            ],
          ),
        ],
      ),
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
                'Créer votre compte',
                style: const TextStyle(
                  color: ink,
                  fontSize: 27,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 16),
              SegmentedButton<RegistrationActor>(
                segments: const [
                  ButtonSegment(
                    value: RegistrationActor.client,
                    icon: Icon(Icons.inventory_2_outlined),
                    label: Text('Expéditeur (client)'),
                  ),
                  ButtonSegment(
                    value: RegistrationActor.carrier,
                    icon: Icon(Icons.local_shipping_outlined),
                    label: Text('Transporteur'),
                  ),
                ],
                selected: {_actor},
                onSelectionChanged: _complete
                    ? null
                    : (selection) => _selectActor(selection.first),
                style: ButtonStyle(
                  foregroundColor: WidgetStateProperty.resolveWith(
                    (states) => states.contains(WidgetState.selected)
                        ? Colors.white
                        : ink,
                  ),
                  backgroundColor: WidgetStateProperty.resolveWith(
                    (states) => states.contains(WidgetState.selected)
                        ? teal
                        : Colors.white,
                  ),
                  side: WidgetStateProperty.all(
                    const BorderSide(color: border),
                  ),
                ),
              ),
              const SizedBox(height: 10),
              Text(
                _carrier
                    ? 'Le transporteur doit compléter ses informations de véhicule. Son accès sera activé après validation par l’administrateur.'
                    : 'Créez votre compte expéditeur pour publier et suivre vos demandes de transport.',
                style: const TextStyle(color: muted, height: 1.4),
              ),
              const SizedBox(height: 18),
              PortalCard(
                child: _complete
                    ? Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Icon(
                            _carrier
                                ? Icons.hourglass_top_rounded
                                : Icons.check_circle_outline,
                            color: teal,
                            size: 42,
                          ),
                          const SizedBox(height: 10),
                          Text(
                            _carrier
                                ? 'En attente de validation administrateur'
                                : 'Votre compte est créé.',
                            style: TextStyle(
                              color: ink,
                              fontSize: 20,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          if (_carrier) ...[
                            const SizedBox(height: 8),
                            const Text(
                              'Votre accès transporteur reste en attente. Vous pourrez utiliser les fonctionnalités transporteur après validation de votre dossier par l’administrateur.',
                              style: TextStyle(color: muted, height: 1.45),
                            ),
                          ],
                          const SizedBox(height: 14),
                          FilledButton(
                            onPressed: () =>
                                Navigator.of(context).pop(!_carrier),
                            child: Text(
                              _carrier ? 'Retour à l’accueil' : 'Se connecter',
                            ),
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
                              const SizedBox(height: 2),
                              OutlinedButton.icon(
                                onPressed: _busy ? null : _pickDocument,
                                icon: const Icon(Icons.upload_file_outlined),
                                label: Text(
                                  _document == null
                                      ? 'Joindre permis / justificatif'
                                      : 'Document : ${_document!.name}',
                                ),
                              ),
                              const Padding(
                                padding: EdgeInsets.only(bottom: 12),
                                child: Text(
                                  'PDF, JPEG ou PNG — 5 Mio maximum',
                                  style: TextStyle(color: muted, fontSize: 12),
                                ),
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
