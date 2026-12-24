# Vérifier le transporteur de l'offre lors d'une réservation

Statut : proposition à valider par Marouane et Amine. Le contrat REST commun
et les DTO ne sont pas modifiés par cette étape.

Le correctif local Fleet refuse un chauffeur et un véhicule de transporteurs
différents. Il ne permet pas encore de vérifier que leur transporteur est celui
de l'offre acceptée : cette information manque dans la requête de réservation.

## Proposition précise

Ajouter `carrierUserId`, obligatoire, au corps de
`POST /api/reservations/by-resource`, avec les trois champs existants
`shipmentId`, `driverUserId` et `vehiclePlate`.

- `carrierUserId` désigne le sujet Keycloak du transporteur de l'offre.
- Shipment le lit dans l'offre persistée, jamais dans le corps d'acceptation.
- Fleet résout le profil utilisateur TRANSPORTEUR puis son entité Transporteur.
- Fleet exige que le chauffeur et le véhicule référencent cet identifiant
  Transporteur, en plus du contrôle de disponibilité et des réservations actives.
- Un champ absent produit 400. Une association incohérente produit 409, selon le
  format de conflit déjà utilisé par Fleet. Les identifiants inconnus produisent 404.

L'ajout obligatoire modifie le contrat existant. Les deux déploiements et la
proposition OpenAPI devront être coordonnés après validation commune. L'ancienne
réservation par UUID devra être explicitement limitée ou adaptée pour ne pas
permettre de contourner la vérification du transporteur attendu.

## Tests à ajouter après accord

1. Chauffeur et véhicule du transporteur de l'offre : réservation ACTIVE.
2. Chauffeur et véhicule du même autre transporteur : refus.
3. Chauffeur et véhicule de deux transporteurs : refus.
4. `carrierUserId` absent ou profil inconnu : refus sans réservation.
5. Échec Fleet pendant l'acceptation : demande OPEN, offre PENDING, aucune
   expédition ni événement d'acceptation persisté.

Cette proposition ne change ni les migrations V1 ni les services .NET.
