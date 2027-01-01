import 'dart:convert';

/// Claims are used to tailor the UI. APIs must validate and authorize the token.
class SessionClaims {
  const SessionClaims({
    required this.subject,
    required this.isClient,
    required this.isCarrier,
  });

  final String subject;
  final bool isClient;
  final bool isCarrier;

  static SessionClaims? fromAccessToken(String token) {
    try {
      final parts = token.split('.');
      if (parts.length != 3) return null;
      final payload = jsonDecode(
        utf8.decode(base64Url.decode(base64Url.normalize(parts[1]))),
      );
      if (payload is! Map<String, dynamic> || payload['sub'] is! String) {
        return null;
      }
      final access = payload['realm_access'];
      final roles = access is Map<String, dynamic> ? access['roles'] : null;
      final normalizedRoles = roles is List
          ? roles.whereType<String>().map((role) => role.toLowerCase()).toSet()
          : <String>{};
      final carrier = normalizedRoles.intersection(const {
        'carrier',
        'transporteur',
        'driver',
        'chauffeur',
      }).isNotEmpty;
      final client = normalizedRoles.intersection(const {
        'client',
        'expediteur',
        'expéditeur',
      }).isNotEmpty;
      return SessionClaims(
        subject: payload['sub'] as String,
        isClient: client,
        isCarrier: carrier,
      );
    } on FormatException {
      return null;
    }
  }
}
