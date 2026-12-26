# État local du backend Java

La branche rassemble les correctifs Java de la PR #15 et le client OAuth2
local. Le contrat de réservation ajoute `carrierUserId`, validé avec Amine.
Shipment le lit dans l'offre persistée. Fleet vérifie que le chauffeur et le
véhicule appartiennent à ce transporteur, y compris pour la réservation par UUID.

## Sécurité Fleet

- Les mutations des profils utilisateurs et des transporteurs exigent un rôle
  administrateur.
- Un transporteur peut créer, modifier la disponibilité ou supprimer les
  chauffeurs et véhicules de son propre transporteur. Un administrateur peut
  gérer tous les transporteurs.
- Le contrôle compare le `sub` du JWT au profil et au transporteur persistés.
  Les modifications et suppressions utilisent le propriétaire enregistré.
- Les réservations exigent le rôle `tracking-service` et le client autorisé
  `shipment-service` dans `azp`. Le nom du rôle est conservé pour la
  compatibilité avec le realm actuel.
- Ces contrôles sont actifs avec `security.oauth2.enabled=true`. Le mode
  local explicitement sans OAuth reste permissif pour les tests hors ligne.

Les lectures Fleet restent accessibles aux utilisateurs authentifiés. Leur
filtrage par participant et la politique de confidentialité restent à définir.
Ne pas exposer le mode sans OAuth sur un réseau public.

## Vérifications

Depuis la racine

```powershell
mvn -o -f backend/java/identity-fleet-service/pom.xml verify '-Dspring.profiles.active=local' '-Dsecurity.oauth2.enabled=false'
mvn -o -f backend/java/shipment-service/pom.xml verify '-Dspring.profiles.active=local' '-Dsecurity.oauth2.enabled=false'
```

Les tests MVC de sécurité activent OAuth et utilisent des JWT simulés.

Pour vérifier Flyway et le parcours Shipment → Fleet sur un PostgreSQL neuf,
construire les deux JAR avec Maven, puis exécuter depuis la racine
`python scripts/java-postgres-check.py`. Le script nécessite Docker et Python 3.
Il crée un conteneur temporaire sur un port local et ne réutilise pas de base
partagée. Les journaux restent dans `target/`.

Les références UUID de Fleet sont converties en UUID JDBC tout en conservant
les chaînes dans l'API. Avec JWT activé, Shipment refuse de démarrer si la
réservation Fleet est désactivée. Le client sans réservation est disponible
lorsque OAuth est désactivé. Garder ce mode pour les tests locaux.

La compensation Fleet après rollback Shipment est tentée après la transaction.
Un arrêt du processus ou un échec de compensation nécessite encore une
réconciliation durable. L'historique Flyway et les audiences doivent être
alignés avec Amine avant utilisation sur une base partagée.

La démo locale est décrite dans [DEMO.md](../../DEMO.md). Le parcours complet
avec Tracking, YARP et les applications reste à vérifier ensemble.
