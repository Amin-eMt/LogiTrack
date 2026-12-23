# Passation démo LogiTrack — Amine et Marouane

Ce fichier permet à Marouane de reprendre le travail sur **son propre PC**. Il décrit l'état vérifié, les décisions et les étapes restantes. Aucun secret n'est stocké ici.

## État des branches et revues (vérifié le 23 décembre 2026)

| Élément | État | Action attendue |
|---|---|---|
| PR #5 Java → `develop` | Fusionnée | Mettre `develop` à jour localement. |
| [PR #7 routes YARP](https://github.com/Amin-eMt/LogiTrack/pull/7) | Ouverte, revue de Marouane demandée | Relire les destinations Java et la protection `/internal/shipments/**`. |
| [PR #14 clients Keycloak](https://github.com/Amin-eMt/LogiTrack/pull/14) | Ouverte | Relire rôles, audiences et comptes de service. |
| [PR #15 corrections Java](https://github.com/Amin-eMt/LogiTrack/pull/15) | Ouverte, revue de Marouane demandée | Relire le jeton Shipment → Fleet, le DTO d'offre et les migrations Flyway. |
| [PR #17 Supabase et RabbitMQ](https://github.com/Amin-eMt/LogiTrack/pull/17) | Brouillon | Relire les comptes de base, la topologie RabbitMQ et les commandes de démarrage. |
| [PR #18 événements Tracking](https://github.com/Amin-eMt/LogiTrack/pull/18) | Brouillon | Décider ensemble du format d'enveloppe et des clés de routage. |
| [PR #19 ProblemDetails](https://github.com/Amin-eMt/LogiTrack/pull/19) | Brouillon | Relire le format d'erreur commun ; pagination encore à implémenter. |
| [PR #20 smoke YARP](https://github.com/Amin-eMt/LogiTrack/pull/20) | Ouverte | Relire le test de la passerelle après #7 et #15. |
| [PR #21 Notifications .NET](https://github.com/Amin-eMt/LogiTrack/pull/21) | Brouillon, revue de Marouane demandée | Relire l'API privée, le consommateur `ShipmentAssigned` et la déduplication temporaire en mémoire. |

La PR #2 reste inchangée : son sens de fusion était incorrect et doit être examiné ensemble avant toute fermeture. Les nouvelles branches de travail utilisent `feature/*`. La PR #21 a deux contrôles CI réussis (.NET et Angular) ; le workflow actuel ne lance pas les tests Java, qui ont été exécutés localement. Aucune de ces PR ouvertes n'est fusionnée dans `develop`.

## Ce qui a été vérifié sur le PC d'Amine

- Keycloak local : realm `logitrack`, clients Java et Tracking, audiences API, rôles realm. Le rôle `tracking-service` a été attribué aux **deux** comptes de service Tracking et Shipment, conformément à la décision d'Amine.
- Supabase PostgreSQL : schémas `identity_fleet` et `shipment` isolés ; comptes de connexion dédiés ; PostGIS et `uuid-ossp` déjà installés. Connexion JDBC avec validation TLS complète réussie. Flyway : V1–V2 Identity & Fleet et V1–V3 Shipment, toutes réussies.
- RabbitMQ local : exchange durable `logitrack.events` de type `topic`, files durables `notification.events` et `tracking.events`, liaisons `shipment.*`. Un événement créé par Shipment en H2 est arrivé dans les deux files ; les messages de test ont été retirés.
- L'appel Java demande → offre → acceptation → réservation Fleet → affectation Shipment a réussi en local H2 + Keycloak avec les corrections de la PR #15.
- Les routes YARP de la PR #7 renvoient `401` sans jeton. Les API Java et .NET ont été compilées ; la PR #19 a été vérifiée avec des réponses HTTP 404 `application/problem+json` sur chaque plateforme.
- Le smoke `scripts/smoke-protected-notification.ps1 -Offline` a vérifié Keycloak → Fleet/Shipment Java → RabbitMQ → Notifications .NET : six refus Java `403`, Notifications `401` sans jeton, notification reçue uniquement par le chauffeur affecté et lecture interdite à un autre compte (`404`). Il utilise H2 et un broker temporaire ; les files locales habituelles sont restées vides.

La démo complète via Angular/Flutter, passerelle, événements Tracking consommés et livraison **n'est pas encore validée**.

## Reproduire sur le PC de Marouane

1. Cloner le dépôt, puis récupérer `develop` et les PR à relire. Ne pas travailler à deux dans le même dossier local ; chacun pousse sa branche et ouvre une PR vers `develop`.
2. Vérifier Java 21, Maven, Docker Desktop et Compose. Pour les tests Java hors ligne, les dépendances Maven doivent déjà être présentes dans le cache ; sinon, lancer d'abord Maven normalement.
3. Suivre [la procédure Supabase](../../infrastructure/database/README.md) et [la procédure RabbitMQ](../../infrastructure/rabbitmq/README.md). La base est partagée, le broker et Keycloak tournent localement sur chaque PC.
4. Demander les identifiants de base et de service par un **canal privé** ou définir ensemble des comptes distincts. Ne jamais publier `.env`, les fichiers `*.local.json`, les certificats ni les mots de passe dans Git ou une PR.
5. Relire d'abord les PR #7, #14 et #15, nécessaires au parcours protégé ; puis #17 et #21 pour les événements Notifications. Décider du format d'événement dans #18 avant de figer le consommateur. Vérifier les CI et refaire `scripts/smoke-protected-notification.ps1` sur chaque PC après intégration. La branche `feature/demo-integration-check` sert aux tests d'assemblage et ne remplace pas la revue des PR ciblées.

## Décisions et points encore ouverts

- Livraison : le chauffeur authentifié scanne le QR et recueille une preuve du destinataire. Le type de preuve et la vérification du destinataire restent à définir ensemble. L'événement `DeliveryConfirmed` ne doit transporter que l'identifiant de la preuve, pas le QR ni la preuve brute.
- Pagination cible validée par Amine : requête `page=0`, `size=20` ; réponse `{items, page, size, totalItems}`. Les contrôleurs Java renvoient encore des tableaux : adapter le code et OpenAPI avant de figer la spécification.
- Le poller Java publie actuellement un corps contenant seulement le payload et une clé `shipment.<eventType en minuscules>`. Le document d'événements propose une enveloppe versionnée et d'autres clés. Notifications accepte temporairement le format Java actuel, avec `eventId` dans l'en-tête ; la PR #18 expose cet écart pour décision commune avant de figer les contrats.
- Un test E2E complet reste à exécuter après intégration des PR et du consommateur Tracking : demande → offre → acceptation → affectation → événement → suivi → livraison. Le trajet jusqu'à Notifications a déjà été vérifié séparément.
