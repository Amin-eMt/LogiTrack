# Lecture de la dernière position GPS

`GET /api/tracking/{shipmentId}/current` lit la dernière position conservée en mémoire pendant une mission active. Le premier contrat réserve cette lecture au chauffeur affecté. Le service vérifie le rôle du jeton, la session active et l'affectation courante dans Shipment avant de retourner la position.

Réponses : `200` avec `latitude`, `longitude`, `measuredAtUtc` ; `404` si aucune position n'a encore été reçue ; `403` si le chauffeur diffère ; `409` si la mission est inactive ; `503` si Shipment ou Keycloak ne permet pas de vérifier l'affectation. Un jeton absent ou invalide donne `401`.

L'accès du client et du transporteur, l'historique et la persistance seront définis avec le binôme. Le contrat de cette première lecture est dans `contracts/openapi/tracking-gps.openapi.yaml`.
