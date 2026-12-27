# Notifications : première API locale

Cette branche ajoute deux routes protégées au service .NET Notification :

- `GET /api/notifications?page=0&size=20` retourne `{items, page, size, totalItems}` pour le `sub` Keycloak du jeton. La taille autorisée est de 1 à 100 ; les éléments sont triés du plus récent au plus ancien.
- `PUT /api/notifications/{id}/read` marque uniquement une notification du compte connecté comme lue et répond `204`. Un deuxième appel conserve le premier `readAt`. Un identifiant inconnu ou appartenant à un autre compte donne `404`.

Le contrat exact est dans `contracts/openapi/notification-inmemory.openapi.yaml`. Le magasin en mémoire ne survit pas au redémarrage. Aucun endpoint public ne permet de créer une notification.

## Premier consommateur `ShipmentAssigned`

Le consommateur RabbitMQ est désactivé par défaut. Pour le broker local, définir `RabbitMq__Enabled=true`, `RabbitMq__Host=localhost`, `RabbitMq__Port=5672`, `RabbitMq__Username` et `RabbitMq__Password` dans l'environnement du processus .NET. La file par défaut est `notification.events` et peut être changée avec `RabbitMq__Queue`. Ne pas mettre le mot de passe dans Git.

Le poller Java actuel publie le payload JSON seul avec `x-logitrack.event-type=ShipmentAssigned` et `x-logitrack.event-id` dans les en-têtes. Le service crée une notification pour `driverUserId` uniquement. Il acquitte le message après création ; une redélivrance du même `eventId` retourne la notification existante. Les autres types d'événements de la file sont acquittés sans notification. Un événement `ShipmentAssigned` invalide reste dans la file pour correction et peut bloquer les messages suivants ; il faut prévoir une file de quarantaine avant une exploitation durable.

Cette adaptation est temporaire : le contrat proposé dans `contracts/events/README.md` décrit une enveloppe différente. Le format définitif et les autres destinataires doivent être alignés avec Marouane. La déduplication, comme les notifications, est seulement en mémoire et disparaît au redémarrage. Le parcours RabbitMQ synthétique peut être vérifié avec `dotnet run --project backend/dotnet/notification-broker-smoke/NotificationBrokerSmoke.csproj` après avoir défini `LOGITRACK_SMOKE_RABBITMQ_USER`, `LOGITRACK_SMOKE_RABBITMQ_PASSWORD` et, au besoin, `LOGITRACK_SMOKE_RABBITMQ_HOST` et `LOGITRACK_SMOKE_RABBITMQ_PORT`.

Pour vérifier le vrai publieur Java et le consommateur .NET ensemble, démarrer Docker Desktop puis exécuter `./scripts/smoke-java-notification.ps1` à la racine du dépôt. Utiliser `-Offline` si les dépendances Maven sont déjà présentes sur le PC et que le réseau est indisponible. Le script construit Shipment, démarre un broker isolé et Shipment sur H2 local, puis crée une demande, une offre et une affectation. Il vérifie que le chauffeur reçoit une notification issue de l'événement Java. Le conteneur, le processus Java et les fichiers temporaires sont supprimés à la fin. Ce contrôle désactive Keycloak et la réservation Fleet afin d'isoler l'interopérabilité des événements ; il ne valide pas le parcours protégé complet.

Pour le parcours protégé, démarrer Keycloak local et appliquer `infrastructure/keycloak/Configure-DemoClients.ps1` si les clients de démonstration ne sont pas encore configurés. Exécuter ensuite `./scripts/smoke-protected-notification.ps1` depuis la racine du dépôt (`-Offline` si Maven est déjà en cache). Ce script démarre Fleet et Shipment avec Keycloak sur H2, puis Notifications .NET et un RabbitMQ temporaire. Il vérifie les refus d'accès Java, le `401` sans jeton, la notification du chauffeur, l'isolation d'un autre compte et le marquage comme lue. Les comptes Keycloak de test, les trois processus et le broker temporaire sont supprimés à la fin ; les files RabbitMQ habituelles ne sont pas utilisées. Supabase n'est pas sollicité.

Vérifications de l'API : compilation du service .NET sans erreur ni avertissement ; smoke local couvrant pagination, séparation entre comptes, marquage idempotent et réponses des contrôleurs. Le service lancé en local répond `200` sur `/health` et `401` sur les deux routes métier sans jeton. La persistance en base reste à faire.
