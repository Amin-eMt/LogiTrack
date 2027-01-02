# Test métier local de bout en bout

Le test utilise YARP, Keycloak, Fleet, Shipment, Tracking, SignalR et Notification.
Il crée des comptes et des données métier fictifs. Utiliser uniquement une instance
locale isolée avec des bases de test. Une URL locale peut aussi pointer vers une
base distante via le serveur, vérifier la configuration avant de lancer le test.

## Préparation

1. Démarrer les services locaux selon le README. Pour la stack Docker Java et les
   services .NET, le script `scripts/Start-LocalApp.ps1 -DockerJava` nécessite
   la configuration locale Keycloak et les secrets ignorés par Git.
2. Installer les dépendances Angular avec `npm ci` dans `frontend/web-angular`.
   Node.js est utilisé pour le client SignalR.
3. Vérifier que le realm `logitrack` possède les rôles `client`, `carrier` ou
   `transporteur` selon la configuration Java, et `admin`. Le client
   `logitrack-registration` et les comptes de service doivent être configurés.
4. Préparer les variables d’environnement suivantes dans le terminal de test.

| Variable | Utilisation |
|---|---|
| `SMOKE_KEYCLOAK_ADMIN_USER` | Administrateur du realm master local |
| `SMOKE_KEYCLOAK_ADMIN_PASSWORD` | Mot de passe de cet administrateur |
| `DEMO_SHIPMENT_SECRET` | Secret du client de service Shipment |
| `LOGITRACK_GATEWAY_URL` | Facultatif, défaut `http://127.0.0.1:5000` |
| `LOGITRACK_KEYCLOAK_URL` | Facultatif, défaut `http://127.0.0.1:8180` |
| `LOGITRACK_FLEET_VERIFY_URL` | Facultatif, défaut `http://127.0.0.1:18081` |

Ne pas enregistrer les secrets dans Git ou dans l’historique du terminal.
Pour un terminal PowerShell dédié, on peut saisir le mot de passe sans affichage
et lire le secret Shipment du fichier local ignoré.

```powershell
$env:SMOKE_KEYCLOAK_ADMIN_USER = 'admin'
$password = Read-Host 'Mot de passe admin Keycloak local' -AsSecureString
$env:SMOKE_KEYCLOAK_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', $password).Password
$clients = Get-Content infrastructure/keycloak/java-services.local.json -Raw | ConvertFrom-Json
$env:DEMO_SHIPMENT_SECRET = $clients.ShipmentServiceClientSecret
try {
    python scripts/devops/smoke-business-e2e.py --allow-local-writes
} finally {
    Remove-Item Env:SMOKE_KEYCLOAK_ADMIN_PASSWORD, Env:DEMO_SHIPMENT_SECRET, Env:SMOKE_KEYCLOAK_ADMIN_USER -ErrorAction SilentlyContinue
    $password = $null
    $clients = $null
}
```

Le test accepte uniquement des URL HTTP de boucle locale et refuse les redirections.
Il crée un client OIDC temporaire avec accès par mot de passe et un utilisateur
administrateur fictif, puis tente de les supprimer en fin de test. Les comptes
client et transporteur, les dossiers et les données métier fictives restent dans
les bases de test. Ne pas utiliser un environnement partagé ou de production.

## Résultat attendu

Le test vérifie les statuts d’inscription, l’approbation administrateur, le profil
Fleet, l’identité du transporteur, la demande, l’offre, l’acceptation, la
réservation active, le démarrage, la position reçue par SignalR et la notification
`ShipmentAssigned` de cette expédition. Il se termine avec le code 0 et
`Parcours complet réussi` en cas de succès. Une erreur donne un code non nul.

Le test couvre le parcours nominal via API. Les tests d’autorisation négatifs
et les interfaces Angular et Flutter restent à vérifier séparément.
