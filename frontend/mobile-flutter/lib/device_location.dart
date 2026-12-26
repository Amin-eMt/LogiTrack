import 'package:flutter/services.dart';

class DevicePosition {
  const DevicePosition(this.latitude, this.longitude, this.measuredAt);

  final double latitude;
  final double longitude;
  final DateTime measuredAt;

  factory DevicePosition.fromMap(Map<Object?, Object?> data) {
    final latitude = data['latitude'];
    final longitude = data['longitude'];
    final measuredAt = data['measuredAtMillis'];
    if (latitude is! num ||
        longitude is! num ||
        measuredAt is! int ||
        !latitude.isFinite ||
        !longitude.isFinite ||
        latitude.abs() > 90 ||
        longitude.abs() > 180 ||
        measuredAt <= 0) {
      throw const FormatException('Position invalide');
    }
    return DevicePosition(
      latitude.toDouble(),
      longitude.toDouble(),
      DateTime.fromMillisecondsSinceEpoch(measuredAt, isUtc: true),
    );
  }

  Map<String, dynamic> toTrackingPayload() => {
    'latitude': latitude,
    'longitude': longitude,
    'measuredAtUtc': measuredAt.toIso8601String(),
  };
}

class DeviceLocation {
  static const _channel = MethodChannel('com.logitrack.mobile/location');

  Future<DevicePosition> currentPosition() async {
    final result = await _channel.invokeMapMethod<Object?, Object?>(
      'currentPosition',
    );
    if (result == null) throw const FormatException('Position absente');
    return DevicePosition.fromMap(result);
  }
}
