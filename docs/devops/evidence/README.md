# Preuves DevOps — 2 janvier 2027

## Validation locale

Le smoke test a été exécuté sur une pile isolée à partir du commit `acd3350` de la [PR #30](https://github.com/Amin-eMt/LogiTrack/pull/30). Il s’est terminé avec le code 0. Les onze étapes couvrent l’inscription, l’approbation, Fleet, la demande, l’offre, la réservation, la mission, le GPS, SignalR et la notification.

- [Résultats métier](e2e-result.json)
- [Résultats de santé](health-result.json) — cinq routes HTTP 200
- [Capture du tableau de résultats local](e2e-health.png)
- [Tableau HTML local](index.html)

Pour reproduire avec la pile de démonstration configurée, suivre [le guide de smoke test](../smoke-test.md), puis lancer `python scripts/devops/smoke-business-e2e.py --allow-local-writes` et `python scripts/devops/check-health.py`. Le test métier crée des données dans l’environnement local.

## Intégration continue

- [Capture Azure, exécution 15](azure-run15.png) — Java Fleet, Shipment, .NET, Angular et Docker réussis. Un avertissement NodeTool/Node 20 reste à traiter.
- [Capture GitHub PR #30](github-pr30.png) — huit contrôles réussis, aucun conflit détecté au moment de la capture. La PR a ensuite été fusionnée dans `develop`.

Les captures représentent les résultats observés à cette date. Le test métier vérifie les échanges entre services et ne remplace pas une validation manuelle des interfaces Angular et Flutter.

## Versions lisibles pour le rapport

Les vues suivantes sont des recadrages des interfaces réelles, capturées après la fusion de la PR #30. Les captures historiques ci-dessus restent disponibles.

- GitHub : [en-tête de la PR fusionnée](github-pr30-merged-header.png) et [contrôles](github-pr30-checks.png).
- Azure : [titre de l’exécution](azure-run15-titre.png), [résultat des tests](azure-run15-tests.png) et [jobs](azure-run15-jobs.png). Voir aussi [l’exécution 15](https://dev.azure.com/MarouaneBouchemakhete/LogiTrack/_build/results?buildId=15&view=results).
- [Visualisation E2E en 2400 × 1540 pixels](e2e-resultats-2400px.png) — générée à partir des deux fichiers JSON de résultats. Elle présente les mesures enregistrées et ne constitue pas une capture de l’interface.

Les recadrages évitent les éléments du navigateur et permettent d’afficher les détails à leur taille native. Pour le rapport, insérer les vues séparément ou ouvrir les PNG directement dans GitHub.
