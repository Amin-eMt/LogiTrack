# Passation LogiTrack — Amine et Marouane

État mis à jour le 27 décembre 2026. Ce document décrit le dépôt après la fusion de la PR #24 dans `develop`.

## État GitHub et local

- La [PR #24](https://github.com/Amin-eMt/LogiTrack/pull/24) a été fusionnée dans `develop` au commit `4d9b666`.
- GitHub a validé les deux contrôles présents sur cette PR : build .NET et build Angular.
- Amine a confirmé que le parcours de démonstration avec les vrais services est validé. Aucun résultat détaillé supplémentaire n'est déduit de cette confirmation.
- Le dossier local d'Amine est synchronisé sur `develop` et `origin/develop` au commit `4d9b666`.
- La PR #23 est un brouillon distinct vers `main`. Ne pas la fusionner comme doublon de la PR #24; décider ensemble de la fermer ou de la remplacer.
- Les anciennes PR peuvent contenir des commits déjà intégrés par #24. Vérifier leur état sur GitHub avant toute fusion ou fermeture.

## Périmètre présent dans `develop`

- Java Identity & Fleet et Shipment : profils transporteur, ressources, demandes, offres, affectation et réservation Fleet avec contrôle d'accès.
- YARP : routes vers Java et .NET protégées par Keycloak et audiences dédiées.
- Tracking & Delivery .NET : démarrage de mission après vérification de l'affectation, dernière position GPS, diffusion SignalR autorisée, incidents et QR à durée limitée et à usage unique.
- Notifications .NET : API privée et consommation de `ShipmentAssigned` depuis RabbitMQ avec déduplication par `eventId`.
- Interfaces Angular et Flutter, scripts locaux et rapport PFA : présents dans le dépôt. Les parcours ne sont pas tous couverts par la CI.

## Limites connues à ne pas présenter comme terminées

- Sessions Tracking, positions GPS, incidents, QR/proofs et notifications sont actuellement stockés en mémoire; un redémarrage les efface.
- La preuve QR enregistre l'expédition, le chauffeur et l'heure, mais pas encore une preuve distincte recueillie auprès du destinataire.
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

1. Rejouer le smoke complet sur le commit fusionné et archiver les commandes et sorties non sensibles.
2. Décider ensemble de la forme de la preuve du destinataire avant de modifier le contrat Delivery.
3. Planifier la persistance des données .NET dans les schémas isolés, sans accès direct aux tables des services Java.
4. Ajouter les builds/tests Java et Flutter au workflow CI si les versions et dépendances sont disponibles pour GitHub Actions.
5. Actualiser le rapport de soutenance avec les fonctionnalités réellement vérifiées et leurs limites.
