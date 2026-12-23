# Notifications : première API locale

Cette branche ajoute deux routes protégées au service .NET Notification :

- `GET /api/notifications?page=0&size=20` retourne `{items, page, size, totalItems}` pour le `sub` Keycloak du jeton. La taille autorisée est de 1 à 100 ; les éléments sont triés du plus récent au plus ancien.
- `PUT /api/notifications/{id}/read` marque uniquement une notification du compte connecté comme lue et répond `204`. Un deuxième appel conserve le premier `readAt`. Un identifiant inconnu ou appartenant à un autre compte donne `404`.

Le contrat exact est dans `contracts/openapi/notification-inmemory.openapi.yaml`. Le magasin en mémoire ne survit pas au redémarrage. Aucun endpoint public ne permet de créer une notification. La méthode `Add` du magasin est une entrée interne prévue pour un futur consommateur d'événements ; elle n'est pas encore reliée à RabbitMQ, car le format publié et la résolution des destinataires restent à aligner avec Marouane.

Vérifications : compilation du service .NET sans erreur ni avertissement ; smoke local couvrant pagination, séparation entre comptes, marquage idempotent et réponses des contrôleurs. Le service lancé en local répond `200` sur `/health` et `401` sur les deux routes métier sans jeton. Le test ne prouve pas encore la consommation d'un événement métier ni la persistance en base.
