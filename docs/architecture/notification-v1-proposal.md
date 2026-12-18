# Notifications dans l'application — proposition v1

**Statut : à valider par Amine et Marouane.** Le [contrat OpenAPI proposé](../../contracts/openapi/notification-v1.proposed.yaml) précise les routes pour la revue ; il n'est pas encore validé ni implémenté. Aucun contrat événementiel, table ou route métier n'est créé par cette proposition.

## Objectif et périmètre proposé

Afficher à un utilisateur connecté les événements importants qui le concernent, puis lui permettre de marquer une notification comme lue. La première version se limiterait aux notifications visibles dans l'application web ou mobile. L'envoi par e-mail, SMS ou push et les préférences de canal restent hors de cette première version, sous réserve de validation.

Le service Notifications posséderait ses propres enregistrements dans le schéma `notification`. Il ne lirait pas directement les tables de Shipment, Fleet ou Tracking. Keycloak resterait responsable de l'authentification ; une notification référencerait le `sub` Keycloak de son destinataire.

## Enregistrement minimal proposé

| Champ | Rôle |
|---|---|
| `id` (UUID) | Identifiant de la notification. |
| `recipientUserId` (chaîne) | `sub` Keycloak du destinataire. |
| `type` (chaîne) | Catégorie fonctionnelle, à définir avec les événements. |
| `title` et `body` (chaînes) | Texte affiché à l'utilisateur ; pas de secret ni de donnée GPS brute. |
| `createdAt` (UTC) | Date de création pour le tri. |
| `readAt` (UTC, facultatif) | `null` si non lue ; horodatage du premier marquage comme lue. |
| `sourceEventId` (UUID, facultatif) | Identifiant de l'événement source pour éviter les doublons lors d'une nouvelle livraison RabbitMQ. |

## API proposée, à confirmer avant implémentation

| Opération | Comportement proposé |
|---|---|
| `GET /api/notifications` | Retourne uniquement les notifications du `sub` du jeton, les plus récentes d'abord. Proposition : `limit` entre 1 et 100 (20 par défaut), curseur opaque et réponse `{items, nextCursor}`. |
| `PUT /api/notifications/{id}/read` | Marque comme lue une notification appartenant au `sub` du jeton. Répéter l'appel ne modifie pas `readAt`. Réponse proposée : `204`. |

Les deux routes exigeraient un jeton Keycloak valide destiné à l'API .NET. Le destinataire ne serait jamais fourni par le client dans l'URL ou le corps de la requête. Pour un identifiant absent ou appartenant à une autre personne, la réponse proposée est `404`, afin de ne pas révéler l'existence de la notification. Une requête sans jeton reçoit `401`.

## Création des notifications, étape ultérieure

Shipment et Tracking publieraient des événements métier convenus entre les deux développeurs. Notifications transformerait seulement les événements utiles en enregistrements destinés aux bons utilisateurs. Avant de connecter RabbitMQ, il faut valider le schéma de chaque événement, la façon d'identifier ses destinataires, la gestion des doublons, les reprises après panne et la publication fiable. Aucun endpoint public de création de notification n'est proposé.

## Décisions à valider ensemble

1. Première version limitée aux notifications dans l'application, sans e-mail, SMS ou push ?
2. Champs et format exact des réponses, pagination et durée de conservation ?
3. Quels événements génèrent une notification et pour quels acteurs ?
4. Comment les producteurs transmettent-ils les `sub` des destinataires sans donner au service Notifications un accès direct à leurs bases ?
5. Quel environnement de base de données utiliser pour les premiers tests, sans toucher aux données partagées ?

Après ces décisions, consigner le REST dans `contracts/openapi` et les événements dans `contracts/events`, puis implémenter une seule opération et la vérifier avant de poursuivre.
