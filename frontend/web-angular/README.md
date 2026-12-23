# LogiTrack

L'application Angular présente les écrans client (demandes et choix d'offre), transporteur (offre), chauffeur (mission et position GPS) et notifications. Toutes les données métier affichées viennent des API via YARP ; aucun jeu de données fictif n'est injecté dans l'interface.

Pour la démo locale, démarrer Keycloak et RabbitMQ selon leurs README, puis exécuter `./scripts/Start-LocalApp.ps1` depuis la racine du dépôt. Dans ce dossier, lancer `npm start` et ouvrir `http://localhost:4200/`. Les comptes de démonstration et la flotte locale peuvent être préparés avec `./scripts/Prepare-LocalDemoUsers.ps1`. Les mots de passe restent uniquement dans `infrastructure/keycloak/demo-users.local.json`, ignoré par Git.

Les contrôles de rôle dans Angular servent à afficher les actions pertinentes. Les services Java et .NET vérifient le jeton et les droits métier. Le parcours authentifié complet depuis le navigateur reste à vérifier avant la soutenance ; mission, dernière position et notifications sont encore stockées en mémoire locale.

Voir aussi le [guide de connexion Keycloak](../../docs/architecture/keycloak-frontend-login.md).
