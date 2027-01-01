# LogiTrack

## Formulaires d’inscription

Sur la page d’accueil Angular, choisir **Inscription expéditeur** ou
**Inscription transporteur**. Les deux formulaires créent un compte Keycloak.
Le transporteur renseigne également son immatriculation et sa capacité en kg.
Le mot de passe est transmis à Keycloak par Identity & Fleet et n’est pas stocké
dans la base Fleet. Utiliser HTTPS en dehors du développement local.

L’inscription publique est désactivée par défaut. Elle nécessite un client
confidentiel Keycloak dédié avec compte de service autorisé à créer les utilisateurs
et à attribuer les rôles `client` et `carrier` ou `transporteur`. Ne pas utiliser
un compte administrateur dans Angular. En production, limiter les droits du compte
de service, ajouter la vérification des e-mails et un contrôle de débit partagé
à la passerelle.

Pour le Keycloak de la démo locale sur le port 8080, une fois Keycloak démarré,
exécuter à la racine du dépôt

```powershell
python scripts/configure-registration-local.py --url http://localhost:8080 --apply
docker compose --env-file .env.demo --env-file .env.registration -f docker-compose.local.yml up -d --build identity-fleet-service
```

Keycloak doit déjà être démarré. Pour utiliser le proxy Java local dans Angular,
lancer depuis `frontend/web-angular` `npm start -- --configuration java-local`,
puis ouvrir http://localhost:4200 en étant déconnecté.

Le script demande les identifiants administrateur du Keycloak local et crée
un client dédié sans remplacer un client existant. Le secret généré reste dans
`.env.registration`, ignoré par Git. Pour un autre environnement, configurer
`REGISTRATION_ENABLED`, `REGISTRATION_KEYCLOAK_BASE_URL`,
`REGISTRATION_KEYCLOAK_REALM`, `REGISTRATION_CLIENT_ID`,
`REGISTRATION_CLIENT_SECRET` et `REGISTRATION_CARRIER_ROLE` côté serveur.
Le rôle transporteur doit correspondre à celui du realm.

La passerelle YARP doit router `POST /api/registrations` vers Identity & Fleet
sans exiger de jeton pour cette seule route. Le proxy Angular `java-local`
inclut déjà cette route.

## Inscription du transporteur

Le transporteur utilise le même compte Keycloak pour proposer une offre et conduire.
Après connexion avec le rôle `carrier` ou `transporteur`, ouvrir **Flotte**, saisir
son immatriculation et la capacité maximale en kilogrammes, puis enregistrer.
Identity & Fleet lie le véhicule et le profil de conduite au `sub` du jeton.
Le compte et son rôle doivent être créés dans Keycloak par le processus de gestion
des comptes de l’équipe. Le jeton doit inclure le claim `email`.

Le client choisit uniquement une offre. Shipment récupère le véhicule du
transporteur et transmet le poids de la demande à Fleet lors de la réservation.
Fleet refuse une ressource indisponible, une capacité insuffisante ou plusieurs
véhicules associés. Le `driverUserId` de l’affectation est le `sub` du transporteur,
utilisé par Tracking pour vérifier le démarrage de mission.

La migration Fleet V3 ajoute une contrainte d’unicité sur l’immatriculation.
Vérifier les doublons existants avant de l’appliquer sur une base partagée.
Pour les contrôles locaux, exécuter les tests Maven des deux services Java et
`npm run build` dans `frontend/web-angular`. La démo `demo.sh` utilise aussi
l’inscription Fleet et vérifie l’identité de l’affectation.

Projet académique PFA réalisé en binôme par Mohamed Amine et Marouane autour de la logistique routière de marchandises.

## État du dépôt

La PR #24 a été fusionnée dans `develop` au commit `4d9b666`. Le dépôt contient les services Java Identity & Fleet et Shipment, les services .NET Tracking & Delivery et Notification, la passerelle YARP, les interfaces Angular/Flutter et l'infrastructure locale de démonstration. Amine a confirmé la validation du parcours de démonstration avec les vrais services.

Les deux checks CI actuels compilent .NET et Angular. Les états Tracking/Delivery et les notifications sont encore en mémoire; ils sont perdus au redémarrage. La preuve de livraison QR ne contient pas encore de preuve distincte du destinataire. Voir [la passation à jour](docs/architecture/demo-handoff-amine-marouane.md) pour les limites et les suites.

## Structure du dépôt

```text
backend/
  java/
    identity-fleet-service/
    shipment-service/
  dotnet/
    tracking-delivery-service/
    notification-service/
    gateway/
frontend/
  web-angular/
  mobile-flutter/
infrastructure/
  docker/
  keycloak/
  database/
contracts/
  openapi/
  events/
docs/
  uml/
  architecture/
```

Cette structure est celle du dépôt d'intégration actuel. Les limites de chaque service et les contrats partagés sont documentés dans `AGENTS.md`, `contracts/` et `docs/architecture/`.

## Environnement de départ

Constats faits sur le PC d'Amine le 15 décembre 2026 :

- Git 2.56.0, .NET SDK 9.0.306 et 10.0.403, Node.js 22.20.0 et npm 10.9.3 sont disponibles.
- JDK 21 LTS (Temurin 21.0.13.1) a été choisi et vérifié. Maven n'est pas dans le `PATH`; les projets Java utiliseront le Maven Wrapper.
- Flutter 3.47.9 et Dart 3.13.7 sont disponibles. Le dernier `flutter doctor -v` communiqué ne signale aucun problème.
- Docker Desktop 29.6.1 et Docker Compose 5.2.0 sont disponibles. Le moteur Docker répond ; un projet Docker sans lien avec LogiTrack était déjà présent.
- `psql` n'est pas installé globalement ; un client portable temporaire a été préparé pour la vérification Supabase. Voir [la procédure de connexion Supabase](infrastructure/database/README.md).

Les versions exactes des frameworks et des images Docker seront fixées avant l'initialisation correspondante et comparées avec l'environnement de Marouane.

## Travailler à deux avec GitHub

Le dépôt partagé est [`Amin-eMt/LogiTrack`](https://github.com/Amin-eMt/LogiTrack). Chacun travaille sur sa propre copie locale, sur son propre PC, puis échange ses changements avec GitHub.

Flux proposé : `main` pour les versions stables, `develop` pour l'intégration et une branche courte `feature/...` ou `fix/...` par changement. Ouvrir une pull request vers `develop` et demander une revue à l'autre développeur. Ne jamais committer de secrets, fichiers `.env`, identifiants ou sorties de compilation.

Après publication du premier commit de base, Marouane pourra cloner le dépôt avec :

```powershell
git clone https://github.com/Amin-eMt/LogiTrack.git
cd LogiTrack
git switch develop
```

La base du dépôt est publiée sur GitHub ; les branches `main` et `develop` existent. Vérifier que Marouane a bien cloné `develop` sur son PC avant de commencer un travail partagé.

## Démarrage

Les services Tracking & Delivery et Notifications ciblent .NET 10. Ils valident les jetons Keycloak sur leurs routes protégées et exposent `/health` pour la santé. Notifications peut consommer `ShipmentAssigned` depuis RabbitMQ lorsque cette option est activée ; sa configuration et ses limites sont décrites dans `docs/architecture/notification-inmemory-api.md`. Aucun des deux services n'est encore relié à Supabase.

La solution `backend/dotnet/LogiTrack.DotNet.slnx` regroupe les deux services et la passerelle YARP.

Pour le démarrer depuis la racine du dépôt :

```powershell
dotnet run --project backend/dotnet/tracking-delivery-service/TrackingDeliveryService.csproj --launch-profile http
```

Dans un second terminal, vérifier `http://localhost:5095/health` avec `curl.exe` sous Windows ou `curl` sous macOS/Linux.

Le squelette Notifications se lance avec :

```powershell
dotnet run --project backend/dotnet/notification-service/NotificationService.csproj --launch-profile http
```

Son profil HTTP utilise le port `5246`. Vérifier `http://localhost:5246/health` dans un second terminal.

Pour vérifier l'authentification de Notifications avec Keycloak local, lancer Keycloak et Notifications, puis exécuter dans un autre terminal PowerShell :

```powershell
./backend/dotnet/notification-service/Test-NotificationAuth.ps1
```

Le script crée un client Keycloak temporaire avec l'audience `logitrack-dotnet-api`, vérifie `401` sans jeton, `200` avec un jeton valide et `403` sans rôle `driver`, puis supprime le client temporaire. Il lit le mot de passe admin dans `infrastructure/keycloak/.env` sans afficher de secret. `401` signifie que l'identité n'est pas acceptée ; `403` signifie que l'identité est acceptée mais ne possède pas l'autorisation demandée.

## Passerelle YARP

Avec Tracking et Notifications démarrés, lancer la passerelle dans un troisième terminal.

```powershell
dotnet run --project backend/dotnet/gateway/Gateway.csproj --launch-profile http
```

Les adresses locales sont `http://localhost:5000/health`, `http://localhost:5000/health/tracking` et `http://localhost:5000/health/notifications`. Les deux dernières passent par YARP vers les services correspondants.

Les routes et destinations sont définies dans `backend/dotnet/gateway/appsettings.json`. Shipment et Identity & Fleet utilisent les noms de services Docker dans cette configuration ; `appsettings.Development.json` les remplace par `localhost:8082` et `localhost:8081` pour le lancement local. Les routes API configurées exigent un jeton valide.

Lorsque les services Java sont démarrés sur leurs ports locaux `8081` (Identity & Fleet) et `8082` (Shipment), la passerelle expose aussi `/health/identity-fleet`, `/health/shipment`, `/api/shipments/...`, `/api/reservations/...`, `/api/utilisateurs/...`, `/api/transporteurs/...`, `/api/chauffeurs/...` et `/api/vehicules/...`. YARP valide l'audience `logitrack-shipment-api` sur les routes Shipment et `logitrack-identity-fleet-api` sur les routes Fleet ; les services Java valident aussi le jeton reçu et les droits métier. La route `/internal/shipments/...` exige en plus le rôle de realm `tracking-service`. Un jeton destiné uniquement à l'API .NET ou à l'autre service Java est refusé.

En conteneur ou hors `Development`, fournir `Keycloak__Authority` (URL HTTPS du realm) et `Keycloak__Audience` à la passerelle. `Keycloak:InternalShipmentAudience` vaut `logitrack-shipment-api` et `Keycloak:FleetAudience` vaut `logitrack-identity-fleet-api` dans la configuration commune ; les variables `Keycloak__InternalShipmentAudience` et `Keycloak__FleetAudience` permettent de les adapter au realm validé ensemble. La passerelle refuse de démarrer si une audience requise est vide.

Le transport SignalR de suivi est accessible via `/hubs/tracking` sur la passerelle. Il exige un jeton Keycloak, aussi validé par Tracking. Pour les WebSockets du navigateur, le jeton peut être fourni dans `access_token` uniquement sur cette route. Après acceptation d'une position GPS, Tracking diffuse `PositionUpdated` aux comptes Keycloak du chauffeur affecté et du client propriétaire. La dernière position et l'état de mission restent en mémoire.

Une fois les deux services et la passerelle démarrés, vérifier le routage et le refus des requêtes sans jeton avec :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke-dotnet.ps1
```

Le script attend `200` pour les trois routes de santé et `401` pour deux routes protégées sans jeton. Une erreur de connexion signifie qu'un des processus locaux n'est pas démarré.

### Test backend complet en local

Après avoir démarré Docker Desktop et le Keycloak local, et configuré les clients de démonstration comme indiqué ci-dessous, lancer depuis la racine du dépôt :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke-protected-notification.ps1 -Offline -FullGateway
```

Le script compile les deux services Java et les trois projets .NET, démarre un RabbitMQ temporaire, vérifie les routes de santé YARP et teste avec de vrais jetons le parcours demande → offre → réservation Fleet → mission → GPS → SignalR → notification. Il vérifie également plusieurs refus `401`, `403`, `400` et `409`. Les services lancés et le RabbitMQ temporaire sont arrêtés à la fin ; Keycloak reste démarré. Retirer `-Offline` si les dépendances Maven ne sont pas déjà disponibles sur ce PC. Ce test utilise les profils locaux et ne démontre pas encore la persistance de Tracking et Notification après redémarrage ni la livraison QR.

## Vérifications GitHub

Les pull requests vers `develop` déclenchent une compilation .NET 10 et Angular avec Node.js 22.20.0. Le workflow est dans `.github/workflows/build.yml` et ne nécessite aucun secret ni service externe.

## Keycloak

L’instance locale et sa base persistante se lancent avec Docker Compose. Voir [la configuration Keycloak](infrastructure/keycloak/README.md) pour préparer les mots de passe locaux et démarrer les services.

Les profils HTTP de développement utilisent le realm `logitrack` et l’audience `logitrack-dotnet-api`. Les routes `/auth/check`, `/auth/tracking` et `/auth/notifications` de la passerelle demandent un jeton valide. Les routes `/auth/tracking/driver` et `/auth/notifications/driver` exigent aussi le rôle `driver`. Pour un autre environnement, renseigner `Keycloak__Authority` et `Keycloak__Audience` et utiliser une autorité HTTPS.

Les applications .NET refusent de démarrer si l’audience est vide ou si l’autorité n’est pas une URL HTTP(S) valide. HTTP est accepté uniquement pour une adresse locale en mode `Development`.

### Démarrage d'une mission Tracking

`POST /api/tracking/{shipmentId}/start` exige un jeton Keycloak avec le rôle `driver`. Tracking obtient ensuite un jeton de compte de service et appelle `GET /internal/shipments/{shipmentId}/assignment` sur Shipment. Il n'ouvre la mission que si `driverUserId` correspond au `sub` du chauffeur et si `status` vaut `ASSIGNED`. Réponses : `204` si le démarrage est accepté ou déjà actif pour ce chauffeur, `403` si le chauffeur diffère, `404` si l'expédition est absente, `409` si l'état interdit le départ et `503` si Keycloak ou Shipment n'est pas disponible.

Pour le test local, définir `Shipment__ClientId` et `Shipment__ClientSecret` dans l'environnement du service Tracking. `Shipment__BaseUrl` vaut `http://localhost:8082` en développement. Le client Keycloak doit produire un jeton de service avec l'audience `logitrack-shipment-api` et le rôle de realm `tracking-service` convenus avec Marouane. Ne pas mettre le secret dans Git. La session active est pour l'instant conservée en mémoire : elle ne survit pas au redémarrage et doit être persistée, puis invalidée lors d'une annulation ou réaffectation, avant d'accepter des positions GPS réelles.

Le [test local Tracking → Shipment](docs/architecture/tracking-shipment-smoke.md) vérifie avec un vrai Keycloak les refus `401` et `403`, puis l'appel interne jusqu'au `404` d'une expédition absente. Il crée et supprime un chauffeur de test temporaire.

Angular et Flutter Android disposent d’un écran de connexion. Voir le [guide de démarrage des applications](docs/architecture/keycloak-frontend-login.md).
