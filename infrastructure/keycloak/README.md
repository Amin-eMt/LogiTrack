# Keycloak en développement local

Docker Compose lance Keycloak 26.8.3 et une base PostgreSQL 17.12 dédiée. La base conserve ses données dans le volume `keycloak-db-data`. Keycloak utilise son mode de développement et écoute uniquement sur `127.0.0.1:8180`.

## Premier démarrage

Depuis la racine du dépôt, copier `infrastructure/keycloak/.env.example` vers `infrastructure/keycloak/.env`, puis renseigner deux mots de passe locaux forts dans ce fichier. Le fichier `.env` est ignoré par Git. Chaque développeur utilise ses propres valeurs.

```powershell
Copy-Item infrastructure/keycloak/.env.example infrastructure/keycloak/.env
```

Ne pas recopier cette commande si le fichier local existe déjà. Pour utiliser
Keycloak avec Fleet et Shipment dans Docker, lancer le script de démarrage
depuis la racine du dépôt. Il crée le réseau partagé, configure les clients
Keycloak et transmet à Shipment son secret local ignoré par Git.

```powershell
./scripts/Start-LocalDockerJava.ps1
```

Pour lancer aussi Gateway, Tracking et Notification .NET sur le PC, compiler
d'abord la solution puis utiliser le mode Docker Java du lanceur. Il relie
Notification au même RabbitMQ que Shipment via le port local `5673`.

```powershell
dotnet build backend/dotnet/LogiTrack.DotNet.slnx
./scripts/Start-LocalApp.ps1 -DockerJava
```

`./scripts/Start-LocalApp.ps1 -Stop` arrête les API .NET lancées par ce
script ; les conteneurs Docker restent actifs. Les données métier Java sont
en H2 local et disparaissent si les conteneurs Fleet ou Shipment sont recréés.

Pour démarrer Keycloak seul, créer d'abord le réseau partagé et utiliser la
commande Compose suivante.

```powershell
docker network create logitrack_logitrack-network
docker compose --env-file infrastructure/keycloak/.env up -d
docker compose --env-file infrastructure/keycloak/.env ps
```

Si le réseau existe déjà, `docker network create` affiche une erreur sans
modifier les conteneurs ; passer directement à `docker compose`.

La console d’administration est disponible sur http://localhost:8180 avec l’utilisateur `admin` et le mot de passe `KEYCLOAK_ADMIN_PASSWORD` du fichier local. Le document OIDC du realm est disponible sur http://localhost:8180/realms/logitrack/.well-known/openid-configuration.

Pour arrêter les conteneurs tout en conservant les données, utiliser la commande suivante.

```powershell
docker compose --env-file infrastructure/keycloak/.env down
```

Le realm `logitrack` est importé au premier démarrage. Il contient les rôles `client`, `carrier`, `driver`, `admin`, `transporteur`, `chauffeur` et `tracking-service`. `transporteur` inclut le rôle technique `carrier` ; `chauffeur` inclut `driver`, attendu par les routes .NET. Il contient aussi les clients publics web/mobile, les audiences API .NET/Shipment/Fleet et les clients de service Tracking/Shipment/Fleet. Keycloak ignore l’import si le realm existe déjà.

Le thème de connexion LogiTrack se trouve dans `themes/logitrack/login`. Il hérite du thème Keycloak `keycloak.v2` et surcharge uniquement les styles : marque, couleurs, carte de formulaire, champs et boutons. Le realm utilise le français par défaut, avec l’anglais disponible. Le dossier est monté dans le conteneur Keycloak par `docker-compose.yml`.

Après le premier démarrage **et après chaque ajout à un realm existant**, appliquer la configuration de démonstration :

```powershell
./infrastructure/keycloak/Configure-DemoClients.ps1
```

Cette commande est rejouable. Elle crée les rôles, clients et audiences manquants, attribue `tracking-service` aux comptes de service Tracking et Shipment, puis demande de vrais jetons `client_credentials` pour contrôler leurs audiences et rôles. Elle écrit les secrets dans `tracking-service.local.json` et `java-services.local.json` dans ce dossier ; ces fichiers sont ignorés par Git et ne doivent pas être envoyés à Marouane. Chaque développeur exécute la commande sur son Keycloak local avec ses propres secrets.

Le client Tracking demande un jeton destiné à `logitrack-shipment-api`. Le client Shipment demande un jeton destiné à `logitrack-identity-fleet-api`. Les clients web et mobile reçoivent les audiences des trois API lorsqu'un utilisateur se connecte. Les API doivent aussi vérifier le jeton et les autorisations de la requête ; une audience seule n'accorde pas un droit métier.

**État du lien Shipment → Fleet :** le client Java ajoute le jeton de service Shipment à `POST /api/reservations/by-resource`. Le parcours protégé de démonstration a vérifié la réservation Fleet et la notification du chauffeur avec `scripts/smoke-protected-notification.ps1`. Ce test utilise H2 local et un RabbitMQ temporaire ; il ne valide pas Supabase.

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
