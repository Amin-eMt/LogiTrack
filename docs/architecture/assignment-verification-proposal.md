# Vérification du chauffeur affecté — proposition à valider

Ce document prépare l'intégration entre Shipment (Java) et Tracking (ASP.NET Core). Il ne fixe pas encore un contrat REST ou événementiel. Les deux développeurs doivent choisir le mécanisme avant l'API de démarrage de mission et l'enregistrement GPS.

## État du code observé

Dans la branche Java `feature/java-identity-fleet` examinée au commit `f581c45`, `Shipment` utilise un UUID, conserve `driverUserId` et les états `ASSIGNED`, `IN_TRANSIT`, `DELIVERED`, `CANCELLED`. Le contrôleur expose une recherche d'affectation **par identifiant de demande** (`GET /api/shipments/{requestId}/assignment`), mais aucune recherche par identifiant d'expédition. Tracking reçoit normalement un `shipmentId` ; il ne peut donc pas vérifier directement son chauffeur avec la route actuelle. La PR Java #5 est encore en brouillon.

La branche a ensuite été réécrite au commit `afa729c` ; les trois points ci-dessous restent présents dans cette version :

- `ShipmentAssignmentService.findById(UUID)` existe, mais aucun contrôleur ne l'expose par `shipmentId`. L'option REST pourrait réutiliser cette méthode après accord sur la route et l'autorisation.
- `KEYCLOAK_ENABLED` vaut `false` par défaut dans Shipment. Même lorsque l'authentification est activée, la configuration actuelle demande seulement un utilisateur authentifié pour les routes métier ; l'accès à **cette expédition** doit encore être vérifié.
- `AcceptOfferDto` transmet `driverUserId` et `vehiclePlate` fournis par l'appelant. Le parcours d'acceptation observé ne vérifie pas encore que ces ressources sont autorisées et réservées dans Fleet. Tracking ne doit pas traiter cette valeur comme une preuve suffisante sans accord sur cette vérification.

## Parcours minimal proposé

1. Shipment affecte un chauffeur et crée l'expédition.
2. Le chauffeur authentifié demande le démarrage de la mission avec l'UUID de l'expédition.
3. Tracking vérifie que l'expédition est affectée à la valeur `sub` du jeton Keycloak et qu'elle est dans un état autorisant le départ.
4. Tracking conserve une session active. Il n'accepte les positions GPS que pour ce même chauffeur pendant cette session.
5. Une annulation ou un changement de chauffeur invalide la session avant toute nouvelle position.

Le rôle `driver` seul ne suffit pas : le chauffeur doit être **celui de cette expédition**.

## Deux mécanismes possibles

| Choix | Fonctionnement | Point à résoudre |
| --- | --- | --- |
| REST au démarrage | Shipment ajoute une lecture par `shipmentId`. Tracking l'appelle au départ de la mission, puis garde l'affectation active localement. | Définir l'authentification entre services et comment notifier une annulation ou une réaffectation après le départ. |
| Événement `ShipmentAssigned` | Shipment publie l'affectation ; Tracking conserve une copie limitée à `shipmentId`, `driverUserId` et état de mission. | Définir aussi les événements d'annulation/réaffectation, la reprise après panne, l'idempotence et la publication fiable. |

Pour une première intégration locale, **REST au démarrage** paraît plus simple à vérifier. Ce choix reste une proposition ; il n'autorise pas un accès direct aux tables de Shipment ni un appel à Shipment pour chaque point GPS.

## Réponses nécessaires avant le code de l'API

1. Choix commun : REST au démarrage ou événements d'affectation ?
2. L'identifiant `driverUserId` est-il exactement le `sub` Keycloak du chauffeur ?
3. Quel état Shipment autorise le départ, et que deviennent la mission et les positions après annulation ou réaffectation ?
4. Comment authentifier l'appel interne Tracking → Shipment si REST est choisi ?
5. Qui ajoute la lecture par `shipmentId` dans Shipment, puis comment les deux services testent-ils ensemble le cas autorisé et le cas refusé ?

Après validation par Amine et Marouane, consigner la réponse dans `contracts/`, puis implémenter une seule opération de démarrage de mission avec un test d'accès par expédition.
