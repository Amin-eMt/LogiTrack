# Compte rendu final DevOps — LogiTrack

**Projet PFA** — Marouane et Amine
**Bilan de vérification** — 2 janvier 2027

## Objectif

Mettre en place un flux de travail partagé, rendre les services reproductibles en local et automatiser la validation du code. Les preuves ci-dessous concernent la branche DevOps de la PR #30, commit `acd3350`.

## Travaux réalisés

| Domaine | Réalisation | Preuve |
|---|---|---|
| Git / GitHub | Branches de travail, PR et contrôles automatisés vers `develop` | [PR #30](https://github.com/Amin-eMt/LogiTrack/pull/30) |
| Planification | Suivi des tâches sur Trello et documentation des décisions dans Confluence | [Trello](https://trello.com/b/A0AxusMj/logitrack-devops) · [Confluence](https://marouanebouch01.atlassian.net/wiki/spaces/LogiTrack/pages/3964929/DevOps+Azure+Pipelines) |
| Docker | Images des services et configuration Compose pour la démonstration locale | [Compose DevOps](../../docker-compose.devops.yml) · [Guide de vérification](verification-checklist.md) |
| CI Azure | Validation Java Fleet, Java Shipment, .NET, Angular et construction Docker | [Exécution Azure 15](https://dev.azure.com/MarouaneBouchemakhete/LogiTrack/_build/results?buildId=15) |
| Monitoring | Contrôle local des routes de santé et des temps de réponse, code de sortie en cas d’échec | [Guide de surveillance](health-monitoring.md) |
| Intégration | Test métier local avec Keycloak, YARP, Fleet, Shipment, Tracking, SignalR et Notification | [Guide E2E](smoke-test.md) |

## Résultats vérifiés

- Les huit contrôles GitHub de la PR #30 ont réussi. GitHub ne signalait aucun conflit lors de la vérification.
- Le pipeline Azure a réussi les validations Java, .NET et Angular ainsi que DockerBuild. Un avertissement NodeTool lié à Node.js 20 reste non bloquant.
- Le test métier sur une pile isolée s’est terminé avec le code 0. Les onze étapes couvrent l’inscription, l’approbation, Fleet, la demande, l’offre, l’acceptation et la réservation, le démarrage, le GPS, SignalR et la notification.
- Les cinq routes de santé ont répondu HTTP 200.

Les [captures et résultats détaillés](evidence/README.md) accompagnent ce bilan. Les données du test sont fictives.

## Limites et clôture

La PR #30 a été fusionnée dans `develop` le 2 janvier 2027, au commit `2c7690c`. La synchronisation des copies locales reste à vérifier. Le parcours nominal a été testé via les API et SignalR. Les interfaces Angular et Flutter ainsi que les scénarios négatifs d’autorisation demandent une validation distincte.

La surveillance est locale. Des alertes centralisées, un tableau de bord de production et un déploiement cloud ne sont pas configurés. Aucun déploiement Terraform n’a été réalisé.

## Démonstration

Suivre [le guide E2E](smoke-test.md) pour préparer une pile locale isolée. Puis exécuter

```powershell
python scripts/devops/check-health.py --interval 10 --count 6
python scripts/devops/smoke-business-e2e.py --allow-local-writes
```

Le test métier crée des données. Vérifier la configuration locale et les variables d’environnement avant de le lancer. Ne jamais publier les secrets.

### Présentation au professeur, environ cinq minutes

1. Montrer le tableau Trello et la page Confluence pour expliquer la planification.
2. Ouvrir la PR #30 fusionnée et la capture de l’exécution Azure 15 pour présenter les contrôles CI.
3. Sur la pile locale isolée déjà démarrée, exécuter le contrôle de santé et montrer les réponses HTTP et les latences.
4. Montrer les résultats du test métier et la réception GPS par SignalR. Lancer le test uniquement si la pile de test est configurée.
5. Conclure sur les limites de la surveillance locale et les améliorations possibles.
