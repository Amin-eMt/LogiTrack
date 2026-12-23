# Proposition : lecture GPS par le client propriétaire

## Besoin

Le client doit pouvoir consulter la dernière position de son expédition pendant une mission active. Tracking reçoit actuellement de Shipment `shipmentId`, `driverUserId` et `status` sur `GET /internal/shipments/{shipmentId}/assignment`. Ces champs permettent de vérifier le chauffeur, mais pas le propriétaire de la demande.

## Contrat proposé pour revue avec Marouane

Ajouter `clientUserId` à cette réponse interne. La valeur vient de `Shipment.request.clientUserId`, c'est-à-dire le sujet Keycloak du client qui a créé la demande. L'endpoint reste réservé au compte de service autorisé par le rôle `tracking-service` ; aucune donnée personnelle supplémentaire n'est nécessaire.

```json
{
  "shipmentId": "00000000-0000-0000-0000-000000000001",
  "driverUserId": "sub-chauffeur",
  "clientUserId": "sub-client",
  "status": "ASSIGNED"
}
```

Tracking comparerait `clientUserId` au `sub` du jeton portant le rôle `client` avant de répondre à `GET /api/tracking/{shipmentId}/current`. Le chauffeur affecté conserve son accès actuel. Un autre client reçoit `403`. Une mission inactive donne `409`, l'absence de position donne `404`, et une affectation indisponible donne `503`. La position reste en mémoire pour cette première étape.

## Revue attendue

La partie .NET est préparée sur la branche `feature/tracking-client-gps-read`. Elle refuse l'accès client si `clientUserId` n'est pas fourni et si la session active ne correspond plus à l'affectation courante.

Marouane vérifie la source de `clientUserId`, le contrat de l'endpoint interne et le comportement si la demande ou l'expédition change de propriétaire ou d'état. Il reste à mettre à jour le DTO Java et sa spécification OpenAPI, puis à tester de bout en bout avec deux clients Keycloak différents et le chauffeur affecté.
