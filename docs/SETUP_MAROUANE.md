# Démarrage de LogiTrack — Marouane

Ce guide prépare ta copie locale sur ton propre PC. Il ne crée aucun service ni aucune fonctionnalité métier. Les choix d'architecture et les versions non confirmées par les deux développeurs restent des propositions.

## 1. Accès au dépôt

Vérifie d'abord que tu as accepté l'invitation GitHub au dépôt privé `Amin-eMt/LogiTrack`. Puis clone le dépôt et passe sur `develop` :

```sh
git clone https://github.com/Amin-eMt/LogiTrack.git
cd LogiTrack
git switch develop
git status --short --branch
```

Le résultat attendu est une copie propre sur `develop`, synchronisée avec `origin/develop`. Si tu as déjà une copie locale, ne la remplace pas : vérifie son état avec `git status` et signale tout changement local avant de tirer les nouvelles modifications.

## 2. Vérifier les outils installés

Avant d'installer quoi que ce soit, indique à Amine ton système d'exploitation, la version de ton terminal et les versions déjà présentes. Ces commandes de vérification fonctionnent dans les terminaux courants :

```sh
git --version
java -version
dotnet --list-sdks
node --version
npm --version
flutter doctor -v
docker compose version
mvn --version
```

Maven global est facultatif : les projets Java doivent utiliser Maven Wrapper. Compare les résultats avec Amine avant d'ajouter ou de modifier des versions. Références vérifiées sur son PC le 15 décembre 2026 : Git 2.56.0, JDK Temurin 21.0.13.1, .NET SDK 10.0.403, Node.js 22.20.0 / npm 10.9.3, Flutter 3.47.9 / Dart 3.13.7 et Docker Compose 5.2.0. Ces références ne verrouillent pas encore les versions de tous les frameworks.

## 3. État de Supabase

Le projet partagé est `LogiTrack` (`qhmatxjcgnnprblkdlfb`), en région `eu-central-1`, avec PostgreSQL 17.12. La structure préparée contient les schémas `identity_fleet`, `shipment`, `tracking` et `notification`, ainsi que PostGIS dans `extensions`. Il n'y a encore aucune table métier.

Le réglage Supabase **Enforce SSL on incoming connections** est activé. Pour les réseaux IPv4, le pooler de session affiché dans le panneau **Connect** est :

- Hôte : `aws-1-eu-central-1.pooler.supabase.com`
- Port : `5432`
- Base : `postgres`
- Utilisateur du compte admin dans le format pooler : `postgres.qhmatxjcgnnprblkdlfb`

Utilise TLS avec validation du certificat (`sslmode=verify-full`) et le certificat CA téléchargé depuis **Database → Settings → SSL configuration**. Garde le certificat hors du dépôt. La [documentation Supabase](../infrastructure/database/README.md) contient les détails et le résultat de la vérification faite sur le PC d'Amine (`ssl = t`, TLS 1.3).

Les rôles `logitrack_identity_fleet_runtime`, `logitrack_shipment_runtime`, `logitrack_tracking_runtime` et `logitrack_notification_runtime` sont des rôles de permissions `NOLOGIN` : ils ne peuvent pas servir à ouvrir une connexion. Aucun compte de connexion applicatif n'est encore créé. Avant ton test `psql`, coordonne avec Amine un compte de test autorisé et sa transmission sécurisée. N'utilise jamais le compte admin dans une application et ne mets aucun mot de passe, jeton ou clé dans Git, un fichier Markdown ou le chat.

Ne crée pas de table, rôle, migration ou donnée de test sur la base partagée pendant cette étape.

## 4. Travailler en binôme

Après le contrôle initial, utilise une branche courte pour chaque tâche et une pull request vers `develop` :

```sh
git switch develop
git pull --ff-only
git switch -c feature/nom-court
```

Demande une revue à l'autre développeur avant l'intégration. Ne pousse pas directement sur `main`. Les périmètres de services, contrats, schémas et responsabilités sont encore à valider ensemble ; n'implémente pas de fonctionnalité métier avant cet accord.

## 5. Résultats à communiquer à Amine

Envoie uniquement les informations non sensibles :

- ton système d'exploitation et terminal ;
- les versions des outils et le résultat de `flutter doctor -v` ;
- le statut Git (`develop` propre ou changements locaux à préserver) ;
- si l'accès au projet Supabase fonctionne et, après avoir reçu un compte de test autorisé, si le test renvoie `ssl = t` et TLS 1.3.

Ne transmets aucun mot de passe, certificat privé, clé API ou jeton.
