# SignalR Tracking — premier événement GPS

Le hub authentifié est disponible sur `/hubs/tracking`, directement sur Tracking ou via YARP. Seuls les jetons Keycloak portant le rôle `driver` ou `client` peuvent se connecter. Le serveur identifie chaque connexion par le claim `sub` du jeton.

Après un `POST /api/tracking/{shipmentId}/positions` accepté, Tracking envoie `PositionUpdated` aux connexions du chauffeur actuellement affecté et du client propriétaire de la demande. Ces sujets viennent de la réponse interne de Shipment vérifiée pour ce POST. Si `clientUserId` n'est pas encore fourni par Shipment, seul le chauffeur reçoit le message. Un GPS refusé ne produit aucun événement.

```json
{
  "shipmentId": "00000000-0000-0000-0000-000000000001",
  "latitude": 33.9716,
  "longitude": -6.8498,
  "measuredAtUtc": "2026-12-23T10:00:00Z"
}
```

Le POST reste la source de la position la plus récente en mémoire. En cas de connexion absente ou de diffusion échouée, le destinataire peut relire `GET /api/tracking/{shipmentId}/current` selon ses droits. Ce premier transport ne garantit pas la remise des messages hors ligne ni la persistance de l'historique. La révocation d'un rôle sur un jeton déjà connecté n'interrompt pas instantanément la connexion ; il faudra traiter la durée des sessions avant un déploiement réel.
