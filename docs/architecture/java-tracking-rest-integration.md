# Vérification de l'affectation au démarrage Tracking

Décision confirmée par Marouane avec Amine : Tracking lit l'affectation par REST
au démarrage de la mission. La fusion de la PR #10 seule ne constituait pas un
choix de contrat.

`GET /internal/shipments/{shipmentId}/assignment` renvoie uniquement
`shipmentId`, `driverUserId` et `status`. Tracking doit comparer
`driverUserId` au `sub` du jeton Keycloak du chauffeur et n'autoriser le
démarrage que si le statut est `ASSIGNED`. Fleet résout le même
`driverUserId` par `Utilisateur.keycloakSub` lors de la réservation.

Le GET exige un jeton de compte de service Keycloak avec l'audience
`logitrack-shipment-api` et le rôle de realm `tracking-service`. En mode local
sans validation JWT, `/internal/**` est interdit.

Pour activer le profil `integration` des deux services Java, fournir les
variables d'environnement `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_JWK_SET_URI` et
`KEYCLOAK_AUDIENCE`. Pour Shipment, fixer `KEYCLOAK_AUDIENCE` à
`logitrack-shipment-api` et fournir aussi `FLEET_RESERVATION_BASE_URL`.
Les fichiers `application-integration.yml` activent la validation JWT et la
réservation Fleet ; aucune valeur sensible n'est conservée dans le dépôt.

Deux points restent à intégrer avec Amine :

- Une annulation ou réaffectation doit notifier Tracking pour invalider une
  session en cours. L'événement ou l'appel exact reste à choisir ensemble.
- Le client Shipment → Fleet ne transmet pas encore de jeton de service.
  Si Fleet exige JWT, sa réservation recevra 401. Le compte de service et
  l'autorisation de cet appel doivent être convenus avant un test de bout en bout.
