# Assemblage local de la démo — branche de vérification

Cette branche `feature/demo-integration-check` rassemble localement les propositions des PR #7 (YARP), #6 (SignalR), #11 (démarrage de mission), #8 (types GPS), #9 (type QR), #14 (clients Keycloak), #15 (Shipment/Fleet), #17 (RabbitMQ), #18 (événements Tracking), #19 (ProblemDetails) et #20 (smoke YARP). Elle sert à vérifier leur compatibilité ; elle ne remplace ni la revue ni la fusion de chaque PR dans `develop`.

## Vérifications du 20 décembre 2026

- `dotnet build backend/dotnet/LogiTrack.DotNet.slnx --no-restore -m:1 -v minimal` : 0 avertissement, 0 erreur.
- `backend/java/identity-fleet-service/mvnw.cmd -o -q -f backend/java/identity-fleet-service/pom.xml verify` : 5 tests, 0 échec.
- `backend/java/shipment-service/mvnw.cmd -o -q -f backend/java/shipment-service/pom.xml verify` : 16 tests, 0 échec.
- Keycloak local, Fleet/Shipment sur H2, Tracking et YARP : `scripts/smoke-actor-assignment.ps1 -ShipmentUrl http://localhost:5000 -TrackingUrl http://localhost:5000` : six refus `403`, puis demande, offre, réservation Fleet et démarrage de mission `204` par le chauffeur affecté. Les comptes Keycloak temporaires ont été supprimés et les services arrêtés.

Ce test n'utilise pas Supabase et ne prouve ni la livraison via QR, ni le flux GPS/SignalR avec positions, ni la consommation RabbitMQ par Notification. Les types GPS et QR présents ici ne sont pas encore des endpoints complets.

## Conflits résolus localement

1. `backend/dotnet/tracking-delivery-service/Program.cs` : conserver à la fois `AddSignalR()`, le client HTTP Shipment, `InMemoryMissionStore`, `MissionStartService` et `AddProblemDetails()`.
2. `backend/java/shipment-service/.../GlobalExceptionHandler.java` : après la PR #19, `forbidden` doit retourner `ResponseEntity<ProblemDetail>`. La PR #15 utilise désormais `ResponseEntity<?>` (`0481b43`) pour rester compatible avant cette fusion.

Lors de l'intégration des PR dans `develop`, refaire les tests sur le résultat final. Ne pas fusionner cette branche de vérification à la place de la revue des PR.

## Décisions avant la fusion de la PR #15

Voir `docs/architecture/pr15-flyway-and-reservation-review.md` : choix des V1 Flyway déjà appliquées sur Supabase et stratégie de reprise si la libération Fleet après rollback échoue. Aucun `repair` Flyway ni changement de données Supabase n'a été effectué pour cet assemblage.
