# GPS : revérification de l'affectation

`POST /api/tracking/{shipmentId}/positions` vérifie maintenant l'affectation courante auprès de Shipment avant d'enregistrer chaque position. La session active en mémoire ne suffit pas : une affectation peut changer après le démarrage de la mission.

## Résultats

- `204` : chauffeur de la session active, toujours affecté dans Shipment, mesure plus récente.
- `403` : chauffeur différent de la session ou de l'affectation courante.
- `409` : session inactive, expédition absente ou plus à l'état `ASSIGNED`, mesure non plus récente.
- `503` : Keycloak ou Shipment indisponible pour vérifier l'affectation ; aucune position n'est enregistrée.

Le contrat REST est dans `contracts/openapi/tracking-gps.openapi.yaml`. Les coordonnées et la date sont validées avant l'appel interne. La dernière position reste en mémoire. La branche `feature/tracking-signalr-position` prépare sa diffusion SignalR après acceptation ; le contrat de l'événement est dans `contracts/signalr/tracking.md`.

## Vérifications locales

- `dotnet build backend/dotnet/tracking-delivery-service/TrackingDeliveryService.csproj --no-restore -v minimal` : 0 avertissement, 0 erreur.
- `dotnet run --no-build --no-restore --project backend/dotnet/tracking-gps-authorization-smoke/TrackingGpsAuthorizationSmoke.csproj` : réaffectation, sortie de l'état `ASSIGNED`, panne de Shipment et absence d'enregistrement lors des refus, tous réussis.
- Parcours local avec Keycloak, Identity & Fleet et Shipment sur H2 : six refus d'accès Shipment `403`, GPS avant mission `409`, démarrage `204`, autre chauffeur `403`, latitude invalide `400`, position valide `204`, mesure ancienne `409`. Comptes Keycloak temporaires supprimés par le script.

Une vérification HTTP suivie de l'écriture en mémoire ne constitue pas une transaction distribuée avec Shipment. Une réaffectation simultanée reste possible entre ces deux opérations. La consultation de l'affectation et l'obtention d'un jeton de service à chaque position ajoutent aussi de la latence ; la stratégie de synchronisation, d'invalidation et de persistance devra être arrêtée avant un usage continu.
