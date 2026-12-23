# Lecture de la dernière position GPS

`GET /api/tracking/{shipmentId}/current` lit la dernière position conservée en mémoire pendant une mission active. Le chauffeur affecté peut la consulter. La branche `feature/tracking-client-gps-read` prépare aussi l'accès du client propriétaire : son `sub` doit correspondre au `clientUserId` renvoyé par Shipment. Le service vérifie le rôle du jeton, la session active et l'affectation courante avant de retourner la position.

Réponses : `200` avec `latitude`, `longitude`, `measuredAtUtc` ; `404` si aucune position n'a encore été reçue ; `403` si le chauffeur diffère ; `409` si la mission est inactive ; `503` si Shipment ou Keycloak ne permet pas de vérifier l'affectation. Un jeton absent ou invalide donne `401`.

Sans `clientUserId` dans la réponse interne de Shipment, l'accès client est refusé. L'adaptation Java et le test HTTP complet avec deux clients sont encore nécessaires. L'accès du transporteur, l'historique et la persistance restent à définir avec le binôme. Le contrat de cette lecture est dans `contracts/openapi/tracking-gps.openapi.yaml`.
