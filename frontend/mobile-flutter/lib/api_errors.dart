/// User-facing errors do not expose server responses or access tokens.
class ApiFailure implements Exception {
  const ApiFailure(this.status, {this.messageOverride});

  final int status;
  final String? messageOverride;

  String get message =>
      messageOverride ??
      switch (status) {
        400 => 'Les informations envoyées sont invalides.',
        401 => 'Le service refuse le jeton après renouvellement. Vérifiez la session et les audiences Keycloak/YARP.',
        403 => 'Vous ne disposez pas des droits pour cette opération.',
        404 => 'La ressource demandée est introuvable.',
        409 =>
          'Cette opération est incompatible avec l’état actuel de la mission.',
        503 =>
          'Un service est temporairement indisponible. Réessayez plus tard.',
        _ => 'La requête a échoué (HTTP $status).',
      };
}
