# Validation locale DevOps

La construction des six images a réussi avec Docker Desktop 29.9.2.
La pile de contrôle utilise les deux fichiers Compose ci-dessous.

```powershell
docker compose -f docker-compose.devops.yml build
docker compose -f docker-compose.devops.yml -f docker-compose.health.yml up -d --no-build
python scripts/monitor-health.py --gateway http://127.0.0.1:15000
docker compose -f docker-compose.devops.yml -f docker-compose.health.yml down
```

Après démarrage de Spring Boot, les cinq contrôles ont répondu HTTP 200.

| Route | Résultat |
|---|---|
| /health | 200 healthy |
| /health/identity-fleet | 200 up |
| /health/shipment | 200 up |
| /health/tracking | 200 healthy |
| /health/notifications | 200 healthy |

Le premier essai a révélé une destination Fleet incorrecte dans le conteneur
Gateway. Le démarrage direct de dotnet préserve les variables d’environnement
contenant le nom identity-fleet. Les images .NET ont été reconstruites et
les cinq contrôles ont ensuite réussi.

Cette pile vérifie les routes de santé. Le parcours métier avec Keycloak,
RabbitMQ, les réservations et SignalR demande la pile de démonstration complète.
Le pipeline Azure contient les étapes de construction et de contrôle de santé.
Son exécution sur Azure reste à valider après publication de la branche.
