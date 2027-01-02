param(
    [string]$FleetUrl = 'http://localhost:8081'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$keycloakUrl = 'http://localhost:8180'
$issuer = "$keycloakUrl/realms/logitrack"
$realmApi = "$keycloakUrl/admin/realms/logitrack"
$credentialsPath = Join-Path $root 'infrastructure/keycloak/demo-users.local.json'
$envFile = Join-Path $root 'infrastructure/keycloak/.env'

$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'Mot de passe admin Keycloak local absent.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
$adminToken = (Invoke-RestMethod -Method Post -Uri "$keycloakUrl/realms/master/protocol/openid-connect/token" -Body @{
    grant_type = 'password'; client_id = 'admin-cli'; username = 'admin'; password = $adminPassword
}).access_token
$adminHeaders = @{ Authorization = "Bearer $adminToken" }

function Find-User([string]$username) {
    $url = "$realmApi/users?username=$([Uri]::EscapeDataString($username))&exact=true"
    return @(Invoke-RestMethod -Uri $url -Headers $adminHeaders) | Select-Object -First 1
}

function Add-RealmRole([string]$userId, [string]$roleName) {
    $role = Invoke-RestMethod -Uri "$realmApi/roles/$roleName" -Headers $adminHeaders
    $current = @(Invoke-RestMethod -Uri "$realmApi/users/$userId/role-mappings/realm" -Headers $adminHeaders)
    if ($current.name -contains $roleName) { return }
    $body = ConvertTo-Json -Depth 4 -InputObject @(@{ id = $role.id; name = $role.name })
    Invoke-RestMethod -Method Post -Uri "$realmApi/users/$userId/role-mappings/realm" `
        -Headers $adminHeaders -ContentType 'application/json' -Body $body | Out-Null
}

$amine = Find-User 'amine'
if (-not $amine) { throw 'Le compte local amine est introuvable.' }
Add-RealmRole $amine.id 'client'
Write-Output 'Rôle client attribué au compte local amine.'

if (Test-Path -LiteralPath $credentialsPath) {
    $demo = Get-Content -LiteralPath $credentialsPath -Raw | ConvertFrom-Json
} else {
    $demo = [pscustomobject]@{
        carrier = [pscustomobject]@{ username = 'demo-transporteur'; password = [Guid]::NewGuid().ToString('N'); id = '' }
        driver = [pscustomobject]@{ username = 'demo-chauffeur'; password = [Guid]::NewGuid().ToString('N'); id = '' }
        vehiclePlate = 'LOGITRACK-DEMO-1'
    }
}

foreach ($entry in @(
    @{ account = $demo.carrier; role = 'transporteur'; email = 'demo-transporteur@logitrack.local'; firstName = 'Demo'; lastName = 'Transporteur' },
    @{ account = $demo.driver; role = 'chauffeur'; email = 'demo-chauffeur@logitrack.local'; firstName = 'Demo'; lastName = 'Chauffeur' }
)) {
    $account = $entry.account
    $user = Find-User $account.username
    if (-not $user) {
        $body = @{
            username = $account.username; email = $entry.email; enabled = $true; emailVerified = $true
            firstName = $entry.firstName; lastName = $entry.lastName
            credentials = @(@{ type = 'password'; value = $account.password; temporary = $false })
        } | ConvertTo-Json -Depth 5
        Invoke-RestMethod -Method Post -Uri "$realmApi/users" -Headers $adminHeaders `
            -ContentType 'application/json' -Body $body | Out-Null
        $user = Find-User $account.username
    }
    if (-not $user) { throw "Impossible de créer $($account.username)." }
    $account.id = $user.id
    Add-RealmRole $user.id $entry.role
    Write-Output "$($account.username) prêt avec le rôle $($entry.role)."
}

$demo | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $credentialsPath -Encoding utf8
Write-Output 'Identifiants de démonstration enregistrés uniquement dans infrastructure/keycloak/demo-users.local.json (ignoré par Git).'

# Les ressources suivantes sont temporaires : Identity & Fleet utilise H2 dans la démo locale.
$javaClients = Get-Content -LiteralPath (Join-Path $root 'infrastructure/keycloak/java-services.local.json') -Raw | ConvertFrom-Json
$fleetToken = (Invoke-RestMethod -Method Post -Uri "$issuer/protocol/openid-connect/token" -Body @{
    grant_type = 'client_credentials'
    client_id = $javaClients.ShipmentServiceClientId
    client_secret = $javaClients.ShipmentServiceClientSecret
}).access_token
$fleetHeaders = @{ Authorization = "Bearer $fleetToken" }
$fleetApi = "$($FleetUrl.TrimEnd('/'))/api"

function Post-Fleet([string]$path, $body) {
    return Invoke-RestMethod -Method Post -Uri "$fleetApi/$path" -Headers $fleetHeaders `
        -ContentType 'application/json' -Body ($body | ConvertTo-Json -Depth 5)
}

$users = @(Invoke-RestMethod -Uri "$fleetApi/utilisateurs" -Headers $fleetHeaders)
$carrierProfile = $users | Where-Object { $_.keycloakSub -eq $demo.carrier.id } | Select-Object -First 1
if (-not $carrierProfile) {
    $carrierProfile = Post-Fleet 'utilisateurs' @{
        keycloakSub = $demo.carrier.id; email = 'demo-transporteur@logitrack.local'
        nom = 'Transporteur'; prenom = 'Demo'; role = 'TRANSPORTEUR'
    }
}
$driverProfile = $users | Where-Object { $_.keycloakSub -eq $demo.driver.id } | Select-Object -First 1
if (-not $driverProfile) {
    $driverProfile = Post-Fleet 'utilisateurs' @{
        keycloakSub = $demo.driver.id; email = 'demo-chauffeur@logitrack.local'
        nom = 'Chauffeur'; prenom = 'Demo'; role = 'CHAUFFEUR'
    }
}
$carriers = @(Invoke-RestMethod -Uri "$fleetApi/transporteurs" -Headers $fleetHeaders)
$carrier = $carriers | Where-Object { $_.utilisateurId -eq $carrierProfile.id } | Select-Object -First 1
if (-not $carrier) {
    $carrier = Post-Fleet 'transporteurs' @{ utilisateurId = $carrierProfile.id; nomEntreprise = 'LogiTrack Démo' }
}
$drivers = @(Invoke-RestMethod -Uri "$fleetApi/chauffeurs" -Headers $fleetHeaders)
if (-not ($drivers | Where-Object { $_.utilisateurId -eq $driverProfile.id })) {
    Post-Fleet 'chauffeurs' @{ utilisateurId = $driverProfile.id; transporteurId = $carrier.id; permis = 'DEMO' } | Out-Null
}
$vehicles = @(Invoke-RestMethod -Uri "$fleetApi/vehicules" -Headers $fleetHeaders)
if (-not ($vehicles | Where-Object { $_.immatriculation -eq $demo.vehiclePlate })) {
    Post-Fleet 'vehicules' @{
        transporteurId = $carrier.id; immatriculation = $demo.vehiclePlate
        marque = 'Demo'; modele = 'Camion'; capaciteKg = 5000
    } | Out-Null
}
Write-Output "Flotte locale prête : chauffeur $($demo.driver.username), véhicule $($demo.vehiclePlate)."
