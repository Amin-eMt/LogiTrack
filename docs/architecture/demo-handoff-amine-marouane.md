# Passation LogiTrack — Amine et Marouane

État mis à jour le 27 décembre 2026. Ce document décrit le dépôt après la fusion de la PR #24 dans `develop` et les validations locales rejouées sur le poste d'Amine.

## État GitHub et local

- La [PR #24](https://github.com/Amin-eMt/LogiTrack/pull/24) a été fusionnée dans `develop` au commit `4d9b666`.
- GitHub a validé les deux contrôles présents sur cette PR : build .NET et build Angular.
- Le smoke complet via Keycloak, les services Java, YARP, Tracking, RabbitMQ et Notifications a été rejoué et réussi (détails ci-dessous).
- Le dossier local d'Amine est synchronisé sur `develop` et `origin/develop` au commit `4d9b666`.
- La PR #22 de Marouane est ouverte; son workflow .NET et Angular est réussi. Elle contient les dernières corrections Java et doit être relue avant fusion.
- La PR #25 de documentation est ouverte et son workflow .NET/Angular est réussi. La PR #26 corrige un test Java dupliqué; ses deux contrôles CI sont réussis, mais elle n'est pas fusionnée.
- La PR #23 est un brouillon distinct vers `main`. Ne pas la fusionner comme doublon de la PR #24; décider ensemble de la fermer ou de la remplacer.
- Les anciennes PR peuvent contenir des commits déjà intégrés par #24. Vérifier leur état sur GitHub avant toute fusion ou fermeture.

## Périmètre présent dans `develop`

- Java Identity & Fleet et Shipment : profils transporteur, ressources, demandes, offres, affectation et réservation Fleet avec contrôle d'accès.
- YARP : routes vers Java et .NET protégées par Keycloak et audiences dédiées.
- Tracking & Delivery .NET : démarrage de mission après vérification de l'affectation, dernière position GPS, diffusion SignalR autorisée, incidents et QR à durée limitée et à usage unique.
- Notifications .NET : API privée et consommation de `ShipmentAssigned` depuis RabbitMQ avec déduplication par `eventId`.
- Interfaces Angular et Flutter, scripts locaux et rapport PFA : présents dans le dépôt. Les parcours ne sont pas tous couverts par la CI.

## Validations rejouées le 27 décembre 2026

- Java Identity & Fleet : `mvnw -o -DforkCount=0 verify`, 21 tests réussis.
- Java Shipment : `mvnw -o -DforkCount=0 verify`, 26 tests réussis après retrait d'un test dupliqué dans la PR #26.
- .NET : build de `LogiTrack.DotNet.slnx` réussi. Les smoke tests GPS/autorisation, QR à usage unique, magasin Notifications et consommateur RabbitMQ sont réussis.
- Angular : build réussi et tests des positions réussis (3/3).
- Flutter : tests réussis (6/6), `flutter analyze` sans problème et APK Android debug compilé.
- Smoke HTTP complet `scripts/smoke-actor-assignment.ps1` : refus métier `403`, Notifications `401` sans jeton, création/acceptation/réservation, démarrage `204`, vérifications GPS `400/403/404/409`, position valide `204`, SignalR reçu par le chauffeur affecté uniquement et notification du chauffeur isolée du compte client. Code de sortie 0.
- Les comptes Keycloak temporaires ont été supprimés par le smoke test et les API lancées pour ce test ont été arrêtées. Keycloak et RabbitMQ Docker restent démarrés. Aucun test n'a utilisé Supabase.

## Limites connues à ne pas présenter comme terminées

- Sessions Tracking, positions GPS, incidents, QR/proofs et notifications sont actuellement stockés en mémoire; un redémarrage les efface.
- La preuve QR enregistre l'expédition, le chauffeur et l'heure, mais pas encore une preuve distincte recueillie auprès du destinataire.
- Les API Incident et Delivery existent, mais les parcours QR/livraison et incident ne sont pas exposés comme écrans complets dans les applications. Réclamations et évaluations des diagrammes validés ne sont pas implémentées.
- Le smoke valide le parcours de démonstration local avec Keycloak, RabbitMQ, Java/H2 et les API .NET; il ne valide pas une configuration intégrée à Supabase ni un suivi GPS continu sur appareil réel.
- La CI de la PR #24 ne lance que les builds .NET et Angular. Les tests Maven et Flutter doivent rester vérifiables dans leurs environnements respectifs.
- Les contrats d'événements Tracking et leur retour vers Shipment restent à harmoniser avant de figer le cycle de vie complet.

## Reprise sur le PC de Marouane

```powershell
git fetch origin
git switch develop
git pull --ff-only origin develop
```

Les deux développeurs gardent chacun leur propre copie locale. Pour un nouveau changement, créer une branche `feature/...` ou `fix/...` depuis `develop`, puis ouvrir une PR vers `develop` et demander une revue à l'autre développeur. Ne pas utiliser `main` comme branche d'intégration.

Les secrets restent locaux et ignorés par Git. Ne pas partager `.env`, mots de passe, jetons ou certificats dans une PR.

## Suite conseillée

1. Revoir et fusionner les PR #22, #25 et #26 selon les règles de l'équipe; aucune n'est fusionnée par cette passation.
2. Décider ensemble de la forme de la preuve du destinataire avant de modifier le contrat Delivery.
3. Planifier la persistance des données .NET dans les schémas isolés, sans accès direct aux tables des services Java.
4. Ajouter les builds/tests Java et Flutter au workflow CI si les versions et dépendances sont disponibles pour GitHub Actions.
5. Implémenter les écrans Delivery/Incident et les cas Réclamation/Évaluation si le périmètre de soutenance les conserve.
6. Actualiser le rapport de soutenance avec les fonctionnalités réellement vérifiées et leurs limites.
