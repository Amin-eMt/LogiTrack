# PR #15 — décisions Flyway et réservation Fleet

Statut : proposition pour Amine et Marouane. Ne pas fusionner la PR #15 ni modifier l'historique Flyway partagé avant une décision commune.

## V1 Flyway

Les V1 présentes dans `develop` commencent par `CREATE SCHEMA IF NOT EXISTS`. La PR #15 a retiré cette commande des V1 Fleet et Shipment afin que les rôles de service utilisent des schémas provisionnés par l'infrastructure.

Sur Supabase, les V1 modifiées de la PR #15 sont déjà enregistrées avec succès : checksum Fleet `-308166241`, checksum Shipment `1696529183`. Les rôles `identity_fleet_user` et `shipment_user` ont `CREATE` dans leur propre schéma, mais pas sur la base. Une reproduction jetable avec PostgreSQL 17 a confirmé que `CREATE SCHEMA IF NOT EXISTS` échoue avec `permission denied for database` pour un tel rôle, même si le schéma existe. Aucun SQL de modification n'a été lancé sur Supabase pendant cette revue.

**Recommandation à valider :** garder les V1 actuellement appliquées sur Supabase. Pour une ancienne base locale jetable, la recréer à partir des migrations actuelles. Pour une ancienne base persistante, comparer les schémas et sauvegarder les données avant un `flyway repair` ciblé ; ne jamais le lancer automatiquement sur la base partagée. L'autre option (restaurer les V1 originales) demande un migrateur avec droit `CREATE` sur la base et une réparation contrôlée de l'historique Supabase.

Flyway valide les migrations appliquées à l'aide de leur checksum ; `repair` réaligne l'historique et doit utiliser les mêmes emplacements de migrations que `migrate`. Voir la [documentation de validation](https://documentation.red-gate.com/flyway/reference/commands/validate), la [documentation de réparation](https://documentation.red-gate.com/flyway/reference/commands/repair) et les [droits PostgreSQL pour CREATE SCHEMA](https://www.postgresql.org/docs/17/sql-createschema.html).

## Réservation Fleet après un rollback Shipment

La PR #15 réserve une ressource dans Fleet avant la fin de la transaction Shipment. Un échec tardif de Shipment peut donc laisser Fleet réservé. Le correctif proposé enregistre une action après la transaction : si le statut final est `ROLLED_BACK`, Shipment appelle l'endpoint Fleet `release(shipmentId)`. Un test injecte une erreur d'outbox après `reserve` et vérifie la libération, le retour de la demande à `OPEN`, de l'offre à `PENDING` et l'absence d'expédition persistée.

Cette compensation est **sans garantie de reprise** : si l'appel de libération échoue ou si le processus s'arrête, une réservation orpheline reste possible. Si le statut de transaction est inconnu, la PR journalise l'identifiant de l'expédition sans libérer la ressource, car la transaction pourrait avoir été confirmée. Avant une exploitation durable, convenir d'une reprise automatique (par exemple une réservation provisoire avec expiration et confirmation) ou d'une procédure de rapprochement opérateur. Cette décision affecte le contrat et les données Fleet ; elle n'est pas prise dans la PR.
