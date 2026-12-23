# Assemblage local de la démo — branche de vérification

Cette branche `feature/demo-integration-check` rassemble localement les propositions des PR #7 (YARP), #6 (SignalR), #11 (démarrage de mission), #8 (types GPS), #9 (type QR), #14 (clients Keycloak), #15 (Shipment/Fleet), #17 (RabbitMQ), #18 (événements Tracking), #19 (ProblemDetails) et #20 (smoke YARP), ainsi que le premier POST GPS de `feature/tracking-gps-ingest`. Elle sert à vérifier leur compatibilité ; elle ne remplace ni la revue ni la fusion de chaque PR dans `develop`.

## Vérifications du 20 décembre 2026

- `dotnet build backend/dotnet/LogiTrack.DotNet.slnx --no-restore -m:1 -v minimal` : 0 avertissement, 0 erreur.
- `backend/java/identity-fleet-service/mvnw.cmd -o -q -f backend/java/identity-fleet-service/pom.xml verify` : 5 tests, 0 échec.
- `backend/java/shipment-service/mvnw.cmd -o -q -f backend/java/shipment-service/pom.xml verify` : 16 tests, 0 échec.
- Keycloak local, Fleet/Shipment sur H2, Tracking et YARP : `scripts/smoke-actor-assignment.ps1 -ShipmentUrl http://localhost:5000 -TrackingUrl http://localhost:5000` : six refus `403`, puis demande, offre, réservation Fleet et démarrage de mission `204` par le chauffeur affecté. Les comptes Keycloak temporaires ont été supprimés et les services arrêtés.

Le 22 décembre 2026, après assemblage du POST GPS, le même parcours avec `-TestGps` est passé via YARP : six refus Shipment `403`, GPS avant mission `409`, démarrage par le chauffeur affecté `204`, autre chauffeur `403`, latitude invalide `400`, position valide `204`, mesure plus ancienne `409`. La solution .NET compile avec 0 avertissement et 0 erreur. Les comptes Keycloak du parcours sont temporaires.

Le 23 décembre 2026, `feature/tracking-gps-assignment-recheck` a été ajouté à cette branche. Tracking consulte désormais Shipment à chaque POST GPS avant l'écriture en mémoire ; une panne de cette vérification donne `503`. Le smoke ciblé couvre une réaffectation, une sortie de l'état `ASSIGNED` et une panne de Shipment. Le parcours HTTP local Keycloak + services Java H2 + Tracking est également repassé avec les mêmes réponses attendues. Voir `docs/architecture/tracking-gps-assignment-recheck.md` pour la limite de concurrence restante.

La lecture `GET /api/tracking/{shipmentId}/current` de `feature/tracking-gps-current` est assemblée et testée via YARP avec Keycloak et les services Java locaux : `409` avant mission, `404` avant la première position, `403` pour un autre chauffeur et `200` avec la position après le POST du chauffeur affecté. Le smoke ciblé couvre aussi le refus après réaffectation et lorsque Shipment est indisponible. La lecture reste en mémoire et réservée au chauffeur dans ce premier contrat.

Le transport `PositionUpdated` de `feature/tracking-signalr-position` a été assemblé et vérifié via YARP, Keycloak local et WebSocket avec `scripts/smoke-actor-assignment.ps1 -ShipmentUrl http://localhost:5000 -TrackingUrl http://localhost:5000 -TestGps -TestSignalR` : le chauffeur affecté a reçu le message après son POST GPS, l'autre chauffeur n'a reçu aucun événement GPS, et le parcours s'est terminé avec le code 0. La réception par le client attend encore `clientUserId` dans la réponse interne du service Shipment Java ; elle n'est pas prouvée par ce test.

La première API Notifications de `feature/notification-inmemory-api` est assemblée sans conflit fonctionnel avec les autres composants .NET. La solution compile avec 0 avertissement et 0 erreur ; le smoke du magasin vérifie la séparation des comptes, la pagination et la lecture idempotente. Le service répond `401` sans jeton sur les deux nouvelles routes.

Le 23 décembre 2026, le consommateur de `feature/notification-event-dedup` a été assemblé. Le smoke RabbitMQ a vérifié qu'une redélivrance du même `eventId` crée une seule notification. Ensuite `scripts/smoke-java-notification.ps1` a réussi le parcours réel Shipment Java (H2) → outbox/poller → RabbitMQ → consommateur .NET : la création de demande, d'offre et l'acceptation ont produit `ShipmentAssigned` et une notification pour le chauffeur. Le broker et le service Java étaient temporaires et ont été arrêtés après le test. Keycloak et Fleet étaient désactivés pour ce contrôle ciblé.

Le même jour, `scripts/smoke-protected-notification.ps1 -Offline` a aussi réussi le parcours protégé Keycloak → Fleet/Shipment Java → RabbitMQ → Notifications .NET. Six appels Java non autorisés ont répondu `403`, la lecture Notifications sans jeton a répondu `401`, le chauffeur affecté a reçu `ShipmentAssigned`, un autre compte a vu une liste vide et n'a pas pu marquer cette notification comme lue (`404`). Le chauffeur l'a marquée comme lue (`204`). Le script utilise un broker temporaire ; les files RabbitMQ locales habituelles sont restées vides après le test.

Ces tests n'utilisent pas Supabase et ne prouvent ni la livraison via QR ni la persistance des notifications. Le POST GPS ne garde que la dernière position en mémoire ; aucun historique persistant n'est encore disponible. Le type QR n'est pas encore un endpoint complet. La diffusion SignalR au chauffeur a été vérifiée séparément plus haut.

## Conflits résolus localement

1. `backend/dotnet/tracking-delivery-service/Program.cs` : conserver à la fois `AddSignalR()`, le client HTTP Shipment, `InMemoryMissionStore`, `MissionStartService` et `AddProblemDetails()`.
2. `backend/java/shipment-service/.../GlobalExceptionHandler.java` : après la PR #19, `forbidden` doit retourner `ResponseEntity<ProblemDetail>`. La PR #15 utilise désormais `ResponseEntity<?>` (`0481b43`) pour rester compatible avant cette fusion.

Lors de l'intégration des PR dans `develop`, refaire les tests sur le résultat final. Ne pas fusionner cette branche de vérification à la place de la revue des PR.

## Décisions avant la fusion de la PR #15

Voir `docs/architecture/pr15-flyway-and-reservation-review.md` : choix des V1 Flyway déjà appliquées sur Supabase et stratégie de reprise si la libération Fleet après rollback échoue. Aucun `repair` Flyway ni changement de données Supabase n'a été effectué pour cet assemblage.
