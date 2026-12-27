param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$NotificationUrl = 'http://localhost:5246'
)

$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '../../../infrastructure/keycloak/.env'
if (-not (Test-Path -LiteralPath $envFile)) { throw 'Missing infrastructure/keycloak/.env' }
$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'KEYCLOAK_ADMIN_PASSWORD is missing.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
if (-not $adminPassword) { throw 'KEYCLOAK_ADMIN_PASSWORD is empty.' }

function Get-HttpStatus([string]$url, [string]$token) {
    $headers = @{}
    if ($token) { $headers.Authorization = "Bearer $token" }
    try {
        return [int](Invoke-WebRequest -Uri $url -Headers $headers -UseBasicParsing -TimeoutSec 10).StatusCode
    } catch {
        if ($_.Exception.Response) { return [int]$_.Exception.Response.StatusCode }
        throw
    }
}

$adminToken = (Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/master/protocol/openid-connect/token" -Body @{
    grant_type = 'password'
    client_id = 'admin-cli'
    username = 'admin'
    password = $adminPassword
}).access_token
$headers = @{ Authorization = "Bearer $adminToken" }
$api = "$KeycloakUrl/admin/realms/logitrack"
$clientId = "logitrack-notification-smoke-$([guid]::NewGuid().ToString('N'))"
$clientUuid = $null

try {
    $clientBody = @{
        clientId = $clientId
        protocol = 'openid-connect'
        enabled = $true
        publicClient = $false
        serviceAccountsEnabled = $true
        standardFlowEnabled = $false
        directAccessGrantsEnabled = $false
        fullScopeAllowed = $false
    } | ConvertTo-Json
    Invoke-RestMethod -Method Post -Uri "$api/clients" -Headers $headers -ContentType 'application/json' -Body $clientBody | Out-Null
    $client = @(Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers $headers) |
        Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
    if (-not $client) { throw 'Temporary Keycloak client was not created.' }
    $clientUuid = $client.id

    $mapper = @{
        name = 'dotnet-audience'
        protocol = 'openid-connect'
        protocolMapper = 'oidc-audience-mapper'
        config = @{
            'included.client.audience' = 'logitrack-dotnet-api'
            'access.token.claim' = 'true'
            'id.token.claim' = 'false'
        }
    } | ConvertTo-Json -Depth 5
    Invoke-RestMethod -Method Post -Uri "$api/clients/$clientUuid/protocol-mappers/models" -Headers $headers -ContentType 'application/json' -Body $mapper | Out-Null

    $secret = (Invoke-RestMethod -Uri "$api/clients/$clientUuid/client-secret" -Headers $headers).value
    $token = (Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/logitrack/protocol/openid-connect/token" -Body @{
        grant_type = 'client_credentials'
        client_id = $clientId
        client_secret = $secret
    }).access_token
    if (-not $token) { throw 'Keycloak did not return a test token.' }

    $results = @(
        @{ Name = 'Without token'; Actual = (Get-HttpStatus "$NotificationUrl/auth/check" $null); Expected = 401 },
        @{ Name = 'Valid .NET audience'; Actual = (Get-HttpStatus "$NotificationUrl/auth/check" $token); Expected = 200 },
        @{ Name = 'Without driver role'; Actual = (Get-HttpStatus "$NotificationUrl/auth/check/driver" $token); Expected = 403 }
    )
    foreach ($result in $results) {
        Write-Output "$($result.Name): $($result.Actual) (expected $($result.Expected))"
        if ($result.Actual -ne $result.Expected) { throw "Unexpected status for $($result.Name)." }
    }
} finally {
    if ($clientUuid) {
        Invoke-RestMethod -Method Delete -Uri "$api/clients/$clientUuid" -Headers $headers | Out-Null
    }
}
