# RabbitMQ local pour la démo

Le broker local transporte les événements métier entre services. Les positions GPS restent envoyées par l'API Tracking et SignalR ; elles ne passent pas par ces files.

## Démarrer et vérifier

1. Copier `.env.example` en `.env` dans ce dossier et choisir un mot de passe aléatoire. Le fichier `.env` est ignoré par Git.
2. Depuis la racine du dépôt :

   ```powershell
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml up -d
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml ps
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml exec rabbitmq rabbitmqctl import_definitions /etc/rabbitmq/definitions.json
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml exec rabbitmq rabbitmqctl list_exchanges name type durable
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml exec rabbitmq rabbitmqctl list_queues name durable
   docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml exec rabbitmq rabbitmqctl list_bindings source_name destination_name routing_key
   ```

3. L'interface de gestion est sur `http://localhost:15672` et AMQP sur `localhost:5672`. Utiliser `RABBITMQ_USERNAME` et `RABBITMQ_PASSWORD` de `.env`. Pour le service Java Shipment, fournir les mêmes valeurs sous `RABBITMQ_USERNAME` et `RABBITMQ_PASSWORD` ; les autres services utilisent leurs variables de configuration équivalentes.

L'exchange `logitrack.events` est de type `topic` et durable. `notification.events` et `tracking.events` sont des files durables liées par `shipment.*`, ce qui correspond aux routing keys actuellement émises par le poller Java (`shipment.` suivi du type d'événement en minuscules). Les consommateurs doivent être idempotents avec `eventId`. Aucun message de test métier n'est publié par ces commandes. L'import est idempotent et peut être relancé après un nouveau démarrage ; il doit être fait sur un volume neuf avant le premier message métier.

Sur le PC d'Amine, le broker est passé à l'état `healthy`. Une demande créée dans Shipment sous le profil H2 local a produit un événement via le poller ; `notification.events` et `tracking.events` ont reçu chacune un message. Les deux messages de test ont ensuite été retirés, et les files sont revenues à zéro message prêt.

Pour arrêter le broker sans effacer ses données :

```powershell
docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml down
```
