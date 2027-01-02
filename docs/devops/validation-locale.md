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

## Nouvelle validation du 1er janvier 2027

Version intégrée localement dans la branche DevOps au commit `4ea1733`,
avec les changements du commit `b91a2ce`.

- Construction Docker des six images réussie.
- Démarrage de la pile de santé réussi.
- Premier contrôle Fleet et Shipment en HTTP 502 pendant le démarrage de Spring Boot.
- Deuxième contrôle des cinq routes en HTTP 200.
- Arrêt de la pile de santé effectué après le contrôle.
- Syntaxe YAML Azure et configuration Compose vérifiées localement.

Cette validation ne couvre pas le parcours métier complet. Une exécution
Azure Pipelines reste à réaliser sur le dépôt connecté.

## Vérification des tâches Validate du pipeline

Le 1er janvier 2027, les commandes ont été exécutées dans des conteneurs
temporaires avec les versions utilisées par le pipeline.

| Contrôle | Résultat |
|---|---|
| Maven 3.9.9 / Java 21, `verify` Fleet et Shipment | Succès pour les deux services |
| .NET 10, build Release | Succès, 0 erreur et 0 avertissement |
| .NET, `notification-store-smoke` | Succès |
| Node 22.20.0, `npm ci` et `npm run build` | Succès |
| Angular, `npm run test:positions` | 3 tests réussis |

Les tests Java ont utilisé le profil local et OAuth2 désactivé, comme dans
le pipeline. La validation des jetons et le parcours métier complet demandent
une démonstration séparée avec Keycloak et les services associés.
Le cache Maven natif du poste ne contenait pas toutes les dépendances et
la restauration NuGet native était bloquée par le réseau du poste. Les
conteneurs temporaires ont permis de vérifier les commandes avec leurs
dépendances. L’exécution sur un agent Azure reste à confirmer.
