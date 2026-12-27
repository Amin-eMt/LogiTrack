import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/device_location.dart';
import 'package:mobile/session_claims.dart';

String token(Map<String, dynamic> claims) =>
    'header.${base64Url.encode(utf8.encode(jsonEncode(claims))).replaceAll('=', '')}.signature';

void main() {
  test('carrier role is recognized for the mobile interface', () {
    final claims = SessionClaims.fromAccessToken(
      token({
        'sub': 'carrier-sub',
        'realm_access': {
          'roles': ['carrier'],
        },
      }),
    );
    expect(claims?.subject, 'carrier-sub');
    expect(claims?.isCarrier, isTrue);
  });

  test('driver and chauffeur role aliases open the mission interface', () {
    for (final role in ['driver', 'chauffeur']) {
      final claims = SessionClaims.fromAccessToken(
        token({
          'sub': '$role-sub',
          'realm_access': {
            'roles': [role],
          },
        }),
      );
      expect(claims?.isCarrier, isTrue, reason: role);
    }
  });

  test('client and malformed tokens do not enable missions', () {
    expect(
      SessionClaims.fromAccessToken(
        token({
          'sub': 'client-sub',
          'realm_access': {
            'roles': ['client'],
          },
        }),
      )?.isCarrier,
      isFalse,
    );
    expect(SessionClaims.fromAccessToken('invalid'), isNull);
    expect(SessionClaims.fromAccessToken('x.!.x'), isNull);
  });

  test('device position is converted to a UTC tracking payload', () {
    final position = DevicePosition.fromMap({
      'latitude': 33.57,
      'longitude': -7.59,
      'measuredAtMillis': 1700000000000,
    });
    expect(position.toTrackingPayload(), {
      'latitude': 33.57,
      'longitude': -7.59,
      'measuredAtUtc': '2023-11-14T22:13:20.000Z',
    });
  });

  test('rejects invalid device coordinates', () {
    expect(
      () => DevicePosition.fromMap({
        'latitude': 91,
        'longitude': 0,
        'measuredAtMillis': 1,
      }),
      throwsFormatException,
    );
  });
}
