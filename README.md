# LogiTrack

Projet académique PFA réalisé en binôme par Mohamed Amine et Marouane autour de la logistique routière de marchandises.

## État du dépôt

Cette première structure prépare le travail partagé. Aucun service ni fonctionnalité métier n'est encore implémenté. L'architecture ci-dessous reprend les propositions de `AGENTS.md` et reste à valider ensemble.

## Structure proposée

```text
backend/
  java/
    identity-fleet-service/
    shipment-service/
  dotnet/
    tracking-delivery-service/
    notification-service/
    gateway/
frontend/
  web-angular/
  mobile-flutter/
infrastructure/
  docker/
  keycloak/
  database/
contracts/
  openapi/
  events/
docs/
  uml/
  architecture/
```

Les dossiers sont des emplacements de départ, pas une décision définitive sur les services ou leur périmètre. Les applications seront initialisées progressivement après validation de l'équipe.

## Environnement de départ

Constats faits sur le PC d'Amine le 11 décembre 2026 :

- Git 2.56.0, .NET SDK 10.0.403, Node.js 22.20.0 et npm 10.9.3 sont disponibles.
- Java 25 LTS est présent, ainsi que Java 23 et 26. La commande Java par défaut passe par un lanceur Oracle qui ne répond pas; vérifier `JAVA_HOME` avant les projets Java.
- Maven n'est pas dans le `PATH`. Les projets Java pourront utiliser le Maven Wrapper afin d'éviter une installation globale.
- Flutter et Docker Compose 5.2.0 sont présents. `flutter doctor` n'a pas encore abouti et le démarrage du moteur Docker n'a pas été vérifié.

Choix de départ proposés, à confirmer avec les deux développeurs avant l'initialisation des applications : .NET 10, Node.js 22 LTS, JDK 21 ou 25 LTS selon la compatibilité retenue, et Flutter stable. Les versions exactes des frameworks et des images Docker seront fixées à l'étape correspondante.

## Travailler à deux avec GitHub

Le dépôt partagé est [`Amin-eMt/LogiTrack`](https://github.com/Amin-eMt/LogiTrack). Chacun travaille sur sa propre copie locale, sur son propre PC, puis échange ses changements avec GitHub.

Flux proposé : `main` pour les versions stables, `develop` pour l'intégration et une branche courte `feature/...` ou `fix/...` par changement. Ouvrir une pull request vers `develop` et demander une revue à l'autre développeur. Ne jamais committer de secrets, fichiers `.env`, identifiants ou sorties de compilation.

Après publication du premier commit de base, Marouane pourra cloner le dépôt avec :

```powershell
git clone https://github.com/Amin-eMt/LogiTrack.git
cd LogiTrack
git switch develop
```

Le dépôt GitHub ne présentait pas de branche lors de sa vérification initiale. Il faudra publier la base initiale avant que Marouane puisse cloner le projet préparé.

## Démarrage

Les services et infrastructures ne sont pas encore initialisés. Les commandes de démarrage seront ajoutées avec chaque composant, après validation des versions et de la configuration commune.
