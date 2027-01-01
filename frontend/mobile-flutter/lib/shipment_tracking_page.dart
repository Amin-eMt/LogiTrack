import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import 'mobile_ui.dart';

class ShipmentTrackingPage extends StatefulWidget {
  const ShipmentTrackingPage({
    super.key,
    required this.gateway,
    required this.accessToken,
    required this.refreshAccessToken,
    required this.onSessionExpired,
    required this.shipmentId,
    required this.origin,
    required this.destination,
    this.originLatitude,
    this.originLongitude,
    this.destinationLatitude,
    this.destinationLongitude,
  });

  final String gateway;
  final String accessToken;
  final Future<String?> Function() refreshAccessToken;
  final VoidCallback onSessionExpired;
  final String shipmentId;
  final String origin;
  final String destination;
  final double? originLatitude;
  final double? originLongitude;
  final double? destinationLatitude;
  final double? destinationLongitude;

  @override
  State<ShipmentTrackingPage> createState() => _ShipmentTrackingPageState();
}

class _ShipmentTrackingPageState extends State<ShipmentTrackingPage> {
  static const _moroccoCenter = LatLng(31.7917, -7.0926);
  final _mapController = MapController();
  Timer? _pollTimer;
  LatLng? _position;
  DateTime? _measuredAt;
  String? _error;
  bool _loading = false;
  bool _centerOnNextPosition = true;
  bool _missionStarted = false;
  late String _accessToken = widget.accessToken;

  LatLng? get _originPoint =>
      _validPoint(widget.originLatitude, widget.originLongitude);
  LatLng? get _destinationPoint =>
      _validPoint(widget.destinationLatitude, widget.destinationLongitude);

  LatLng? _validPoint(double? latitude, double? longitude) {
    if (latitude == null ||
        longitude == null ||
        latitude.abs() > 90 ||
        longitude.abs() > 180) {
      return null;
    }
    return LatLng(latitude, longitude);
  }

  @override
  void didUpdateWidget(covariant ShipmentTrackingPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.accessToken != widget.accessToken) {
      _accessToken = widget.accessToken;
    }
  }

  @override
  void initState() {
    super.initState();
    unawaited(_refresh());
    _pollTimer = Timer.periodic(
      const Duration(seconds: 10),
      (_) => unawaited(_refresh()),
    );
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  Future<void> _refresh() async {
    if (_loading) return;
    _loading = true;
    final client = HttpClient()..connectionTimeout = const Duration(seconds: 8);
    try {
      Future<(int, String)> send(String token) async {
        final request = await client.getUrl(
          Uri.parse(
            '${widget.gateway}/api/tracking/${widget.shipmentId}/current',
          ),
        );
        request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
        final response = await request.close().timeout(
          const Duration(seconds: 12),
        );
        final text = await utf8.decoder
            .bind(response)
            .join()
            .timeout(const Duration(seconds: 12));
        return (response.statusCode, text);
      }

      var (status, text) = await send(_accessToken);
      var refreshFailed = false;
      if (status == HttpStatus.unauthorized) {
        final refreshedToken = await widget.refreshAccessToken();
        if (refreshedToken != null && refreshedToken.isNotEmpty) {
          _accessToken = refreshedToken;
          (status, text) = await send(refreshedToken);
        } else {
          refreshFailed = true;
        }
      }

      if (!mounted) return;
      if (status == HttpStatus.notFound) {
        setState(() {
          _missionStarted = true;
          _error = null;
        });
        return;
      }
      if (status == HttpStatus.conflict) {
        setState(() {
          _missionStarted = false;
          _error = null;
        });
        return;
      }
      if (status == HttpStatus.unauthorized) {
        widget.onSessionExpired();
        setState(
          () => _error = refreshFailed
              ? 'Session expirée. Reconnectez-vous.'
              : 'Session refusée. Reconnectez-vous.',
        );
        return;
      }
      if (status < 200 || status >= 300) {
        setState(() => _error = 'Suivi temporairement indisponible.');
        return;
      }
      final value = jsonDecode(text);
      if (value is! Map<String, dynamic>) {
        setState(() => _error = 'Réponse de suivi invalide.');
        return;
      }
      final latitude = (value['latitude'] as num?)?.toDouble();
      final longitude = (value['longitude'] as num?)?.toDouble();
      if (latitude == null ||
          longitude == null ||
          !latitude.isFinite ||
          !longitude.isFinite ||
          latitude.abs() > 90 ||
          longitude.abs() > 180) {
        setState(() => _error = 'Coordonnées GPS invalides.');
        return;
      }
      final measuredAt = DateTime.tryParse(
        value['measuredAtUtc']?.toString() ?? '',
      );
      final nextPosition = LatLng(latitude, longitude);
      setState(() {
        _missionStarted = true;
        _position = nextPosition;
        _measuredAt = measuredAt?.toLocal();
        _error = null;
      });
      if (_centerOnNextPosition) {
        final origin = _originPoint;
        final destination = _destinationPoint;
        if (origin != null && destination != null) {
          _mapController.fitCamera(
            CameraFit.bounds(
              bounds: LatLngBounds.fromPoints([
                origin,
                destination,
                nextPosition,
              ]),
              padding: const EdgeInsets.all(48),
            ),
          );
        } else {
          _mapController.move(nextPosition, 14);
        }
        _centerOnNextPosition = false;
      }
    } on SocketException {
      if (mounted) setState(() => _error = 'Passerelle inaccessible.');
    } on TimeoutException {
      if (mounted) setState(() => _error = 'Le suivi ne répond pas.');
    } on FormatException {
      if (mounted) setState(() => _error = 'Réponse de suivi invalide.');
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Suivi temporairement indisponible.');
      }
    } finally {
      client.close(force: true);
      _loading = false;
      if (mounted) setState(() {});
    }
  }

  String get _status {
    if (_position != null) return 'Position du transporteur actualisée';
    if (_missionStarted) return 'Mission démarrée · première position attendue';
    return 'En attente du démarrage par le transporteur';
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      backgroundColor: navy,
      foregroundColor: Colors.white,
      title: const Text('Suivi du transport'),
      actions: [
        IconButton(
          tooltip: 'Actualiser',
          onPressed: _loading ? null : _refresh,
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: SafeArea(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 14, 16, 12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${widget.origin}  →  ${widget.destination}',
                  style: const TextStyle(
                    color: ink,
                    fontSize: 18,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                Row(
                  children: [
                    Icon(
                      _position == null
                          ? Icons.hourglass_top_rounded
                          : Icons.my_location,
                      color: teal,
                      size: 18,
                    ),
                    const SizedBox(width: 7),
                    Expanded(
                      child: Text(
                        _status,
                        style: const TextStyle(color: muted),
                      ),
                    ),
                  ],
                ),
                if (_measuredAt != null)
                  Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Text(
                      'Dernière position : ${MaterialLocalizations.of(context).formatTimeOfDay(TimeOfDay.fromDateTime(_measuredAt!))}',
                      style: const TextStyle(color: muted, fontSize: 12),
                    ),
                  ),
                if (_error != null)
                  Padding(
                    padding: const EdgeInsets.only(top: 5),
                    child: Text(
                      _error!,
                      style: const TextStyle(color: Color(0xff882c1d)),
                    ),
                  ),
              ],
            ),
          ),
          Expanded(
            child: FlutterMap(
              mapController: _mapController,
              options: const MapOptions(
                initialCenter: _moroccoCenter,
                initialZoom: 5.2,
                minZoom: 3,
                maxZoom: 18,
              ),
              children: [
                TileLayer(
                  urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                  userAgentPackageName: 'com.logitrack.mobile',
                ),
                if (_originPoint != null && _destinationPoint != null)
                  PolylineLayer(
                    polylines: [
                      Polyline(
                        points: [_originPoint!, _destinationPoint!],
                        color: teal.withValues(alpha: .55),
                        strokeWidth: 5,
                      ),
                    ],
                  ),
                if (_originPoint != null && _destinationPoint != null)
                  MarkerLayer(
                    markers: [
                      Marker(
                        point: _originPoint!,
                        width: 38,
                        height: 46,
                        child: const Icon(
                          Icons.trip_origin,
                          color: Color(0xff087e72),
                          size: 34,
                        ),
                      ),
                      Marker(
                        point: _destinationPoint!,
                        width: 38,
                        height: 46,
                        child: const Icon(
                          Icons.place,
                          color: Color(0xffdc795c),
                          size: 38,
                        ),
                      ),
                    ],
                  ),
                if (_position case final point?)
                  MarkerLayer(
                    markers: [
                      Marker(
                        point: point,
                        width: 52,
                        height: 52,
                        child: Container(
                          decoration: BoxDecoration(
                            color: teal,
                            shape: BoxShape.circle,
                            border: Border.all(color: Colors.white, width: 4),
                            boxShadow: const [
                              BoxShadow(
                                color: Color(0x55000000),
                                blurRadius: 9,
                              ),
                            ],
                          ),
                          child: const Icon(
                            Icons.local_shipping,
                            color: Colors.white,
                            size: 25,
                          ),
                        ),
                      ),
                    ],
                  ),
                SimpleAttributionLayer.singleLink(
                  text: '© OpenStreetMap contributors',
                ),
                if (_position == null)
                  Align(
                    alignment: Alignment.center,
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Card(
                        child: Padding(
                          padding: const EdgeInsets.all(14),
                          child: Text(
                            _missionStarted
                                ? 'La carte se centrera sur le véhicule dès réception de son GPS.'
                                : 'La carte s’actualisera après le démarrage de la mission.',
                            textAlign: TextAlign.center,
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: Text(
              '© OpenStreetMap contributors · Actualisation automatique toutes les 10 secondes',
              textAlign: TextAlign.center,
              style: const TextStyle(color: muted, fontSize: 11),
            ),
          ),
        ],
      ),
    ),
  );
}
