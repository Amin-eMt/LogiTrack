# Démo Java locale avec Keycloak, JWT et réservation Fleet

Depuis la racine du dépôt, sous PowerShell :

~~~powershell
& 'C:\Program Files\Git\bin\bash.exe' demo.sh
~~~

Prérequis : Docker Desktop démarré, Git Bash, curl, jq et openssl.
Le premier lancement télécharge les images et construit les deux services Java.
Le script crée les secrets de démonstration dans .env.demo, ignoré par Git.
Ne pas afficher ni committer ce fichier. Les JWT ne sont pas écrits dans le journal.

Le realm local corrigé se trouve dans keycloak/realm-export.json. Les clients sont
déclarés au niveau clients et les utilisateurs au niveau users ; les doublons,
propriétés invalides et fausses clés privées ont été supprimés. Keycloak génère
ses clés. Les secrets utilisent les variables d'environnement lors de l'import,
selon la [documentation Keycloak](https://www.keycloak.org/server/importExport).
Le realm contient un compte administrateur de démonstration. Si Keycloak a déjà
importé une ancienne version, `--import-realm` ignore le realm existant.
Importer les changements dans une instance locale dédiée avant de relancer la
démo. Sauvegarder toute configuration locale utile avant de recréer le conteneur.

Le démarrage laisse 180 secondes à Keycloak avant de compter les échecs de santé.
Les ports publiés sont limités à 127.0.0.1. Les services Java utilisent H2 en mémoire :
recréer leurs conteneurs réinitialise leurs données. Aucun accès Supabase n'est utilisé.

## Parcours vérifié par demo.sh

- Jetons utilisateurs administrateur, client, transporteur et chauffeur émis par Keycloak.
- Profils Fleet, transporteur, chauffeur et véhicule créés via les API existantes.
- driverUserId obtenu via userinfo : il correspond au sub Keycloak du chauffeur.
- Demande, offre puis acceptation ; demande et offre ACCEPTED, expédition ASSIGNED.
- L'administrateur crée les profils et le transporteur. Le transporteur gère
  ses chauffeurs et véhicules. Shipment réserve Fleet via le compte shipment-service.
- Fleet vérifie le transporteur de l'offre acceptée.
- Le client Fleet lit le champ id de l'objet réservation renvoyé par Fleet.
- Réservation ACTIVE associée aux bons chauffeur, véhicule et shipmentId.
- Lecture interne par Tracking : compte de service avec rôle tracking-service.
- HTTP 401 sans JWT ou pour une mauvaise audience ; HTTP 403 sans le rôle Tracking.
- Lecture interne d'une expédition absente : HTTP 404.

Les audiences sont logitrack-fleet-api pour Fleet et logitrack-shipment-api pour Shipment.
L'issuer publié est http://localhost:8080/realms/logitrack. Les services récupèrent
les clés publiques via le nom Docker keycloak ; ils valident l'issuer publié.

Le client Shipment acquiert un jeton par client_credentials et le conserve jusqu'à
30 secondes avant expiration. Il n'utilise pas le jeton de l'utilisateur pour appeler Fleet.
Le client demo-cli autorise le grant password pour cette automatisation locale uniquement.
Angular et Flutter doivent conserver leur flux OIDC Authorization Code avec PKCE.

Le résultat sans secrets est écrit dans target/demo-jwt-result.json.
La démo Java a réussi dans un projet Docker isolé avec de vrais JWT.
Lors de ce test, le volume RabbitMQ isolé a nécessité une correction de
propriété du fichier cookie. Vérifier les permissions du volume en cas de
message `eacces` sur `.erlang.cookie`.
Au lancement suivant, le script libère uniquement sa réservation précédente
afin de pouvoir réutiliser le chauffeur de démonstration.

## Tests et arrêt

~~~powershell
mvn -o -f backend/java/shipment-service/pom.xml verify '-Dspring.profiles.active=local' '-Dsecurity.oauth2.enabled=false'
mvn -o -f backend/java/identity-fleet-service/pom.xml verify '-Dspring.profiles.active=local' '-Dsecurity.oauth2.enabled=false'
docker compose --env-file .env.demo -f docker-compose.local.yml exec -T rabbitmq rabbitmqctl list_queues name messages
docker compose --env-file .env.demo -f docker-compose.local.yml stop
~~~

Les tests hors ligne
complètent la démo avec de vrais JWT ; ils ne remplacent pas cette vérification.

## Portée

Les services .NET, YARP, Angular et Flutter ne sont pas lancés. La publication
RabbitMQ est contrôlée séparément. Les lectures Fleet restent accessibles aux
utilisateurs authentifiés. La compensation après un rollback Shipment est
tentée, avec une limite en cas d'arrêt du processus ou d'échec réseau.
Cette démo ne valide pas le parcours complet avec Tracking et Delivery.
