# Contrat d'événements LogiTrack

> **Statut : PROPOSITION à valider avec Amine (avant de coder le publieur).**
> Ce document propose les conventions d'enveloppe et les **événements produits par le service Shipment**
> (la lane de Marouane). Les événements Tracking d'Amine (`TransportStarted`, `IncidentReported`,
> `DeliveryConfirmed`) sont en revue à la section 4. Le contrat doit encore être aligné avec le code avant d'être figé.

## 1. Enveloppe (commune à tous les événements)

Chaque événement est un **objet de messagerie** avec un gabarit versionné. Côté RabbitMQ, c'est le corps du
message (JSON UTF-8). Les métadonnées de corrélation sont aussi exposées comme **properties AMQP** pour le routage
et le re-jouage (pas seulement dans le corps).

| Champ | Type | Requis | Rôle |
|---|---|---|---|
| `eventId` | UUID v4 | oui | Identifiant unique de **cet** événement (idempotence au consommateur). Généré une fois par émission. |
| `eventType` | string | oui | Nom canonique, ex. `ShipmentAssigned`. Stable ; le changement de nom = nouvelle version. |
| `schemaVersion` | int | oui | Version du schéma du **payload** (pas de l'enveloppe). Démarre à `1`. |
| `occurredAt` | string (ISO-8601, UTC) | oui | Date/heure **métier** (ex. moment où la demande est créée). Toujours UTC, format `2026-12-18T10:00:00Z`. |
| `publishedAt` | string (ISO-8601, UTC) | oui | Date/heure de l'écriture sur la file (peut être postérieure à `occurredAt`). |
| `correlationId` | UUID | oui | Identifiant de la **transaction métier** (ici : l'id de la demande ou de l'expédition). Permet de relier tous les événements d'un même flux. |
| `producer` | string | oui | Nom du service émetteur : `shipment-service`. |
| `payload` | object | oui | Données spécifiques (voir §2). |

Règles :
- **Toute date est UTC** (pas de fuseau local). `occurredAt` = « quand c'est arrivé », `publishedAt` = « quand c'est sorti ».
- Les `id` sont des **UUID v4** (convention d'identifiants à valider : on part sur UUID v4 partout).
- Le payload ne contient que des **identifiants** vers les agrégats d'autres services, jamais la donnée intégrale
  (ex. `ShipmentAssigned` porte l'id du chauffeur/véhicule, pas leur fiche complète).

### Properties AMQP
- `x-logitrack.event-type` = `eventType`
- `x-logitrack.event-id` = `eventId`
- `x-logitrack.correlation-id` = `correlationId`
- `x-logitrack.schema-version` = `schemaVersion`

## 2. Topologie RabbitMQ (proposition)

Un **exchange** par famille de domaine, **files** par consommateur, routage par `eventType` (headers exchange
recommandé pour filtrer par type sans multiplier les queues de routing).

- Exchange : `logitrack.events` (type `topic`, durable).
- Routed key par événement : `shipment.request.created`, `shipment.offer.accepted`, `shipment.assigned`
  (convention `domaine.ressource.action` à valider).
- Files : `notification.events` (Notification), `tracking.events` (Tracking), chacune avec le même exchange en
  filtrant ses routes. Chaque consommateur doit être **idempotent** (clé = `eventId`) et gère la reprise.

> À valider avec Amine : exchange topic vs. fanout, et si le GPS/positions **ne doit pas** transiter par RabbitMQ
> (accord déjà pris dans AGENTS.md : oui, on les envoie par SignalR/REST, pas par files).

**Écart constaté en démo :** le poller Java publie aujourd'hui avec des clés de la forme `shipment.shipmentrequestcreated` et place seulement le payload dans le corps, tandis que ce document propose des clés structurées et une enveloppe versionnée. Les bindings `shipment.*` reçoivent les messages, mais les consommateurs ne doivent pas être codés sur cette divergence avant la revue commune du contrat. Le publieur reçoit `schemaVersion` en paramètre mais écrit actuellement toujours la valeur `1` ; corriger cela avant l'introduction d'une version 2.

## 3. Événements produits par Shipment (3)

### 3.1 `ShipmentRequestCreated`
- **Quand** : une demande de transport est créée (`ShipmentRequest` `OPEN`).
- **Corélation** : l'id de la demande.
- **Consommateurs** : Notification.

`payload` :
```json
{
  "shipmentRequestId": "2f0e…",
  "clientUserId": "kc-client-1",
  "origin": "Rabat",
  "destination": "Casablanca",
  "goodsDescription": "Colis fragiles",
  "weightKg": 120,
  "status": "OPEN"
}
```

### 3.2 `OfferAccepted`
- **Quand** : une offre est acceptée → demande passée `ACCEPTED`, une expédition est créée.
- **Corélation** : l'id de la demande (parent).
- **Consommateurs** : Notification.

`payload` :
```json
{
  "shipmentRequestId": "2f0e…",
  "offerId": "9a11…",
  "carrierUserId": "kc-carrier-1",
  "price": 180.00,
  "estimatedDeliveryDays": 3
}
```

### 3.3 `ShipmentAssigned`
- **Identité** : le transporteur de l'offre conduit son propre véhicule. `driverUserId` contient son sub Keycloak, identique au `carrierUserId` de `OfferAccepted`. Tracking et Notification utilisent ce même sujet.
- **Quand** : l'expédition a une affectation (chauffeur + véhicule) **et** la réservation flotte est posée.
  C'est LE signal pour que Tracking démarre une mission.
- **Corélation** : l'id de l'expédition.
- **Consommateurs** : Tracking, Notification.

`payload` :
```json
{
  "shipmentId": "5c3b…",
  "shipmentRequestId": "2f0e…",
  "acceptedOfferId": "9a11…",
  "driverUserId": "kc-carrier-1",
  "vehiclePlate": "AA-456-ZZ",
  "status": "ASSIGNED",
  "reservationId": "7d0f…"
}
```
> `reservationId` = l'id renvoyé par Identity & Fleet lors de la réservation (pour que Tracking/Fleet puissent
> le libérer en cas d'annulation).

## 4. Événements produits par Tracking (3)
> **En revue avec Amine et Marouane.** Amine a validé le sens du scan à la livraison : le chauffeur authentifié scanne le QR et recueille une preuve du destinataire. Le type exact de preuve et sa vérification restent à convenir. Les payloads ci-dessous restent des propositions jusqu'à la revue commune.

### 4.1 `TransportStarted`
- **Quand** : le chauffeur démarre la mission (via l'app mobile), l'expédition passe `IN_TRANSIT`.
- **Corélation** : l'id de l'expédition.
- **Consommateurs** : Shipment (maj état), Notification.

`payload` :
```json
{
  "shipmentId": "5c3b…",
  "startedAt": "2026-12-18T08:15:00Z",
  "driverUserId": "kc-carrier-1",
  "clientUserId": "kc-client-1",
  "vehiclePlate": "AA-456-ZZ",
  "originGps": { "lat": 35.7595, "lon": -5.8340 }
}
```

### 4.2 `IncidentReported`
- **Quand** : le chauffeur signale un incident (panne, retard, marchandise endommagée, etc.).
- **Corélation** : l'id de l'expédition.
- **Consommateurs** : Shipment, Notification.

`payload` :
```json
{
  "shipmentId": "5c3b…",
  "incidentId": "a1b2…",
  "type": "BREAKDOWN",           // BREAKDOWN | DELAY | DAMAGED_GOODS | ACCIDENT | OTHER
  "description": "Panne moteur sur A3, dépanneuse en route",
  "reportedAt": "2026-12-18T10:30:00Z",
  "reportedByDriverUserId": "kc-carrier-1",
  "gpsPosition": { "lat": 34.0209, "lon": -6.8416 },
  "severity": "HIGH"             // LOW | MEDIUM | HIGH | CRITICAL
}
```

### 4.3 `DeliveryConfirmed`
- **Quand** : le chauffeur authentifié scanne le QR de l'expédition et recueille une preuve du destinataire ; Tracking valide le jeton et la preuve avant de confirmer.
- **Corélation** : l'id de l'expédition.
- **Consommateurs** : Shipment (passe `DELIVERED`), Notification.

`payload` :
```json
{
  "shipmentId": "5c3b…",
  "deliveryProofId": "d3f4…",
  "confirmedAt": "2026-12-18T14:45:00Z",
  "confirmedByDriverUserId": "kc-carrier-1"
}
```

L'événement transmet seulement l'identifiant de la preuve conservée par Tracking. Il ne contient ni le jeton QR (brut ou dérivé), ni signature, ni position GPS : les consommateurs n'en ont pas besoin pour changer l'état ou notifier les participants. La méthode de collecte de la preuve et la vérification du destinataire doivent être précisées avant l'implémentation de la confirmation.

## 5. Transitions d'état (rappel)
- `ShipmentRequest` : `OPEN` → `ACCEPTED` (une offre acceptée) ; `OPEN` → `CANCELLED`.
- `Offer` : `PENDING` → `ACCEPTED` ou `REJECTED`.
- `Shipment` : `ASSIGNED` → `IN_TRANSIT` (Tracking) → `DELIVERED` (Tracking) ; `CANCELLED`.
  Shipment n'émet pas `IN_TRANSIT`/`DELIVERED` : ce sont les retours `TransportStarted` / `DeliveryConfirmed`
  de Tracking (à conventionner avec Amine) qui font avancer cet état.

## 6. Décisions ouvertes (à trancher avec Amine)
1. **Nommage** des `eventType` et des routed keys (c'est une proposition, pas encore canonique).
2. **Publication fiable** : passage à un **outbox transactionnel** (l'événement est écrit dans la BDD de Shipment
   puis republié) pour garantir « pas d'événement sans l'opération, et l'inverse » — ou on reste sur publication
   directe + re-émission manuelle pour la PFA.
3. **Idempotence** : clé de dé-doublonnage = `eventId` au consommateur ; à confirmer le mécanisme (table des événements consommés).
4. **RabbitMQ réel** : la PFA doit-elle tourner avec RabbitMQ Docker, ou suffira-t-il de documenter le contrat
   et simuler l'émission pour la démo ?
5. Les 3 événements **Tracking** d'Amine (à ajouter ici une fois convenus).

## Parcours mobile � integration locale

`OfferCreated` est publie dans la meme transaction que la proposition, via l'outbox Shipment.
Payload : `requestId`, `offerId`, `clientUserId`, `carrierUserId` (identifiants UUID / sujets Keycloak).
Les en-tetes event-id, event-type et schema-version suivent le format du poller Java existant.
Notification avertit uniquement le proprietaire `clientUserId`.

`ShipmentRequestCreated` confirme la publication a son proprietaire et alimente un fil
commun de nouvelles demandes visible uniquement aux transporteurs authentifies.
Le message du fil ne contient pas de donnees personnelles. La marque de lecture est propre
a chaque compte. `ShipmentAssigned` avertit le transporteur et `TransportStarted` le client.
La liste des missions est obtenue par `GET /api/shipments/missions`, independamment du fil.
Les notifications restent en memoire dans cette demonstration, sans push systeme Android.
