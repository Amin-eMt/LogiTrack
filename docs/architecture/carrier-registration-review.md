# Inscription et validation des transporteurs

## Contrat

POST /api/registrations accepte application/json pour CLIENT. Champs nom,
prenom, email, password (8 à 128 caractères), type. Le serveur refuse les champs
inconnus et attribue le rôle. Réponse 201 :
`{"role":"CLIENT","status":"ACTIVE","registrationId":null}`.

Pour TRANSPORTEUR, envoyer multipart/form-data avec une partie `registration`
de type application/json contenant les mêmes champs, plus immatriculation
(maximum 20 caractères) et capaciteKg (entier positif). La partie `document`
contient un PDF, JPEG ou PNG de 5 Mio maximum. Réponse 202 :
`{"role":"TRANSPORTEUR","status":"PENDING","registrationId":"<uuid>"}`.
Le compte Keycloak reste désactivé jusqu’à approbation. Le profil Fleet, le
véhicule et le chauffeur utilisent le même sujet Keycloak.

## Administration

Toutes les routes exigent un JWT avec audience logitrack-identity-fleet-api
et rôle realm admin ou administrateur. YARP et Java vérifient ces conditions.

- GET /api/admin/carrier-registrations?page=0&size=20 renvoie une page Spring
  de résumés id, email, status et createdAt. Taille maximale 100.
- GET /api/admin/carrier-registrations/{id}/document renvoie le document
  en téléchargement avec Cache-Control no-store.
- POST /api/admin/carrier-registrations/{id}/approve active le compte et
  renvoie le résumé APPROVED. Une panne Keycloak laisse APPROVING, réessayable.
- POST /api/admin/carrier-registrations/{id}/reject renvoie REJECTED et conserve
  le compte désactivé. Un dossier APPROVING ne peut plus être refusé.

Erreurs principales 400 validation ou rôle invalide, 401 JWT absent ou invalide
pour l’administration, 403 rôle ou audience insuffisants selon la couche,
404 dossier ou document absent, 409 doublon ou état incompatible, 413 fichier
trop grand, 429 limite locale de requêtes, 503 Keycloak ou chiffrement indisponible.

## Stockage et sécurité

Le schéma identity_fleet conserve uniquement le contenu chiffré AES-GCM avec
nonce aléatoire de 12 octets et tag de 128 bits. Le type déclaré est comparé à la
signature du fichier. Les décisions effacent le contenu du dossier actif.
Les sauvegardes restent soumises à leur politique de rétention. La vérification
de signature ne remplace pas une analyse antimalware. Prévoir cette analyse
et un limiteur partagé à la passerelle avant exposition publique.

## Configuration locale PowerShell

Démarrer Keycloak suivant infrastructure/keycloak/README.md. Pour un nouveau
client local uniquement, depuis la racine :

```powershell
python scripts/configure-registration-local.py --apply
```

Le script demande un administrateur Keycloak et crée le client confidentiel
logitrack-registration avec les droits realm-management manage-users et
view-realm. Il écrit .env.registration, ignoré par Git. Si le client existe déjà,
le script s’arrête sans changer son secret. Utiliser alors la configuration
locale existante. Le realm doit contenir les rôles client et carrier.

Charger les variables dans le terminal Java sans les afficher :

```powershell
Get-Content .env.registration | ForEach-Object {
    if ($_ -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
# Fournir REGISTRATION_DOCUMENT_KEY depuis le gestionnaire de secrets.
# Pour une base H2 temporaire neuve uniquement, une clé de session peut être créée :
$env:REGISTRATION_DOCUMENT_KEY = [Convert]::ToBase64String(
    [Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:KEYCLOAK_ENABLED = 'true'
$env:KEYCLOAK_ISSUER_URI = 'http://localhost:8180/realms/logitrack'
$env:KEYCLOAK_JWK_SET_URI = "$env:KEYCLOAK_ISSUER_URI/protocol/openid-connect/certs"
$env:KEYCLOAK_AUDIENCE = 'logitrack-identity-fleet-api'
mvn -f backend/java/identity-fleet-service package -DskipTests
java -jar backend/java/identity-fleet-service/target/identity-fleet-service-0.0.1-SNAPSHOT.jar
```

Pour une base persistante, conserver la même clé hors de Git et prévoir une
rotation avec migration des documents. La clé Base64 doit contenir 32 octets.
Ne pas régénérer la clé d’une base existante.

Dans un second terminal, depuis la racine :

```powershell
$env:ASPNETCORE_ENVIRONMENT = 'Development'
$env:ASPNETCORE_URLS = 'http://localhost:5000'
dotnet run --no-launch-profile --project backend/dotnet/gateway
```

## Vérification et Flutter

```powershell
mvn -f backend/java/identity-fleet-service -o verify "-Dspring.profiles.active=local" "-Dsecurity.oauth2.enabled=false"
dotnet build backend/dotnet/gateway/Gateway.csproj
```

Le formulaire Flutter actuel envoie du JSON et ne reconnaît que 201.
Pour le transporteur, ajouter un sélecteur de fichier, envoyer les deux parties
multipart avec leur type MIME et traiter 202 comme une inscription en attente.
Le client conserve son envoi JSON et son traitement 201. Le compte transporteur
ne peut pas se connecter avant approbation. Les appels administratifs passent
par YARP avec un jeton admin destiné à Fleet.

Les tests automatisés utilisent H2 et des doubles Keycloak. Un parcours complet
avec un vrai compte Keycloak et un fichier réel reste à vérifier localement.
