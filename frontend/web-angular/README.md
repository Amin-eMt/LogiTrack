# LogiTrack

Voir le [guide de démarrage et de connexion](../../docs/architecture/keycloak-frontend-login.md).

## Espaces web

Le portail reprend le menu latéral, les couleurs et les cartes du rapport
LogiTrack. Les demandes et offres permettent la création, la comparaison et
l’acceptation. La flotte propose la consultation, l’ajout et le changement de
disponibilité des ressources du transporteur. Les administrateurs peuvent
créer les profils applicatifs liés aux comptes Keycloak existants et enregistrer
un transporteur.

Le suivi consulte la dernière position par identifiant. Le lien OpenStreetMap
ouvre les coordonnées dans un site externe uniquement après un clic.
Les notifications utilisent la pagination du service .NET et permettent
le marquage comme lu.

Le démarrage standard passe par YARP. Les routes Fleet et Shipment doivent
être exposées par la version intégrée de la passerelle, avec les audiences
Keycloak correspondantes. Le profil `java-local` utilise le proxy de
démonstration vers Java.

## Suivi en direct

Après consultation autorisée d’une position, le bouton « Activer le direct »
ouvre `/hubs/tracking` via YARP avec le jeton Keycloak. La connexion se
reconnecte automatiquement et s’arrête en quittant l’écran. Le client attend
`PositionUpdated` avec `shipmentId`, `latitude`, `longitude` et
`measuredAtUtc`. Il ignore les positions anciennes ou d’une autre expédition.

Le hub présent dans la branche locale de référence ne publie pas encore ces
messages. Avec Amine, vérifier le format réel, le routage YARP et la diffusion
serveur aux seuls participants autorisés avant de valider le direct. Le filtrage
Angular ne remplace pas l’autorisation côté serveur.

Depuis ce dossier, exécuter `npm run build` pour vérifier la compilation.
Exécuter `npm run test:positions` pour vérifier les coordonnées et leur ordre.

## Demandes et offres avec les services Java locaux

Installer les dépendances avec `npm ci` dans ce dossier. Depuis la racine
du dépôt, lancer `python scripts/angular-java-demo.py` avec Docker Desktop,
Python 3, Node.js, Git Bash, jq et openssl disponibles. Le script prépare
un environnement temporaire avec Keycloak, Fleet et Shipment. Lancer
[Angular](http://localhost:4200/) une fois la compilation terminée.

1. Se connecter avec `carrier-demo-001` et enregistrer son unique véhicule
   dans **Flotte** si le script ne l’a pas déjà créé.
2. Utiliser `client-demo-001` pour publier une demande, puis revenir au
   transporteur pour envoyer une offre.
3. Revenir au compte client et accepter l’offre. Java récupère et réserve
   automatiquement le véhicule du transporteur. Aucun numéro de plaque
   n’est saisi par le client.

Le mot de passe local des deux comptes se trouve dans `.env.demo` sous
`DEMO_USER_PASSWORD`. Les données de la démo sont temporaires.
Arrêter avec Ctrl+C. Le profil `java-local` utilise le proxy Angular vers
Shipment et le realm de démo sur le port 8080. Le démarrage standard
conserve YARP sur le port 5000 et Keycloak sur le port 8180.
