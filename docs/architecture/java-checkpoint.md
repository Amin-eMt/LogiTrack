# Sauvegarde du travail Java local

Cette sauvegarde part de `feature/java-identity-fleet` au commit `175b6b2`.
Elle contient la démo locale Keycloak/JWT/Fleet, les Dockerfile Java,
le client OAuth2 Shipment et la lecture du véritable identifiant de réservation.
Elle ajoute le refus des réservations mélangeant deux transporteurs.

Les changements récents de la PR #15 sont sur la branche séparée
`codex/shipment-fleet-service-token`. Ils ne sont pas intégrés dans cette sauvegarde.
Il faudra rapprocher les deux implémentations du client OAuth2 et conserver les
contrôles d'acteurs et la compensation déjà proposés dans #15.

## Reprendre à deux

1. Comparer cette branche avec #15 avant de réunir les correctifs Java.
2. Valider la proposition `fleet-carrier-reservation-proposal.md` avec Amine
   avant d'ajouter `carrierUserId` au contrat partagé. Le garde local vérifie
   uniquement que chauffeur et véhicule ont le même transporteur.
3. Décider ensemble de l'historique Flyway compatible avec les bases déjà migrées.
4. Relancer les tests des deux services puis la chaîne Gateway/Java/Tracking
   avec les branches et audiences retenues ensemble.

La démo locale est documentée dans `DEMO.md`. Ses ports et son audience Fleet
diffèrent de ceux des scripts de #14/#15. Ces configurations doivent être alignées
avant le test intégré. Les validations locales ne prouvent pas le parcours métier
E2E complet.

Les secrets générés restent dans `.env.demo`, ignoré par Git. Les journaux
et résultats de test restent dans `target/`. Les images locales et l'ancien
`rabbitmq/definitions.json` inutilisé ne font pas partie du commit.
