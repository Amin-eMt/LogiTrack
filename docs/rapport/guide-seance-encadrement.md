# Séance d'encadrement LogiTrack — déroulé court

## Ce qu'il faut montrer

1. Ouvrir l'aperçu compilé de `docs/rapport/rapport-pfa-logitrack.tex` dans l'éditeur : il contient la page de garde corrigée, la capture d'accueil et les diagrammes validés. Garder `docs/rapport/fiche-encadrement.pdf` pour le résumé oral de trois pages. L'ancien `rapport-pfa-logitrack-apercu.pdf` ne contient pas encore les nouvelles figures.
2. Depuis la racine du dépôt, lancer `./scripts/Start-LocalApp.ps1` si les cinq API ne tournent pas déjà. Keycloak et RabbitMQ doivent être démarrés avec leurs commandes Docker décrites dans leurs README. Le script utilise les fichiers locaux ignorés par Git.
3. Dans `frontend/web-angular`, exécuter `npm start`, puis ouvrir `http://localhost:4200/`. Naviguer dans les écrans de l'application : Demandes et offres, Suivi de mission, Notifications.
4. Se connecter via Keycloak. Le compte local `amine` a le rôle client ; `demo-transporteur` et `demo-chauffeur` sont des comptes de démonstration locaux. Leurs mots de passe sont dans `infrastructure/keycloak/demo-users.local.json`, à ouvrir uniquement en privé. Après un redémarrage des services H2, rejouer `./scripts/Prepare-LocalDemoUsers.ps1` pour réinsérer la flotte temporaire.
5. Montrer les preuves dans `docs/architecture/demo-integration-check.md` : tests Java, contrôles de rôle, GPS, SignalR et notification via RabbitMQ. Pour la notification, `scripts/smoke-protected-notification.ps1 -Offline` reconstruit et démarre temporairement les services Java, Notification et RabbitMQ ; il exige que les ports de ces services soient libres. Ne pas le lancer en parallèle de `Start-LocalApp.ps1`.
6. Conclure par les tâches restantes : revues et fusions des PR, essai Angular authentifié complet, persistance, livraison QR, captures et diagrammes du rapport.

## Avant d'entrer en séance

- Vérifier l'orthographe des deux noms et renseigner établissement, encadrant et année universitaire dans la fiche et le rapport.
- Ouvrir le PDF et la page Angular avant l'arrivée de l'encadrant. La page web utilise l'URL `http://localhost:4200/` ; Keycloak et YARP utilisent respectivement `http://localhost:8180/` et `http://localhost:5000/` dans la configuration locale.
- Si le démarrage des services est incertain, conserver le PDF et les résultats de tests datés comme support principal. Une compilation Angular réussie ne prouve pas le fonctionnement navigateur de bout en bout.
- Ne pas afficher de mots de passe, de jetons, de `.env` ni de fichiers `*.local.json` pendant la démonstration.

Depuis la racine du dépôt, dans cet ordre :

```powershell
docker compose --env-file infrastructure/keycloak/.env up -d
docker compose --env-file infrastructure/rabbitmq/.env -f infrastructure/rabbitmq/compose.yml up -d
./scripts/Start-LocalApp.ps1
./scripts/Prepare-LocalDemoUsers.ps1
npm --prefix frontend/web-angular start
```

Les services Java utilisent H2 en mémoire. Si `Start-LocalApp.ps1` indique que les processus tournent déjà, ne pas le relancer. Pour arrêter uniquement les cinq API locales : `./scripts/Start-LocalApp.ps1 -Stop`. Le mot de passe du compte `amine` n'est pas modifié par la préparation de la démo.

## Message oral en 30 secondes

> Nous développons LogiTrack à deux, chacun sur son poste. Marouane a réalisé les services Java pour les demandes, les offres, la flotte et l'affectation. Amine a réalisé la passerelle et les services .NET de suivi GPS et de notification. Nous avons testé localement le parcours protégé jusqu'à l'envoi GPS et, séparément, l'événement d'affectation jusqu'à la notification du chauffeur. L'application web possède maintenant les écrans métier reliés aux API ; il reste à valider le parcours complet depuis ces écrans, puis la persistance et la livraison avec preuve.

## Vérification rapide avant présentation

Depuis la racine du dépôt :

```powershell
npm --prefix frontend/web-angular run build
git status --short
```

Le premier résultat attendu est une compilation Angular sans erreur. Le second permet de voir les changements locaux de la branche de démonstration avant toute synchronisation Git.
