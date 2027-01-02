# Suivi DevOps du PFA LogiTrack

| Rubrique | État vérifié | Preuve |
|---|---|---|
| Git / GitHub | PR #29 et #30 fusionnées dans `develop` | [#29](https://github.com/Amin-eMt/LogiTrack/pull/29) · [#30](https://github.com/Amin-eMt/LogiTrack/pull/30) |
| Planification | Tableau et documentation disponibles | [Trello](https://trello.com/b/A0AxusMj/logitrack-devops) · [Confluence](https://marouanebouch01.atlassian.net/wiki/spaces/LogiTrack/pages/3964929/DevOps+Azure+Pipelines) |
| Docker | Images et Compose utilisés en local | [Compose DevOps](../../docker-compose.devops.yml) |
| Pipeline | Java, .NET, Angular et Docker validés | [Azure 15](https://dev.azure.com/MarouaneBouchemakhete/LogiTrack/_build/results?buildId=15) |
| Surveillance | Cinq routes de santé et latences vérifiées | [Guide](health-monitoring.md) · [Preuves](evidence/README.md) |
| Intégration | Parcours métier nominal validé sur une pile isolée | [Guide E2E](smoke-test.md) |

## Avant la présentation

1. Préparer la pile de test isolée selon le [guide E2E](smoke-test.md).
2. Vérifier les routes avec `python scripts/devops/check-health.py`.
3. Ouvrir le [compte rendu final](compte-rendu-final.md) et les captures.
4. Présenter les limites de la surveillance locale et les résultats des tests.

Aucun déploiement cloud ni infrastructure Terraform n’est attesté par ce bilan.
