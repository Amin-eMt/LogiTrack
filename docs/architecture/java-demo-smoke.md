# Démo locale Shipment → Fleet

Ce test utilise H2 en mémoire dans chaque service. Il ne modifie pas Supabase. Keycloak local doit être démarré et configuré avec `infrastructure/keycloak/Configure-DemoClients.ps1` (PR Keycloak). Les secrets sont lus dans les fichiers locaux ignorés par Git.

## Démarrer Fleet

Depuis `backend/java/identity-fleet-service` dans un premier terminal PowerShell :

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local,integration'
$env:KEYCLOAK_ISSUER_URI = 'http://localhost:8180/realms/logitrack'
$env:KEYCLOAK_JWK_SET_URI = 'http://localhost:8180/realms/logitrack/protocol/openid-connect/certs'
$env:KEYCLOAK_AUDIENCE = 'logitrack-identity-fleet-api'
./mvnw.cmd spring-boot:run
```

## Démarrer Shipment

Depuis `backend/java/shipment-service` dans un deuxième terminal PowerShell :

```powershell
$clients = Get-Content ../../../infrastructure/keycloak/java-services.local.json | ConvertFrom-Json
$env:SPRING_PROFILES_ACTIVE = 'local,integration'
$env:KEYCLOAK_ISSUER_URI = 'http://localhost:8180/realms/logitrack'
$env:KEYCLOAK_JWK_SET_URI = 'http://localhost:8180/realms/logitrack/protocol/openid-connect/certs'
$env:KEYCLOAK_AUDIENCE = 'logitrack-shipment-api'
$env:FLEET_RESERVATION_BASE_URL = 'http://localhost:8081'
$env:FLEET_SERVICE_CLIENT_ID = $clients.ShipmentServiceClientId
$env:FLEET_SERVICE_CLIENT_SECRET = $clients.ShipmentServiceClientSecret
./mvnw.cmd spring-boot:run
```

## Vérifier le flux

Depuis la racine du dépôt dans un troisième terminal :

```powershell
./scripts/smoke-java-assignment.ps1
```

Le script crée des comptes client, transporteur et chauffeur temporaires dans Keycloak et des données jetables dans H2. Il vérifie six refus d'accès (mauvais rôle ou mauvais `sub`), puis demande → offre → acceptation → réservation du chauffeur et du véhicule. Shipment obtient automatiquement un jeton `client_credentials` destiné à Fleet. Les comptes temporaires sont supprimés à la fin, même en cas d'échec du scénario.

Pour inclure le démarrage de mission, lancer aussi Tracking .NET depuis la branche de la PR #11, puis exécuter `./scripts/smoke-actor-assignment.ps1` sans `-SkipTracking`. Le chauffeur affecté doit recevoir `204` sur `/api/tracking/{shipmentId}/start`.

## Vérification via YARP

Avec la gateway de la PR #7 sur `http://localhost:5000`, Tracking de la PR #11 sur `http://localhost:5095` et les deux services Java de la PR #15, lancer depuis la branche Java. Les créations de profils Fleet pour le test utilisent son port direct `8081` ; les appels métier Shipment et Tracking passent par YARP :

```powershell
./scripts/smoke-actor-assignment.ps1 -ShipmentUrl 'http://localhost:5000' -TrackingUrl 'http://localhost:5000'
```

Vérifié le 20 décembre 2026 avec les têtes #7 `7978a7a`, #11 `0ba42d3` et #15 `6e38ab2` : six refus `403`, puis demande, offre, réservation Fleet et démarrage de mission `204` via YARP. Ces branches sont encore séparées ; le test assemble leurs binaires localement et n'établit pas leur fusion dans `develop`.

Ce test vérifie le lien REST. Pour vérifier aussi l'événement `ShipmentAssigned` jusqu'à Notifications .NET avec les jetons Keycloak et la réservation Fleet, lancer `./scripts/smoke-protected-notification.ps1` après avoir démarré Keycloak local. Ce second script démarre un RabbitMQ temporaire avec les bindings attendus, puis arrête les services et le broker de test à la fin.
