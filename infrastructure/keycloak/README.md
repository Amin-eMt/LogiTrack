# Keycloak en développement local

Docker Compose lance Keycloak 26.8.3 et une base PostgreSQL 17.12 dédiée. La base conserve ses données dans le volume `keycloak-db-data`. Keycloak utilise son mode de développement et écoute uniquement sur `127.0.0.1:8180`.

## Premier démarrage

Depuis la racine du dépôt, copier `infrastructure/keycloak/.env.example` vers `infrastructure/keycloak/.env`, puis renseigner deux mots de passe locaux forts dans ce fichier. Le fichier `.env` est ignoré par Git. Chaque développeur utilise ses propres valeurs.

```powershell
Copy-Item infrastructure/keycloak/.env.example infrastructure/keycloak/.env
```

Ne pas recopier cette commande si le fichier local existe déjà. Après avoir renseigné les mots de passe, démarrer les services.

```powershell
docker compose --env-file infrastructure/keycloak/.env up -d
docker compose --env-file infrastructure/keycloak/.env ps
```

La console d’administration est disponible sur http://localhost:8180 avec l’utilisateur `admin` et le mot de passe `KEYCLOAK_ADMIN_PASSWORD` du fichier local. Le document OIDC du realm est disponible sur http://localhost:8180/realms/logitrack/.well-known/openid-configuration.

Pour arrêter les conteneurs tout en conservant les données, utiliser la commande suivante.

```powershell
docker compose --env-file infrastructure/keycloak/.env down
```

Le realm `logitrack` est importé au premier démarrage avec les rôles `client`, `carrier`, `driver` et `admin`, le client API et les deux clients publics. Keycloak ignore l’import si le realm existe déjà. Pour une instance existante, ajouter les éléments manquants dans la console d’administration.

Voir [le guide de connexion des applications](../../docs/architecture/keycloak-frontend-login.md) pour démarrer Angular et Flutter.

## Compte de service Tracking vers Shipment

Après le démarrage de Keycloak, cette commande configure le client API `logitrack-shipment-api`, le client confidentiel `logitrack-tracking-service`, son rôle de realm `tracking-service` et l'audience Shipment. Elle fonctionne aussi si le realm existe déjà. Elle demande un jeton `client_credentials` et vérifie son audience et son rôle.

```powershell
./infrastructure/keycloak/Configure-TrackingService.ps1
```

Le secret est enregistré dans `infrastructure/keycloak/tracking-service.local.json`, ignoré par Git. Pour lancer Tracking dans le même terminal PowerShell :

```powershell
$trackingCredentials = Get-Content infrastructure/keycloak/tracking-service.local.json | ConvertFrom-Json
$env:Shipment__ClientId = $trackingCredentials.Shipment__ClientId
$env:Shipment__ClientSecret = $trackingCredentials.Shipment__ClientSecret
dotnet run --project backend/dotnet/tracking-delivery-service
```

Chaque développeur exécute la commande sur son propre Keycloak local. Ne partagez pas le fichier `tracking-service.local.json`. Le test du flux complet attend encore un Shipment Java opérationnel et un jeton de chauffeur valide.
