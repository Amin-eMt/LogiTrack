param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$Realm = 'logitrack',
    [string]$AdminUsername = 'admin'
)

$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '.env'
if (-not (Test-Path -LiteralPath $envFile)) { throw 'Missing infrastructure/keycloak/.env' }
$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'KEYCLOAK_ADMIN_PASSWORD is missing.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
if (-not $adminPassword) { throw 'KEYCLOAK_ADMIN_PASSWORD is empty.' }

$script:adminToken = $null
$script:adminTokenExpiresAt = [DateTimeOffset]::MinValue
function Get-AdminHeaders {
    if ([DateTimeOffset]::UtcNow.AddSeconds(15) -ge $script:adminTokenExpiresAt) {
        $response = Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/master/protocol/openid-connect/token" -Body @{
            grant_type = 'password'
            client_id = 'admin-cli'
            username = $AdminUsername
            password = $adminPassword
        }
        $script:adminToken = $response.access_token
        $script:adminTokenExpiresAt = [DateTimeOffset]::UtcNow.AddSeconds([int]$response.expires_in)
    }
    return @{ Authorization = "Bearer $script:adminToken" }
}
$api = "$KeycloakUrl/admin/realms/$Realm"
Invoke-RestMethod -Uri $api -Headers (Get-AdminHeaders) | Out-Null

function Ensure-Role([string]$name) {
    try { return Invoke-RestMethod -Uri "$api/roles/$name" -Headers (Get-AdminHeaders) }
    catch {
        if (-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404) { throw }
        Invoke-RestMethod -Method Post -Uri "$api/roles" -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body (@{ name = $name } | ConvertTo-Json) | Out-Null
        return Invoke-RestMethod -Uri "$api/roles/$name" -Headers (Get-AdminHeaders)
    }
}

function Ensure-Client([string]$clientId, [bool]$bearerOnly, [bool]$serviceAccount) {
    $clients = Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers (Get-AdminHeaders)
    $client = $clients |
        Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
    if (-not $client) {
        $body = @{
            clientId = $clientId
            protocol = 'openid-connect'
            enabled = $true
            bearerOnly = $bearerOnly
            publicClient = $false
            serviceAccountsEnabled = $serviceAccount
            standardFlowEnabled = $false
            directAccessGrantsEnabled = $false
            fullScopeAllowed = $true
        } | ConvertTo-Json
        Invoke-RestMethod -Method Post -Uri "$api/clients" -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body $body | Out-Null
        $clients = Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers (Get-AdminHeaders)
        $client = $clients |
            Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
    }
    if (-not $client) { throw "Client $clientId was not created." }
    if ($serviceAccount -and -not $client.serviceAccountsEnabled) {
        throw "Client $clientId exists without a service account; review it in Keycloak."
    }
    return $client
}

function Ensure-AudienceMapper($client, [string]$name, [string]$audience) {
    $url = "$api/clients/$($client.id)/protocol-mappers/models"
    $mappers = Invoke-RestMethod -Uri $url -Headers (Get-AdminHeaders)
    $mapper = $mappers |
        Where-Object { $_.name -eq $name } | Select-Object -First 1
    if ($mapper) {
        if ($mapper.config.'included.client.audience' -ne $audience) {
            throw "Mapper $name on $($client.clientId) has a different audience."
        }
        return
    }
    $body = @{
        name = $name
        protocol = 'openid-connect'
        protocolMapper = 'oidc-audience-mapper'
        config = @{
            'included.client.audience' = $audience
            'access.token.claim' = 'true'
            'id.token.claim' = 'false'
        }
    } | ConvertTo-Json -Depth 5
    Invoke-RestMethod -Method Post -Uri $url -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body $body | Out-Null
}

function Ensure-Composite([string]$parentName, $childRole) {
    $url = "$api/roles/$parentName/composites"
    $children = Invoke-RestMethod -Uri $url -Headers (Get-AdminHeaders)
    if (-not ($children | Where-Object { $_.id -eq $childRole.id })) {
        $body = ConvertTo-Json -InputObject @(@{ id = $childRole.id; name = $childRole.name }) -Depth 4
        Invoke-RestMethod -Method Post -Uri $url -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body $body | Out-Null
    }
}

function Ensure-ServiceRole($client, $role) {
    $user = Invoke-RestMethod -Uri "$api/clients/$($client.id)/service-account-user" -Headers (Get-AdminHeaders)
    $url = "$api/users/$($user.id)/role-mappings/realm"
    $mappings = Invoke-RestMethod -Uri $url -Headers (Get-AdminHeaders)
    if (-not ($mappings | Where-Object { $_.id -eq $role.id })) {
        $body = ConvertTo-Json -InputObject @(@{ id = $role.id; name = $role.name }) -Depth 4
        Invoke-RestMethod -Method Post -Uri $url -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body $body | Out-Null
    }
}

function Get-ServiceToken([string]$clientId, [string]$secret) {
    return (Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/$Realm/protocol/openid-connect/token" -Body @{
        grant_type = 'client_credentials'
        client_id = $clientId
        client_secret = $secret
    }).access_token
}

function Get-TokenClaims([string]$token) {
    $payload = $token.Split('.')[1].Replace('-', '+').Replace('_', '/')
    $payload = $payload.PadRight($payload.Length + (4 - $payload.Length % 4) % 4, '=')
    return [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json
}

$carrier = Ensure-Role 'carrier'
$driver = Ensure-Role 'driver'
foreach ($name in 'client','admin','transporteur','chauffeur') { Ensure-Role $name | Out-Null }
$trackingRole = Ensure-Role 'tracking-service'
Ensure-Composite 'transporteur' $carrier
Ensure-Composite 'chauffeur' $driver

$shipmentApi = Ensure-Client 'logitrack-shipment-api' $true $false
$fleetApi = Ensure-Client 'logitrack-identity-fleet-api' $true $false
$dotnetApi = Ensure-Client 'logitrack-dotnet-api' $true $false
$trackingClient = Ensure-Client 'logitrack-tracking-service' $false $true
$shipmentClient = Ensure-Client 'shipment-service' $false $true
$fleetClient = Ensure-Client 'identity-fleet-service' $false $true

Ensure-AudienceMapper $trackingClient 'shipment-audience' $shipmentApi.clientId
Ensure-AudienceMapper $shipmentClient 'fleet-audience' $fleetApi.clientId
Ensure-AudienceMapper $fleetClient 'fleet-audience' $fleetApi.clientId
foreach ($publicClientId in 'logitrack-web','logitrack-mobile') {
    $publicClients = Invoke-RestMethod -Uri "$api/clients?clientId=$publicClientId" -Headers (Get-AdminHeaders)
    $publicClient = $publicClients |
        Where-Object { $_.clientId -eq $publicClientId } | Select-Object -First 1
    if (-not $publicClient) { throw "Public client $publicClientId is missing." }
    Ensure-AudienceMapper $publicClient 'dotnet-audience' $dotnetApi.clientId
    Ensure-AudienceMapper $publicClient 'shipment-audience' $shipmentApi.clientId
    Ensure-AudienceMapper $publicClient 'fleet-audience' $fleetApi.clientId
}
Ensure-ServiceRole $trackingClient $trackingRole
Ensure-ServiceRole $shipmentClient $trackingRole

$trackingSecret = (Invoke-RestMethod -Uri "$api/clients/$($trackingClient.id)/client-secret" -Headers (Get-AdminHeaders)).value
$shipmentSecret = (Invoke-RestMethod -Uri "$api/clients/$($shipmentClient.id)/client-secret" -Headers (Get-AdminHeaders)).value
$fleetSecret = (Invoke-RestMethod -Uri "$api/clients/$($fleetClient.id)/client-secret" -Headers (Get-AdminHeaders)).value
if (-not $trackingSecret -or -not $shipmentSecret -or -not $fleetSecret) { throw 'A service client secret is missing.' }

$trackingClaims = Get-TokenClaims (Get-ServiceToken $trackingClient.clientId $trackingSecret)
$shipmentClaims = Get-TokenClaims (Get-ServiceToken $shipmentClient.clientId $shipmentSecret)
$fleetClaims = Get-TokenClaims (Get-ServiceToken $fleetClient.clientId $fleetSecret)
if ($shipmentApi.clientId -notin @($trackingClaims.aud) -or 'tracking-service' -notin @($trackingClaims.realm_access.roles)) {
    throw 'Tracking token lacks its Shipment audience or role.'
}
if ($fleetApi.clientId -notin @($shipmentClaims.aud) -or 'tracking-service' -notin @($shipmentClaims.realm_access.roles)) {
    throw 'Shipment token lacks its Fleet audience or requested role.'
}
if ($fleetApi.clientId -notin @($fleetClaims.aud)) { throw 'Fleet client token lacks its API audience.' }

@{ Shipment__ClientId = $trackingClient.clientId; Shipment__ClientSecret = $trackingSecret } |
    ConvertTo-Json | Set-Content -LiteralPath (Join-Path $PSScriptRoot 'tracking-service.local.json') -Encoding UTF8
@{
    ShipmentServiceClientId = $shipmentClient.clientId
    ShipmentServiceClientSecret = $shipmentSecret
    IdentityFleetServiceClientId = $fleetClient.clientId
    IdentityFleetServiceClientSecret = $fleetSecret
} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $PSScriptRoot 'java-services.local.json') -Encoding UTF8
$demoEnvPath = Join-Path $PSScriptRoot '..\..\.env.demo'
if (Test-Path -LiteralPath $demoEnvPath) {
    $demoEnvLines = @(Get-Content -LiteralPath $demoEnvPath)
    $shipmentSecretUpdated = $false
    $demoEnvLines = @($demoEnvLines | ForEach-Object {
        if ($_ -match '^DEMO_SHIPMENT_SECRET=') {
            $shipmentSecretUpdated = $true
            "DEMO_SHIPMENT_SECRET=$shipmentSecret"
        } else {
            $_
        }
    })
    if (-not $shipmentSecretUpdated) { $demoEnvLines += "DEMO_SHIPMENT_SECRET=$shipmentSecret" }
    Set-Content -LiteralPath $demoEnvPath -Value $demoEnvLines -Encoding UTF8
}
Write-Output 'Demo Keycloak clients ready. Tracking, Shipment and Fleet tokens verified; secrets saved only in ignored local files.'
