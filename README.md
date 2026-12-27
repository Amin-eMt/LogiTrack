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

Cette structure prépare le travail partagé. Aucune fonctionnalité métier n'est encore implémentée. Les deux services .NET 10 et la passerelle disposent de routes de santé et de contrôle de l’authentification. L'architecture ci-dessous reprend les propositions de `AGENTS.md`.

## Structure proposée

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

Les dossiers sont des emplacements de départ, pas une décision définitive sur les services ou leur périmètre. Les applications seront initialisées progressivement après validation de l'équipe.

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

Les services Tracking & Delivery et Notifications ciblent .NET 10. Ils valident les jetons Keycloak sur leurs routes protégées et exposent `/health` pour la santé. Ils ne sont pas encore reliés à Supabase ou RabbitMQ.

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

## Passerelle YARP

Avec Tracking et Notifications démarrés, lancer la passerelle dans un troisième terminal.

```powershell
dotnet run --project backend/dotnet/gateway/Gateway.csproj --launch-profile http
```

Les adresses locales sont `http://localhost:5000/health`, `http://localhost:5000/health/tracking` et `http://localhost:5000/health/notifications`. Les deux dernières passent par YARP vers les services correspondants.

Les routes et destinations sont définies dans `backend/dotnet/gateway/appsettings.json`. Les adresses `localhost` conviennent au lancement local. En conteneurs, configurer les destinations avec les noms des services Docker. Les routes API configurées exigent un jeton valide.

Une fois les deux services et la passerelle démarrés, vérifier le routage et le refus des requêtes sans jeton avec :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/smoke-dotnet.ps1
```

Le script attend `200` pour les trois routes de santé et `401` pour deux routes protégées sans jeton. Une erreur de connexion signifie qu'un des processus locaux n'est pas démarré.

## Vérifications GitHub

Les pull requests vers `develop` déclenchent une compilation .NET 10 et Angular avec Node.js 22.20.0. Le workflow est dans `.github/workflows/build.yml` et ne nécessite aucun secret ni service externe.

## Keycloak

L’instance locale et sa base persistante se lancent avec Docker Compose. Voir [la configuration Keycloak](infrastructure/keycloak/README.md) pour préparer les mots de passe locaux et démarrer les services.

Les profils HTTP de développement utilisent le realm `logitrack` et l’audience `logitrack-dotnet-api`. Les routes `/auth/check`, `/auth/tracking` et `/auth/notifications` de la passerelle demandent un jeton valide. Les routes `/auth/tracking/driver` et `/auth/notifications/driver` exigent aussi le rôle `driver`. Pour un autre environnement, renseigner `Keycloak__Authority` et `Keycloak__Audience` et utiliser une autorité HTTPS.

Les applications .NET refusent de démarrer si l’audience est vide ou si l’autorité n’est pas une URL HTTP(S) valide. HTTP est accepté uniquement pour une adresse locale en mode `Development`.

Angular et Flutter Android disposent d’un écran de connexion. Voir le [guide de démarrage des applications](docs/architecture/keycloak-frontend-login.md).
