# Connexion à Supabase

## Projet partagé

- Projet : `LogiTrack`
- Référence publique : `qhmatxjcgnnprblkdlfb`
- Région : `eu-central-1`
- PostgreSQL : 17.12
- Base : `postgres`
- Hôte direct : `db.qhmatxjcgnnprblkdlfb.supabase.co`
- Port direct : `5432`
- Pooler de session (IPv4) : `aws-1-eu-central-1.pooler.supabase.com:5432`
- Nom d'utilisateur du compte d'administration via le pooler : `postgres.qhmatxjcgnnprblkdlfb`

Ces paramètres ne sont pas des secrets. Le mot de passe PostgreSQL, les clés Supabase et les certificats privés ne doivent pas être ajoutés au dépôt ni envoyés dans le chat.

## Fichier local

Copier `.env.example` en `.env` à la racine pour préparer la configuration locale. `.env` est ignoré par Git. Laisser le mot de passe vide jusqu'à la création de vrais comptes de connexion pour les services : les rôles `logitrack_*_runtime` actuels sont des rôles de permissions `NOLOGIN` et ne peuvent pas servir d'identifiants de connexion.

Ne pas utiliser le compte administrateur `postgres` dans une application. Il ne peut servir qu'à une vérification manuelle, temporaire et en lecture seule si nécessaire. Les comptes de service et leurs secrets seront configurés quand les services et leurs migrations seront prêts.

## Choix de connexion

- La connexion directe (`5432`) convient aux migrations et aux applications serveur persistantes. Elle peut nécessiter IPv6 selon l'offre et le réseau.
- Si un PC n'a pas de connectivité IPv6, choisir **Session pooler** dans le bouton **Connect** du tableau de bord Supabase. Supavisor est accessible en IPv4. Copier son hôte, son port et son format de nom d'utilisateur depuis ce panneau ; ne pas les deviner.
- Le pooler en mode transaction est prévu pour des connexions temporaires. Ne pas le choisir pour une application persistante avant de vérifier la compatibilité des pilotes et des migrations.
- Toujours utiliser TLS avec `verify-full` et le certificat CA téléchargé dans **Database Settings → SSL Configuration**. Garder ce certificat hors de Git, dans un emplacement local protégé, puis renseigner son chemin dans `.env`.

## Vérification manuelle sur chaque PC Windows

1. Amine dispose d'un `psql` portable temporaire dans `%TEMP%\LogiTrack-postgresql-client-17.12\client\bin\psql.exe`. Aucun serveur local n'est installé. La procédure pour le PC de Marouane sera documentée séparément après la vérification sur le PC d'Amine.
2. Dans le tableau de bord Supabase, ouvrir **Connect** et choisir **Direct connection** ou **Session pooler** selon la disponibilité d'IPv6. Télécharger le certificat CA depuis **Database Settings → SSL Configuration**.
3. Dans PowerShell, utiliser les valeurs de connexion du panneau et le chemin local du certificat. `-W` demande le mot de passe sans l'inscrire dans la commande ni dans l'historique :

   ```powershell
   psql "host=aws-1-eu-central-1.pooler.supabase.com port=5432 dbname=postgres user=postgres.qhmatxjcgnnprblkdlfb sslmode=verify-full sslrootcert=C:/chemin/local/prod-ca-2021.crt" -W -c "select ssl, version, cipher from pg_stat_ssl where pid=pg_backend_pid();"
   ```

   Si `psql` n'est pas dans le `PATH`, remplacer `psql` par son chemin complet. Pour une connexion directe, remplacer `host` et `user` par les valeurs du panneau **Connect**. Ne jamais placer le mot de passe dans la ligne de commande.
4. Dans `psql`, vérifier la session TLS avec :

   ```sql
   \conninfo
   SELECT ssl, version, cipher
   FROM pg_stat_ssl
   WHERE pid = pg_backend_pid();
   ```

   La connexion doit indiquer SSL actif et `verify-full` doit réussir la validation du certificat et du nom d'hôte. Quitter avec `\q`.
5. Marouane répète les mêmes vérifications depuis son PC et confirme le mode utilisé (direct ou pooler) et le résultat TLS, sans transmettre son mot de passe ni son certificat privé.

Un test TCP seul ne valide pas TLS, le certificat, ni l'authentification PostgreSQL. Le test `psql` ci-dessus valide ces éléments depuis le PC qui l'exécute.

### Résultats disponibles au 15 décembre 2026

- La connexion SQL utilisée par le connecteur Supabase a été vérifiée : TLS actif, version TLS 1.3.
- Le nom direct du projet renvoie une adresse IPv6. Le shell de vérification disponible dans cette session n'a pas de route IPv6 vers le port 5432 ; le test TCP direct a échoué avant toute négociation TLS.
- Une copie portable PostgreSQL 17.12, vérifiée par SHA-256, est disponible dans `%TEMP%\LogiTrack-postgresql-client-17.12\client\bin\psql.exe`. Aucun serveur n'a été installé et aucun mot de passe n'a été demandé ou utilisé.
- Le pooler de session IPv4 a répondu sur le port 5432. Amine a exécuté la requête avec `sslmode=verify-full` et le certificat CA ; la connexion et l'authentification PostgreSQL ont réussi.
- Avant l'activation de l'enforcement, la requête de la capture d'Amine renvoyait `ssl = false` et aucun protocole/chiffrement pour la connexion backend. Supabase documente ce résultat avec son pooler lorsque **Enforce SSL on incoming connections** est désactivé : le pooler termine le TLS client, puis sa liaison vers PostgreSQL peut rester en clair. Voir [l'explication Supabase](https://supabase.com/kb/troubleshooting/pg_stat_ssl-shows-ssl-false-when-connecting-via-the-connection-pooler-59edc3).
- **Enforce SSL on incoming connections est maintenant activé** dans le tableau de bord. Le réglage a été relu après rechargement et le projet est revenu à l'état `ACTIVE_HEALTHY`.
- Après l'activation, `pg_stat_ssl` via le connecteur Supabase renvoie `ssl = true`, TLS 1.3, chiffrement `TLS_AES_256_GCM_SHA384`.
- Le `psql` d'Amine utilisait `sslmode=verify-full` et le certificat CA ; sa connexion avant enforcement a réussi sans erreur de certificat. Il reste à relancer `psql` via le pooler pour vérifier la nouvelle session côté PC et confirmer le résultat `ssl = true`.
- Le test complet reste à réaliser depuis le PC de Marouane. Pour un réseau IPv4, utiliser le pooler de session et les paramètres ci-dessus.

## État de la base

Le projet est actif. Les schémas `identity_fleet`, `shipment`, `tracking` et `notification` existent, avec PostGIS 3.3.7 dans `extensions`. Aucun modèle de données métier n'a encore été créé. Les schémas ne doivent pas être ajoutés aux schémas exposés par la Data API ; les accès applicatifs passent par les services backend.

Les rôles `logitrack_identity_fleet_runtime`, `logitrack_shipment_runtime`, `logitrack_tracking_runtime` et `logitrack_notification_runtime` sont sans connexion. Chaque rôle est limité à son schéma, avec des droits par défaut de lecture, insertion et mise à jour sur les futures tables, et d'usage/lecture sur les séquences. Les droits de suppression et de création d'objets ne sont pas accordés.

## Comptes Java pour la démo

Les comptes PostgreSQL `identity_fleet_user` et `shipment_user` disposent chacun de `LOGIN`, d'un mot de passe distinct et de `USAGE, CREATE` sur leur propre schéma uniquement. Ils héritent du rôle `logitrack_*_runtime` correspondant et peuvent utiliser le schéma `extensions`. Ils n'ont pas le privilège `CREATE` sur la base, ni `USAGE` sur le schéma de l'autre service. Les extensions PostGIS et `uuid-ossp` existent déjà dans `extensions` ; il n'est pas nécessaire de les réinstaller.

Sur le PC d'Amine, les deux mots de passe générés se trouvent dans `infrastructure/database/java-service-credentials.local.json`, ignoré par Git. Ne pas les copier dans une PR, un ticket ou un message. Pour Marouane, transmettre les accès par un canal privé adapté ou créer des comptes distincts après décision commune ; le fichier MD ne contient aucun secret.

Les migrations Flyway `V1` des services Java supposent maintenant que les schémas ont été provisionnés avant leur démarrage. Cela permet aux applications de créer leurs tables sans droit global de création de schéma. Configurer `DATASOURCE_URL`, `DATASOURCE_USERNAME` et `DATASOURCE_PASSWORD` pour chaque service avec sa propre identité, activer le profil `supabase`, puis vérifier les lignes Flyway dans les journaux et la présence de `flyway_schema_history` dans chaque schéma. Ne pas utiliser `postgres` comme compte applicatif.

La connexion JDBC avec chacun des deux nouveaux comptes a réussi depuis le PC d'Amine via le pooler de session, avec `sslmode=verify-full` et le certificat CA. Le nom d'utilisateur dans ce mode est `<role>.qhmatxjcgnnprblkdlfb`. Flyway a appliqué avec succès V1–V2 dans `identity_fleet` et V1–V3 dans `shipment` ; les cinq entrées de `flyway_schema_history` ont `success = true`. Pour Shipment, définir explicitement `FLYWAY_ENABLED=true` : son profil `supabase` ne l'active pas par défaut. Le mode TLS `verify-full` et le certificat CA local restent requis.
