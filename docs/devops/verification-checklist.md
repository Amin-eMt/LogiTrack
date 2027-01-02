# Suivi DevOps du PFA LogiTrack

| Rubrique | Preuve disponible | Reste à valider |
|---|---|---|
| Git / GitHub | Dépôt partagé, branches et PR ; [PR #29](https://github.com/Amin-eMt/LogiTrack/pull/29) fusionnée dans `develop` | Revue de la PR de suivi |
| Planification | Tableau [Trello LogiTrack DevOps](https://trello.com/b/A0AxusMj/logitrack-devops) | Reporter les résultats finaux après revue |
| Documentation | [Page Azure Pipelines dans Confluence](https://marouanebouch01.atlassian.net/wiki/spaces/LogiTrack/pages/3964929/DevOps+Azure+Pipelines) | Ajouter les preuves de la dernière exécution si souhaité |
| Docker | Dockerfiles et Compose utilisés pour la stack locale | Vérifier les permissions RabbitMQ sur une installation neuve |
| Pipeline | [Exécution Azure 11](https://dev.azure.com/MarouaneBouchemakhete/e30c95a2-2c08-4601-b8ce-1eb7872ecb1a/_build/results?buildId=11), réussie sur la branche DevOps | Vérifier la nouvelle exécution après toute modification de la PR |
| Surveillance | [Contrôles de santé locaux](health-monitoring.md) avec latence et code de sortie | Alertes et métriques centralisées non configurées |
| Intégration | [Résultats locaux](local-e2e-verification.md) et [guide du test](smoke-test.md) | Rejouer sur la version commune après revue |

## Démonstration conseillée

1. Montrer les branches et la PR sur GitHub, puis le tableau Trello.
2. Ouvrir la documentation Confluence et le résultat du pipeline Azure.
3. Démarrer la stack locale configurée et exécuter le contrôle de santé.
4. Lancer le test métier dans un environnement de test isolé et montrer son code de sortie.
5. Présenter les résultats Maven et les limites de la surveillance locale.

Les liens et résultats distants correspondent à la dernière vérification connue.
La validation de la PR de suivi reste à effectuer. Aucun déploiement
cloud ni infrastructure Terraform n’est attesté par ce document.
