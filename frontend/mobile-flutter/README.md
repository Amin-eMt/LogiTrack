# LogiTrack

Voir le [guide de démarrage et de connexion](../../docs/architecture/keycloak-frontend-login.md).

## Espace transporteur

Après connexion Keycloak, le transporteur peut saisir l’identifiant d’une
expédition affectée et démarrer sa mission. Le bouton **Envoyer ma position**
demande l’autorisation Android et transmet une position au premier plan sur
action de l’utilisateur. Une saisie manuelle reste disponible pour les essais.
Quitter l’affichage d’une mission arrête l’envoi depuis cet écran sans modifier
son statut sur le serveur. L’onglet Notifications affiche les pages de messages
et permet de les marquer comme lus.

Les routes utilisées sont `POST /api/tracking/{shipmentId}/start`,
`POST /api/tracking/{shipmentId}/positions` et `GET /api/notifications`.
Leur fonctionnement dépend de la branche .NET intégrée et de la configuration
Keycloak commune. Tracking doit autoriser le rôle `carrier` et vérifier que le
`sub` correspond au conducteur affecté. La liste des missions, le suivi en
arrière-plan et la livraison restent à intégrer. Aucun suivi automatique en
arrière-plan n’est activé.

Depuis ce dossier, lancer `flutter pub get`, `flutter analyze` et `flutter test`.
Pour démarrer sur Android, suivre les instructions de connexion du guide lié
ci-dessus. Ne pas publier de jetons ou de secrets.

## Essai sur Android en local

Avec un appareil ou un émulateur connecté, vérifier `adb devices`, puis lancer
`adb reverse tcp:8180 tcp:8180` et `adb reverse tcp:5000 tcp:5000`. Keycloak et
la passerelle doivent écouter sur ces ports sur le PC. Depuis ce dossier,
lancer `flutter run`. Les adresses par défaut utilisent `localhost` via ces
redirections. Pour une autre installation, fournir `KEYCLOAK_ISSUER` et
`GATEWAY_URL` avec `--dart-define` et utiliser HTTPS hors développement local.

Se connecter avec un compte transporteur et saisir l’UUID d’une expédition qui
lui est affectée. Démarrer la mission, autoriser la localisation, puis appuyer
sur **Envoyer ma position**. Un refus d’accès doit être vérifié côté serveur.
Le démarrage et l’envoi GPS exigent les endpoints Tracking correspondants et
leur intégration à la passerelle.

Pour vérifier la compilation Android, lancer `flutter build apk --debug`.
Cette commande nécessite un SDK Android et l’accès aux dépôts de dépendances
Gradle. Les tests Dart seuls ne vérifient pas le code Kotlin ni le GPS réel.
