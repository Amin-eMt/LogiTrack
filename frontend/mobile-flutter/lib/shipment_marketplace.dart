import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';

import 'api_errors.dart';
import 'location_picker.dart';
import 'mobile_ui.dart';

import 'package:latlong2/latlong.dart';

class ShipmentMarketplace extends StatefulWidget {
  const ShipmentMarketplace({
    super.key,
    required this.gateway,
    required this.accessToken,
    required this.subject,
    required this.isCarrier,
    required this.onSessionExpired,
    required this.onOpenMission,
    required this.onOpenTracking,
    required this.refreshAccessToken,
  });

  final String gateway;
  final String accessToken;
  final String subject;
  final bool isCarrier;
  final VoidCallback onSessionExpired;
  final Future<void> Function(String shipmentId) onOpenMission;
  final void Function(
    String shipmentId,
    String origin,
    String destination,
    double? originLatitude,
    double? originLongitude,
    double? destinationLatitude,
    double? destinationLongitude,
  )
  onOpenTracking;
  final Future<String?> Function() refreshAccessToken;

  @override
  State<ShipmentMarketplace> createState() => _ShipmentMarketplaceState();
}

class _ShipmentMarketplaceState extends State<ShipmentMarketplace> {
  final _form = GlobalKey<FormState>();
  final _origin = TextEditingController();
  final _destination = TextEditingController();
  final _goods = TextEditingController();
  final _weight = TextEditingController();
  final _price = TextEditingController();
  final _days = TextEditingController();
  LatLng? _originPoint;
  LatLng? _destinationPoint;
  bool _busy = false;
  bool _creating = false;
  String? _error;
  String? _notice;
  List<Map<String, dynamic>> _requests = [];
  List<Map<String, dynamic>> _offers = [];
  Map<String, dynamic>? _selected;
  Map<String, dynamic>? _assignment;
  late String _accessToken;

  Widget _placeButton(
    BuildContext context,
    TextEditingController controller,
    bool isOrigin,
  ) => Padding(
    padding: const EdgeInsets.only(bottom: 10),
    child: OutlinedButton.icon(
      onPressed: _busy
          ? null
          : () async {
              final picked = await showLocationPicker(
                context,
                title: isOrigin
                    ? 'Choisir le départ'
                    : 'Choisir la destination',
                initialLabel: controller.text.isEmpty ? null : controller.text,
                initialPoint: isOrigin ? _originPoint : _destinationPoint,
              );
              if (picked != null && mounted) {
                setState(() {
                  controller.text = picked.label;
                  if (isOrigin) {
                    _originPoint = picked.point;
                  } else {
                    _destinationPoint = picked.point;
                  }
                });
              }
            },
      icon: Icon(isOrigin ? Icons.trip_origin : Icons.place_outlined),
      label: Text(
        controller.text.isEmpty
            ? (isOrigin
                  ? 'Choisir le départ sur la carte'
                  : 'Choisir la destination sur la carte')
            : controller.text,
      ),
    ),
  );

  @override
  void initState() {
    super.initState();
    _accessToken = widget.accessToken;
    unawaited(_loadRequests());
  }

  @override
  void didUpdateWidget(covariant ShipmentMarketplace oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.accessToken != widget.accessToken) {
      _accessToken = widget.accessToken;
    }
  }

  @override
  void dispose() {
    _origin.dispose();
    _destination.dispose();
    _goods.dispose();
    _weight.dispose();
    _price.dispose();
    _days.dispose();
    super.dispose();
  }

  Future<dynamic> _api(
    String path, {
    String method = 'GET',
    Map<String, dynamic>? body,
    bool retriedAfterRefresh = false,
  }) async {
    final client = HttpClient()
      ..connectionTimeout = const Duration(seconds: 10);
    try {
      final request = await client.openUrl(
        method,
        Uri.parse('${widget.gateway}$path'),
      );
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
      final text = await utf8.decoder
          .bind(response)
          .join()
          .timeout(const Duration(seconds: 20));
      if (response.statusCode == HttpStatus.unauthorized) {
        if (!retriedAfterRefresh) {
          final refreshedToken = await widget.refreshAccessToken();
          if (refreshedToken == null) {
            throw const _MarketplaceSessionExpired();
          }
          _accessToken = refreshedToken;
          return await _api(
            path,
            method: method,
            body: body,
            retriedAfterRefresh: true,
          );
        }
        throw const _MarketplaceSessionExpired();
      }
      if (response.statusCode < 200 || response.statusCode >= 300) {
        final isAcceptingOffer =
            method == 'POST' &&
            path.startsWith('/api/shipments/offers/') &&
            path.endsWith('/accept');
        String? conflictMessage;
        if (response.statusCode == HttpStatus.conflict && isAcceptingOffer) {
          try {
            final payload = jsonDecode(text);
            final message = payload is Map<String, dynamic>
                ? payload['message'] as String?
                : null;
            if (message?.contains('véhicule disponible') == true ||
                message?.contains('véhicule Fleet') == true) {
              conflictMessage = 'Cette offre ne peut pas être attribuée : le transporteur doit finaliser son profil Fleet et enregistrer un véhicule disponible. Demandez-lui de republier son offre après cette étape.';
            } else if (message?.contains('capacité') == true) {
              conflictMessage = 'Le véhicule proposé ne peut pas transporter le poids indiqué. L’offre est restée en attente; choisissez une autre proposition.';
            } else if (message?.contains('réservé') == true) {
              conflictMessage = 'Le véhicule ou le transporteur est déjà affecté à une autre mission. Actualisez les offres ou choisissez un autre transporteur.';
            }
          } on FormatException {
            // Keep the standard conflict message when the server body is not JSON.
          }
        }
        throw ApiFailure(
          response.statusCode,
          messageOverride:
              conflictMessage ??
              (response.statusCode == HttpStatus.conflict && isAcceptingOffer
                  ? 'Impossible d’accepter cette offre dans l’état actuel. Actualisez les offres puis réessayez.'
                  : null),
        );
      }
      return text.isEmpty ? null : jsonDecode(text);
    } finally {
      client.close(force: true);
    }
  }

  Future<void> _run(Future<void> Function() action) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
      _notice = null;
    });
    try {
      await action();
    } on _MarketplaceSessionExpired {
      widget.onSessionExpired();
      if (mounted) {
        setState(() => _error = 'Session refusée. Reconnectez-vous.');
      }
    } on ApiFailure catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on TimeoutException {
      if (mounted) {
        setState(() => _error = 'Le service ne répond pas. Réessayez.');
      }
    } on SocketException {
      if (mounted) {
        setState(() => _error = 'Connexion à la passerelle impossible.');
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Opération non confirmée. Réessayez.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _loadRequests() => _run(() async {
    final path = widget.isCarrier
        ? '/api/shipments/requests'
        : '/api/shipments/requests/client/${Uri.encodeComponent(widget.subject)}';
    final result = await _api(path);
    if (result is! List) {
      throw const FormatException('Liste de demandes invalide');
    }
    if (!mounted) return;
    setState(() {
      _requests = result.whereType<Map<String, dynamic>>().toList();
      _selected = null;
      _offers = [];
      _assignment = null;
      _creating = false;
    });
  });

  Future<void> _openRequest(Map<String, dynamic> request) => _run(() async {
    final id = request['id'];
    if (id is! String) throw const FormatException('Identifiant invalide');
    final result = await _api('/api/shipments/requests/$id/offers');
    if (result is! List) throw const FormatException('Liste d’offres invalide');
    final allOffers = result.whereType<Map<String, dynamic>>().toList();
    final ownOffers = widget.isCarrier
        ? allOffers
              .where((offer) => offer['carrierUserId'] == widget.subject)
              .toList()
        : allOffers;
    Map<String, dynamic>? assignment;
    if (request['status'] == 'ACCEPTED') {
      try {
        final value = await _api('/api/shipments/$id/assignment');
        if (value is Map<String, dynamic>) assignment = value;
      } on ApiFailure catch (error) {
        if (error.status != 404) rethrow;
      }
    }
    if (!mounted) return;
    setState(() {
      _selected = request;
      _offers = ownOffers;
      _assignment = assignment;
      _creating = false;
    });
  });

  Future<void> _createRequest() {
    if (!_form.currentState!.validate()) return Future.value();
    return _run(() async {
      final result = await _api(
        '/api/shipments/requests',
        method: 'POST',
        body: {
          'clientUserId': widget.subject,
          'origin': _origin.text.trim(),
          'destination': _destination.text.trim(),
          'originLatitude': _originPoint?.latitude,
          'originLongitude': _originPoint?.longitude,
          'destinationLatitude': _destinationPoint?.latitude,
          'destinationLongitude': _destinationPoint?.longitude,
          'goodsDescription': _goods.text.trim(),
          'weightKg': int.parse(_weight.text.trim()),
        },
      );
      if (result is! Map<String, dynamic>) {
        throw const FormatException('Réponse de demande invalide');
      }
      _origin.clear();
      _destination.clear();
      _originPoint = null;
      _destinationPoint = null;
      _goods.clear();
      _weight.clear();
      if (!mounted) return;
      setState(() {
        _creating = false;
        _requests = [result, ..._requests];
        _notice = 'Votre demande est publiée. Les transporteurs peuvent proposer leur offre.';
      });
    });
  }

  Future<void> _submitOffer(Map<String, dynamic> request) {
    if (!_form.currentState!.validate()) return Future.value();
    final id = request['id'] as String;
    return _run(() async {
      final result = await _api(
        '/api/shipments/requests/$id/offers',
        method: 'POST',
        body: {
          'requestId': id,
          'carrierUserId': widget.subject,
          'price': double.parse(_price.text.trim().replaceAll(',', '.')),
          'estimatedDeliveryDays': int.parse(_days.text.trim()),
        },
      );
      if (result is! Map<String, dynamic>) {
        throw const FormatException('Réponse d’offre invalide');
      }
      _price.clear();
      _days.clear();
      if (!mounted) return;
      setState(() {
        _offers = [..._offers, result];
        _notice = 'Votre proposition a été envoyée à l’expéditeur.';
      });
    });
  }

  Future<void> _acceptOffer(Map<String, dynamic> offer) => _run(() async {
    final offerId = offer['id'];
    if (offerId is! String) throw const FormatException('Offre invalide');
    final result = await _api(
      '/api/shipments/offers/$offerId/accept',
      method: 'POST',
    );
    if (result is! Map<String, dynamic>) {
      throw const FormatException('Réponse d’affectation invalide');
    }
    final shipmentId = result['id'] ?? result['shipmentId'];
    if (shipmentId is! String || shipmentId.isEmpty) {
      throw const FormatException('Identifiant d’expédition absent');
    }
    final request = _selected;
    final origin = request?['origin']?.toString() ?? 'Départ';
    final destination = request?['destination']?.toString() ?? 'Arrivée';
    if (!mounted) return;
    setState(() {
      _assignment = result;
      _selected = {...?_selected, 'status': 'ACCEPTED'};
      _offers = _offers
          .map(
            (item) =>
                item['id'] == offerId ? {...item, 'status': 'ACCEPTED'} : item,
          )
          .toList();
      _notice = 'Offre acceptée. La mission est créée.';
    });
    widget.onOpenTracking(
      shipmentId,
      origin,
      destination,
      (request?['originLatitude'] as num?)?.toDouble(),
      (request?['originLongitude'] as num?)?.toDouble(),
      (request?['destinationLatitude'] as num?)?.toDouble(),
      (request?['destinationLongitude'] as num?)?.toDouble(),
    );
  });

  Future<void> _rejectOffer(Map<String, dynamic> offer) async {
    final shouldReject = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Refuser cette proposition ?'),
        content: const Text(
          'Seule cette offre sera refusée. Votre demande restera ouverte pour les autres propositions.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text('Garder l’offre'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: const Text('Refuser l’offre'),
          ),
        ],
      ),
    );
    if (shouldReject != true || !mounted) return;
    await _run(() async {
      final offerId = offer['id'];
      if (offerId is! String) throw const FormatException('Offre invalide');
      final result = await _api(
        '/api/shipments/offers/$offerId/reject',
        method: 'POST',
      );
      if (result is! Map<String, dynamic>) {
        throw const FormatException('Réponse de refus invalide');
      }
      if (!mounted) return;
      setState(() {
        _offers = _offers
            .map((item) => item['id'] == offerId ? result : item)
            .toList();
        _notice = 'Proposition refusée. Votre demande reste ouverte.';
      });
    });
  }

  String _statusLabel(Object? status) => switch (status) {
    'OPEN' => 'Ouverte',
    'PENDING' => 'En attente',
    'ACCEPTED' => 'Acceptée',
    'REJECTED' => 'Refusée',
    'ASSIGNED' => 'Affectée',
    'IN_TRANSIT' => 'En cours',
    'DELIVERED' => 'Livrée',
    _ => status?.toString() ?? 'État inconnu',
  };

  String _value(Map<String, dynamic> row, String key) =>
      row[key]?.toString() ?? '—';

  Widget _textField(
    TextEditingController controller,
    String label, {
    TextInputType? keyboard,
    String? Function(String?)? validator,
    int maxLines = 1,
  }) => Padding(
    padding: const EdgeInsets.only(bottom: 12),
    child: TextFormField(
      controller: controller,
      enabled: !_busy,
      keyboardType: keyboard,
      maxLines: maxLines,
      decoration: InputDecoration(labelText: label),
      validator:
          validator ??
          (value) => value == null || value.trim().isEmpty
              ? 'Ce champ est obligatoire.'
              : null,
    ),
  );

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Text(
        widget.isCarrier
            ? 'Demandes à transporter'
            : 'Mes demandes de transport',
        style: const TextStyle(
          color: ink,
          fontSize: 25,
          fontWeight: FontWeight.w800,
        ),
      ),
      const SizedBox(height: 6),
      Text(
        widget.isCarrier
            ? 'Parcourez les trajets et envoyez votre proposition.'
            : 'Publiez votre trajet, comparez les propositions et choisissez votre transporteur.',
        style: const TextStyle(color: muted, height: 1.4),
      ),
      const SizedBox(height: 16),
      if (_error != null) ...[
        Semantics(
          liveRegion: true,
          child: Text(
            _error!,
            style: const TextStyle(color: Color(0xff882c1d)),
          ),
        ),
        const SizedBox(height: 10),
      ],
      if (_notice != null) ...[
        Semantics(
          liveRegion: true,
          child: Text(
            _notice!,
            style: const TextStyle(color: teal, fontWeight: FontWeight.w600),
          ),
        ),
        const SizedBox(height: 10),
      ],
      if (_busy) const LinearProgressIndicator(),
      if (_selected case final request?) ...[
        Align(
          alignment: Alignment.centerLeft,
          child: TextButton.icon(
            onPressed: _busy ? null : _loadRequests,
            icon: const Icon(Icons.arrow_back),
            label: const Text('Toutes les demandes'),
          ),
        ),
        PortalCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${_value(request, 'origin')}  →  ${_value(request, 'destination')}',
                style: const TextStyle(
                  color: ink,
                  fontSize: 19,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                '${_value(request, 'goodsDescription')} · ${_value(request, 'weightKg')} kg',
              ),
              const SizedBox(height: 8),
              Text(
                'Statut : ${_statusLabel(request['status'])}',
                style: const TextStyle(
                  color: teal,
                  fontWeight: FontWeight.w700,
                ),
              ),
              if (_assignment case final assignment?) ...[
                const Divider(height: 24),
                Text(
                  'Mission ${_statusLabel(assignment['status'])}',
                  style: const TextStyle(
                    color: ink,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Text('Véhicule : ${_value(assignment, 'vehiclePlate')}'),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    if (widget.isCarrier)
                      FilledButton.icon(
                        onPressed: () async =>
                            widget.onOpenMission(_value(assignment, 'id')),
                        icon: const Icon(Icons.route_outlined),
                        label: const Text('Voir la mission'),
                      ),
                    OutlinedButton.icon(
                      onPressed: () => widget.onOpenTracking(
                        _value(assignment, 'id'),
                        _value(request, 'origin'),
                        _value(request, 'destination'),
                        (request['originLatitude'] as num?)?.toDouble(),
                        (request['originLongitude'] as num?)?.toDouble(),
                        (request['destinationLatitude'] as num?)?.toDouble(),
                        (request['destinationLongitude'] as num?)?.toDouble(),
                      ),
                      icon: const Icon(Icons.map_outlined),
                      label: const Text('Suivre sur la carte'),
                    ),
                  ],
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 16),
        Text(
          widget.isCarrier ? 'Ma proposition' : 'Propositions reçues',
          style: const TextStyle(
            color: ink,
            fontSize: 19,
            fontWeight: FontWeight.w800,
          ),
        ),
        const SizedBox(height: 8),
        if (_offers.isEmpty)
          const PortalCard(child: Text('Aucune proposition pour le moment.')),
        for (final offer in _offers) ...[
          PortalCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        '${_value(offer, 'price')} MAD',
                        style: const TextStyle(
                          color: ink,
                          fontSize: 19,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    Text('${_value(offer, 'estimatedDeliveryDays')} jour(s)'),
                  ],
                ),
                const SizedBox(height: 7),
                Text('Statut : ${_statusLabel(offer['status'])}'),
                if (!widget.isCarrier &&
                    request['status'] == 'OPEN' &&
                    offer['status'] == 'PENDING')
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: Wrap(
                      spacing: 10,
                      runSpacing: 8,
                      children: [
                        FilledButton.icon(
                          onPressed: _busy ? null : () => _acceptOffer(offer),
                          icon: const Icon(Icons.check_circle_outline),
                          label: const Text('Accepter'),
                        ),
                        OutlinedButton.icon(
                          onPressed: _busy ? null : () => _rejectOffer(offer),
                          icon: const Icon(Icons.close),
                          label: const Text('Refuser'),
                          style: OutlinedButton.styleFrom(
                            foregroundColor: const Color(0xffa63f35),
                            side: const BorderSide(color: Color(0xffe5c6c0)),
                          ),
                        ),
                      ],
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 9),
        ],
        if (widget.isCarrier &&
            request['status'] == 'OPEN' &&
            _offers.isEmpty) ...[
          const SizedBox(height: 10),
          PortalCard(
            child: Form(
              key: _form,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Text(
                    'Votre proposition',
                    style: TextStyle(
                      color: ink,
                      fontSize: 18,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 12),
                  _textField(
                    _price,
                    'Prix proposé (MAD)',
                    keyboard: const TextInputType.numberWithOptions(
                      decimal: true,
                    ),
                    validator: (value) {
                      final parsed = double.tryParse(
                        (value ?? '').trim().replaceAll(',', '.'),
                      );
                      return parsed == null || !parsed.isFinite || parsed <= 0
                          ? 'Saisissez un prix positif.'
                          : null;
                    },
                  ),
                  _textField(
                    _days,
                    'Délai estimé (jours)',
                    keyboard: TextInputType.number,
                    validator: (value) {
                      final parsed = int.tryParse((value ?? '').trim());
                      return parsed == null || parsed <= 0
                          ? 'Saisissez un nombre de jours positif.'
                          : null;
                    },
                  ),
                  FilledButton(
                    onPressed: _busy ? null : () => _submitOffer(request),
                    child: const Text('Envoyer ma proposition'),
                  ),
                ],
              ),
            ),
          ),
        ],
      ] else if (_creating) ...[
        Align(
          alignment: Alignment.centerLeft,
          child: TextButton.icon(
            onPressed: _busy ? null : () => setState(() => _creating = false),
            icon: const Icon(Icons.arrow_back),
            label: const Text('Retour aux demandes'),
          ),
        ),
        PortalCard(
          child: Form(
            key: _form,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Text(
                  'Décrivez votre transport',
                  style: TextStyle(
                    color: ink,
                    fontSize: 19,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 12),
                _placeButton(context, _origin, true),
                _placeButton(context, _destination, false),
                _textField(_goods, 'Marchandise', maxLines: 2),
                _textField(
                  _weight,
                  'Poids (kg)',
                  keyboard: TextInputType.number,
                  validator: (value) {
                    final parsed = int.tryParse((value ?? '').trim());
                    return parsed == null || parsed <= 0
                        ? 'Saisissez un poids positif en kilogrammes.'
                        : null;
                  },
                ),
                FilledButton(
                  onPressed: _busy ? null : _createRequest,
                  child: const Text('Publier la demande'),
                ),
              ],
            ),
          ),
        ),
      ] else ...[
        if (!widget.isCarrier)
          Align(
            alignment: Alignment.centerRight,
            child: FilledButton.icon(
              onPressed: _busy
                  ? null
                  : () => setState(() {
                      _creating = true;
                      _originPoint = null;
                      _destinationPoint = null;
                      _error = null;
                      _notice = null;
                    }),
              icon: const Icon(Icons.add),
              label: const Text('Nouvelle demande'),
            ),
          ),
        const SizedBox(height: 12),
        if (_requests.isEmpty && !_busy)
          PortalCard(
            child: Text(
              widget.isCarrier
                  ? 'Aucune demande ouverte pour le moment.'
                  : 'Vous n’avez pas encore publié de demande.',
            ),
          ),
        for (final request in _requests) ...[
          Card(
            child: InkWell(
              borderRadius: BorderRadius.circular(16),
              onTap: _busy ? null : () => _openRequest(request),
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            '${_value(request, 'origin')}  →  ${_value(request, 'destination')}',
                            style: const TextStyle(
                              color: ink,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                        const Icon(Icons.chevron_right, color: teal),
                      ],
                    ),
                    const SizedBox(height: 7),
                    Text(
                      '${_value(request, 'goodsDescription')} · ${_value(request, 'weightKg')} kg',
                      style: const TextStyle(color: muted),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      '${_statusLabel(request['status'])}  ·  Voir les ${widget.isCarrier ? 'propositions' : 'offres'}',
                      style: const TextStyle(
                        color: teal,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(height: 10),
        ],
        Align(
          alignment: Alignment.center,
          child: TextButton.icon(
            onPressed: _busy ? null : _loadRequests,
            icon: const Icon(Icons.refresh),
            label: const Text('Actualiser'),
          ),
        ),
      ],
    ],
  );
}

class _MarketplaceSessionExpired implements Exception {
  const _MarketplaceSessionExpired();
}
