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

Le script crée des données jetables dans H2, puis vérifie : demande → offre → acceptation → réservation du chauffeur et du véhicule → lecture interne de l'affectation. Shipment obtient automatiquement un jeton `client_credentials` destiné à Fleet. Le script utilise un jeton de service Tracking pour les appels de test vers Shipment ; les rôles utilisateur des routes publiques restent à préciser avant une démonstration avec de vrais comptes client et transporteur.

Ce test vérifie le lien REST. La publication effective des événements de l'outbox attend un broker RabbitMQ et ses bindings.
