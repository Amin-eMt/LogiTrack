param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$Realm = 'logitrack'
)

$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
$localFile = Join-Path $PSScriptRoot 'tracking-service.local.json'
if (-not (Test-Path -LiteralPath $envFile)) { throw 'Missing infrastructure/keycloak/.env' }

$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'KEYCLOAK_ADMIN_PASSWORD is missing from the local .env file.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
if (-not $adminPassword) { throw 'KEYCLOAK_ADMIN_PASSWORD is empty.' }

$adminToken = (Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/master/protocol/openid-connect/token" -Body @{
    grant_type = 'password'
    client_id = 'admin-cli'
    username = 'admin'
    password = $adminPassword
}).access_token
$headers = @{ Authorization = "Bearer $adminToken" }
$api = "$KeycloakUrl/admin/realms/$Realm"

$shipmentApiId = 'logitrack-shipment-api'
$shipmentClients = @(Invoke-RestMethod -Uri "$api/clients?clientId=$shipmentApiId" -Headers $headers)
if (-not ($shipmentClients | Where-Object { $_.clientId -eq $shipmentApiId })) {
    $shipmentApi = @{
        clientId = $shipmentApiId
        protocol = 'openid-connect'
        enabled = $true
        bearerOnly = $true
        standardFlowEnabled = $false
        directAccessGrantsEnabled = $false
    } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "$api/clients" -Headers $headers -ContentType 'application/json' -Body $shipmentApi | Out-Null
}

$roleName = 'tracking-service'
try {
    $role = Invoke-RestMethod -Uri "$api/roles/$roleName" -Headers $headers
} catch {
    if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }
    Invoke-RestMethod -Method Post -Uri "$api/roles" -Headers $headers -ContentType 'application/json' -Body (@{ name = $roleName } | ConvertTo-Json) | Out-Null
    $role = Invoke-RestMethod -Uri "$api/roles/$roleName" -Headers $headers
}

$clientId = 'logitrack-tracking-service'
$clients = @(Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers $headers)
$client = $clients | Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
if (-not $client) {
    $body = @{
        clientId = $clientId
        protocol = 'openid-connect'
        enabled = $true
        publicClient = $false
        serviceAccountsEnabled = $true
        standardFlowEnabled = $false
        directAccessGrantsEnabled = $false
        fullScopeAllowed = $true
    } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "$api/clients" -Headers $headers -ContentType 'application/json' -Body $body | Out-Null
    $clients = @(Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers $headers)
    $client = $clients | Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
}
if (-not $client) { throw 'Keycloak did not create the Tracking client.' }

$serviceAccount = Invoke-RestMethod -Uri "$api/clients/$($client.id)/service-account-user" -Headers $headers
$mappings = Invoke-RestMethod -Uri "$api/users/$($serviceAccount.id)/role-mappings/realm" -Headers $headers
if (-not (@($mappings) | Where-Object { $_.name -eq $roleName })) {
    $roleBody = ConvertTo-Json -InputObject @(@{ id = $role.id; name = $role.name }) -Depth 4
    Invoke-RestMethod -Method Post -Uri "$api/users/$($serviceAccount.id)/role-mappings/realm" -Headers $headers -ContentType 'application/json' -Body $roleBody | Out-Null
}

$mapperName = 'shipment-audience'
$mappers = Invoke-RestMethod -Uri "$api/clients/$($client.id)/protocol-mappers/models" -Headers $headers
if (-not (@($mappers) | Where-Object { $_.name -eq $mapperName })) {
    $mapper = @{
        name = $mapperName
        protocol = 'openid-connect'
        protocolMapper = 'oidc-audience-mapper'
        config = @{
            'included.client.audience' = 'logitrack-shipment-api'
            'access.token.claim' = 'true'
            'id.token.claim' = 'false'
        }
    } | ConvertTo-Json -Depth 5
    Invoke-RestMethod -Method Post -Uri "$api/clients/$($client.id)/protocol-mappers/models" -Headers $headers -ContentType 'application/json' -Body $mapper | Out-Null
}

$secret = (Invoke-RestMethod -Uri "$api/clients/$($client.id)/client-secret" -Headers $headers).value
if (-not $secret) { throw 'Keycloak did not return the client secret.' }
$serviceToken = (Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/$Realm/protocol/openid-connect/token" -Body @{
    grant_type = 'client_credentials'
    client_id = $clientId
    client_secret = $secret
}).access_token
$payload = $serviceToken.Split('.')[1].Replace('-', '+').Replace('_', '/')
$payload = $payload.PadRight($payload.Length + (4 - $payload.Length % 4) % 4, '=')
$claims = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json
if ('logitrack-shipment-api' -notin @($claims.aud) -or $roleName -notin @($claims.realm_access.roles)) {
    throw "Service token verification failed. Audience: $(@($claims.aud) -join ','); realm roles: $(@($claims.realm_access.roles) -join ',')."
}

@{ Shipment__ClientId = $clientId; Shipment__ClientSecret = $secret } |
    ConvertTo-Json | Set-Content -LiteralPath $localFile -Encoding UTF8
Write-Output "Tracking service account ready. Audience and role verified. Local credentials: $localFile"
