# Connexion Angular et Flutter

Les clients publics `logitrack-web` et `logitrack-mobile` sont déclarés dans [le realm](../../infrastructure/keycloak/logitrack-realm.json). Ils utilisent Authorization Code avec PKCE S256 et ajoutent `logitrack-dotnet-api` à l’audience du jeton d’accès.

| Application | Retour de connexion |
| --- | --- |
| Angular | `http://localhost:4200/auth/callback` |
| Flutter Android | `com.logitrack.mobile:/oauth2redirect` |

## Démarrage local

1. Démarrer Keycloak selon [son guide](../../infrastructure/keycloak/README.md). Créer un utilisateur dans le realm `logitrack` depuis la console d’administration.
2. Démarrer YARP avec `dotnet run --project backend/dotnet/gateway/Gateway.csproj --launch-profile http`.
3. Dans `frontend/web-angular`, lancer `npm ci` puis `npm start`. Ouvrir http://localhost:4200.
4. Pour Android, connecter un appareil ou un émulateur et lancer `adb reverse tcp:8180 tcp:8180` puis `adb reverse tcp:5000 tcp:5000`. Dans `frontend/mobile-flutter`, lancer `flutter pub get` puis `flutter run`.

Les écrans permettent de se connecter et de vérifier la passerelle. Flutter conserve les jetons en mémoire pendant la session. Les adresses HTTP sont destinées au développement local. Configurer HTTPS et les adresses publiques avant un déploiement.

Keycloak ignore l’import d’un realm existant. Si les clients manquent sur un autre PC, les créer dans la console à partir de la configuration du realm.
