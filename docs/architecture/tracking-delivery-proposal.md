# Tracking & Delivery — proposition à valider

Ce document prépare le travail d’Amine. Les routes et événements ci-dessous sont des propositions pour la revue avec Marouane. Le service Shipment reste propriétaire du cycle de vie de l’expédition.

## Responsabilités

- Shipment émet l’affectation d’une expédition à un chauffeur et à un véhicule. Tracking conserve l’identifiant de l’expédition et l’état de la mission, sans recopier l’expédition complète.
- Tracking reçoit les positions GPS pendant une mission active et fournit la dernière position aux participants autorisés.
- Tracking conserve les incidents opérationnels et la preuve de livraison. La confirmation par QR dépend encore du choix du destinataire et du sens de lecture du code.
- Notification reçoit les événements utiles et gère leur remise. Elle ne devient pas propriétaire des données de suivi.

## Parcours proposé

| Étape | Condition | Action dans Tracking | Message vers Shipment |
| --- | --- | --- | --- |
| Affectation | `ShipmentAssigned` reçu une seule fois | Créer la mission en attente | Aucun |
| Départ | Chauffeur affecté et mission en attente | Activer le suivi | `TransportStarted` |
| Trajet | Mission active | Enregistrer les positions et incidents autorisés | Aucun message pour chaque GPS |
| Livraison | Mission active et confirmation autorisée | Enregistrer une preuve et terminer le suivi | `DeliveryConfirmed` |

La transition finale de l’expédition appartient à Shipment. Les messages répétés doivent produire le même résultat. Les règles de traitement d’une affectation annulée ou modifiée restent à convenir.

## Routes proposées

| Route | Acteur attendu | Résultat |
| --- | --- | --- |
| `POST /api/tracking/{shipmentId}/start` | Chauffeur affecté | Démarre la mission active |
| `POST /api/tracking/{shipmentId}/positions` | Chauffeur affecté, mission active | Accepte une position GPS |
| `GET /api/tracking/{shipmentId}/current` | Participant autorisé | Dernière position connue |
| `GET /api/tracking/{shipmentId}/positions` | Participant autorisé | Historique paginé |
| `POST /api/incidents` | Chauffeur affecté | Déclare un incident |
| `GET /api/incidents/{id}` | Participant autorisé | Détail d’un incident |
| `POST /api/deliveries/{shipmentId}/confirm` | Acteur à décider | Confirme la livraison après validation du QR |
| `GET /api/deliveries/{shipmentId}/proof` | Participant autorisé | Preuve de livraison |

Chaque service valide le jeton Keycloak et l’accès à l’expédition. Le rôle seul ne suffit pas pour lire une position ou confirmer une livraison. Une expédition inconnue donne `404`. Une requête sans jeton donne `401`. Un utilisateur sans accès donne `403`. Une transition impossible donne `409`.

## Données minimales à définir dans OpenAPI

- Identifiants d’expédition, de mission et d’incident, avec une convention commune à tous les services.
- Une position contient latitude, longitude et date de mesure en UTC. Décider de la précision, des valeurs facultatives, du rythme d’envoi et de la gestion des positions reçues en retard.
- L’historique nécessite une pagination et une durée de conservation. L’accès temps réel via SignalR doit appliquer les mêmes règles d’autorisation que REST.
- Un incident contient l’expédition, l’auteur, le type, une description et l’instant de déclaration. La liste des types reste à valider.
- Une preuve de livraison identifie l’expédition, l’instant et la méthode de confirmation. Le QR ne constitue pas à lui seul une preuve de réception physique.

## Événements proposés

`ShipmentAssigned` vient de Shipment. Tracking publie `TransportStarted`, `IncidentReported` et `DeliveryConfirmed`. Chaque message porte `eventId`, `eventType`, `occurredAt` en UTC, `schemaVersion`, `correlationId` et `payload`. La publication fiable et le traitement idempotent seront définis avant l’intégration RabbitMQ.

## Décisions attendues avec Marouane

1. Confirmer les états et les transitions de l’expédition dans Shipment, ainsi que leur correspondance avec la mission Tracking.
2. Choisir la convention des identifiants, les routes, les formats d’erreur et les champs des messages.
3. Définir comment Tracking vérifie qu’un chauffeur est affecté, et comment une affectation annulée est répercutée.
4. Déterminer qui scanne le QR, comment le destinataire est identifié et quelles preuves complémentaires sont nécessaires.
5. Définir la fréquence GPS, la conservation des positions et les participants qui peuvent voir le suivi.

Après validation, consigner les contrats REST dans `contracts/openapi` et les messages dans `contracts/events`, puis commencer par une seule opération de mission.
