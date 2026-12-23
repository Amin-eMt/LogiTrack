# Rapport PFA LogiTrack — travail du binôme

Le fichier `rapport-pfa-logitrack.tex` est le rapport commun de Moutia Mohamed Amine et Bouchemakhete Marounae, en 5e année à l'EMSI. Il présente les services Java, les composants .NET et le parcours d'intégration. La capture d'accueil et les neuf diagrammes de conception validés par le binôme sont conservés dans `images/`. Les passages entre crochets demandent encore des données ou une revue. Le `.tex` reste la source du rapport académique.

Le fichier `rapport-pfa-logitrack-apercu.pdf` a été généré **avant** l'ajout des figures et la correction de la page de garde. Pour voir le rapport à jour, utiliser l'aperçu du document LaTeX ouvert dans l'éditeur. Le fichier HTML d'aperçu est également antérieur aux dernières modifications.

Pour la séance d'encadrement, `fiche-encadrement.pdf` est un rapport d'avancement de trois pages prêt à présenter. Sa source éditable est `fiche-encadrement.html`. Le déroulé pratique figure dans `guide-seance-encadrement.md`. Les nouveaux écrans Angular doivent recevoir des captures après un essai authentifié ; l'ancienne capture du tableau d'avancement n'est plus utilisée.

## À compléter ensemble

1. Vérifier l'orthographe des deux noms, puis compléter l'établissement, l'encadrant et l'année universitaire.
2. Contexte réel du projet, étude de l'existant étayée et planning avec dates réelles.
3. Revue par Marouane des sections Identity & Fleet, Shipment, réservations, migrations et événements ; revue par Amine des sections YARP, Tracking, Notification et GPS.
4. Diagramme de composants et modèle relationnel exact ; captures des interfaces authentifiées réellement fonctionnelles et leurs légendes. Les diagrammes fournis montrent la conception validée, tandis que le texte précise les écarts avec le code actuel.
5. Résultats d'intégration après fusion des branches dans `develop`, puis conclusion définitive et références effectivement consultées.

Compiler le `.tex` deux fois avec `pdflatex` ou dans un éditeur LaTeX doté des paquets nécessaires pour mettre à jour la table des matières. Sur le poste actuel, Tectonic n'a pas pu récupérer son bundle ; le PDF d'aperçu est produit par `python scripts/Build-ReportPreview.py`, puis imprimé depuis le HTML avec Microsoft Edge. Il ne remplace pas la compilation LaTeX finale. Les figures peuvent être ajoutées progressivement dans ce dossier. Toute affirmation sur une fonctionnalité achevée doit correspondre au code et à une vérification reproductible ; les essais d'assemblage locaux sont signalés séparément du code fusionné dans `develop`.
