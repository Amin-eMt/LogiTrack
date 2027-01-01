import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import 'mobile_ui.dart';

class PickedPlace {
  const PickedPlace(this.label, this.point);
  final String label;
  final LatLng point;
}

Future<PickedPlace?> showLocationPicker(
  BuildContext context, {
  required String title,
  String? initialLabel,
  LatLng? initialPoint,
}) => showModalBottomSheet<PickedPlace>(
  context: context,
  isScrollControlled: true,
  builder: (context) => _LocationPicker(
    title: title,
    initialLabel: initialLabel,
    initialPoint: initialPoint,
  ),
);

class _LocationPicker extends StatefulWidget {
  const _LocationPicker({
    required this.title,
    this.initialLabel,
    this.initialPoint,
  });
  final String title;
  final String? initialLabel;
  final LatLng? initialPoint;

  @override
  State<_LocationPicker> createState() => _LocationPickerState();
}

class _LocationPickerState extends State<_LocationPicker> {
  static const _morocco = LatLng(31.7917, -7.0926);
  final _map = MapController();
  late final _label = TextEditingController(text: widget.initialLabel ?? '');
  LatLng? _point;

  @override
  void initState() {
    super.initState();
    _point = widget.initialPoint;
  }

  @override
  void dispose() {
    _label.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => SafeArea(
    child: Padding(
      padding: EdgeInsets.fromLTRB(
        16,
        18,
        16,
        MediaQuery.viewInsetsOf(context).bottom + 16,
      ),
      child: SizedBox(
        height: MediaQuery.sizeOf(context).height * .78,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(widget.title, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            const Text(
              'Touchez la carte pour placer le repère, puis indiquez le quartier ou l’adresse.',
            ),
            const SizedBox(height: 12),
            Expanded(
              child: ClipRRect(
                borderRadius: BorderRadius.circular(16),
                child: FlutterMap(
                  mapController: _map,
                  options: MapOptions(
                    initialCenter: widget.initialPoint ?? _morocco,
                    initialZoom: widget.initialPoint == null ? 5.5 : 13,
                    onTap: (_, point) => setState(() => _point = point),
                  ),
                  children: [
                    TileLayer(
                      urlTemplate:
                          'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                      userAgentPackageName: 'com.logitrack.mobile',
                    ),
                    if (_point case final point?)
                      MarkerLayer(
                        markers: [
                          Marker(
                            point: point,
                            width: 44,
                            height: 44,
                            child: const Icon(
                              Icons.location_pin,
                              size: 42,
                              color: teal,
                            ),
                          ),
                        ],
                      ),
                    SimpleAttributionLayer.singleLink(
                      text: '© OpenStreetMap contributors',
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _label,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Ville, quartier ou adresse',
              ),
            ),
            const SizedBox(height: 8),
            FilledButton(
              onPressed: _point == null || _label.text.trim().isEmpty
                  ? null
                  : () => Navigator.pop(
                      context,
                      PickedPlace(_label.text.trim(), _point!),
                    ),
              child: const Text('Confirmer cet emplacement'),
            ),
          ],
        ),
      ),
    ),
  );
}
