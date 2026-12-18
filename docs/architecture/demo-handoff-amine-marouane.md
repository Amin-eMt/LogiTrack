# Passation démo LogiTrack — Amine et Marouane

Ce fichier permet à Marouane de reprendre le travail sur **son propre PC**. Il décrit l'état vérifié, les décisions et les étapes restantes. Aucun secret n'est stocké ici.

## État des branches et revues

| Élément | État | Action attendue |
|---|---|---|
| PR #5 Java → `develop` | Fusionnée | Mettre `develop` à jour localement. |
| PR #7 routes YARP | Brouillon | Relire les destinations Java et la protection `/internal/shipments/**`. |
| PR #14 clients Keycloak | Brouillon | Relire rôles, audiences et comptes de service. |
| PR #15 corrections Java | Brouillon | Relire le jeton Shipment → Fleet, le DTO d'offre et les migrations Flyway. |
| PR #17 Supabase et RabbitMQ | Brouillon | Relire les comptes de base, la topologie RabbitMQ et les commandes de démarrage. |
| PR #18 événements Tracking | Brouillon | Décider ensemble du format d'enveloppe et des clés de routage. |
| PR #19 ProblemDetails | Brouillon | Relire le format d'erreur commun ; pagination encore à implémenter. |

La PR #2 reste inchangée : son sens de fusion était incorrect et doit être examiné ensemble avant toute fermeture. Les nouvelles branches de travail utilisent `feature/*`.

## Ce qui a été vérifié sur le PC d'Amine

- Keycloak local : realm `logitrack`, clients Java et Tracking, audiences API, rôles realm. Le rôle `tracking-service` a été attribué aux **deux** comptes de service Tracking et Shipment, conformément à la décision d'Amine.
- Supabase PostgreSQL : schémas `identity_fleet` et `shipment` isolés ; comptes de connexion dédiés ; PostGIS et `uuid-ossp` déjà installés. Connexion JDBC avec validation TLS complète réussie. Flyway : V1–V2 Identity & Fleet et V1–V3 Shipment, toutes réussies.
- RabbitMQ local : exchange durable `logitrack.events` de type `topic`, files durables `notification.events` et `tracking.events`, liaisons `shipment.*`. Un événement créé par Shipment en H2 est arrivé dans les deux files ; les messages de test ont été retirés.
- L'appel Java demande → offre → acceptation → réservation Fleet → affectation Shipment a réussi en local H2 + Keycloak avec les corrections de la PR #15.
- Les routes YARP de la PR #7 renvoient `401` sans jeton. Les API Java et .NET ont été compilées ; la PR #19 a été vérifiée avec des réponses HTTP 404 `application/problem+json` sur chaque plateforme.

Ces vérifications sont individuelles. La démo complète via Angular/Flutter, passerelle, événements consommés et livraison **n'est pas encore validée**.

## Reproduire sur le PC de Marouane

1. Cloner le dépôt, puis récupérer `develop` et les PR à relire. Ne pas travailler à deux dans le même dossier local ; chacun pousse sa branche et ouvre une PR vers `develop`.
2. Vérifier Java 21, Maven, Docker Desktop et Compose. Pour les tests Java hors ligne, les dépendances Maven doivent déjà être présentes dans le cache ; sinon, lancer d'abord Maven normalement.
3. Suivre [la procédure Supabase](../../infrastructure/database/README.md) et [la procédure RabbitMQ](../../infrastructure/rabbitmq/README.md). La base est partagée, le broker et Keycloak tournent localement sur chaque PC.
4. Demander les identifiants de base et de service par un **canal privé** ou définir ensemble des comptes distincts. Ne jamais publier `.env`, les fichiers `*.local.json`, les certificats ni les mots de passe dans Git ou une PR.
5. Après revue des PR, intégrer les branches dans le bon ordre : corrections Java et Keycloak/YARP, puis infrastructure et contrats. Vérifier les CI et refaire le smoke test de bout en bout sur chaque PC.

## Décisions et points encore ouverts

- Livraison : le chauffeur authentifié scanne le QR et recueille une preuve du destinataire. Le type de preuve et la vérification du destinataire restent à définir ensemble. L'événement `DeliveryConfirmed` ne doit transporter que l'identifiant de la preuve, pas le QR ni la preuve brute.
- Pagination cible validée par Amine : requête `page=0`, `size=20` ; réponse `{items, page, size, totalItems}`. Les contrôleurs Java renvoient encore des tableaux : adapter le code et OpenAPI avant de figer la spécification.
- Le poller Java publie actuellement un corps contenant seulement le payload et une clé `shipment.<eventType en minuscules>`. Le document d'événements propose une enveloppe versionnée et d'autres clés. La PR #18 expose cet écart pour décision commune. Ne pas écrire les consommateurs sur deux formats divergents.
- Un test E2E complet reste à exécuter après intégration des PR et des consommateurs Tracking/Notification : demande → offre → acceptation → affectation → événement → suivi → livraison.
