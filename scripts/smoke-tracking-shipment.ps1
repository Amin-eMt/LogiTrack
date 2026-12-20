param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$TrackingUrl = 'http://localhost:5095',
    [string]$KeycloakEnvFile = ''
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$envFile = if ($KeycloakEnvFile) { $KeycloakEnvFile } else { Join-Path $repoRoot 'infrastructure/keycloak/.env' }
if (-not (Test-Path -LiteralPath $envFile)) { throw 'Missing infrastructure/keycloak/.env' }
$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'KEYCLOAK_ADMIN_PASSWORD is missing.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
if (-not $adminPassword) { throw 'KEYCLOAK_ADMIN_PASSWORD is empty.' }

function Get-PostStatus([string]$url, [string]$token) {
    $headers = @{}
    if ($token) { $headers.Authorization = "Bearer $token" }
    try {
        return [int](Invoke-WebRequest -Method Post -Uri $url -Headers $headers -UseBasicParsing -TimeoutSec 10).StatusCode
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
$suffix = [guid]::NewGuid().ToString('N')
$clientId = "logitrack-tracking-smoke-$suffix"
$username = "tracking-smoke-$suffix"
$userPassword = [guid]::NewGuid().ToString('N')
$clientUuid = $null
$userUuid = $null

try {
    $clientBody = @{
        clientId = $clientId
        protocol = 'openid-connect'
        enabled = $true
        publicClient = $true
        serviceAccountsEnabled = $false
        standardFlowEnabled = $false
        directAccessGrantsEnabled = $true
        fullScopeAllowed = $true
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

    $userBody = @{
        username = $username
        firstName = 'Tracking'
        lastName = 'Smoke'
        email = "$username@example.invalid"
        emailVerified = $true
        enabled = $true
        requiredActions = @()
        credentials = @(@{ type = 'password'; value = $userPassword; temporary = $false })
    } | ConvertTo-Json -Depth 5
    Invoke-RestMethod -Method Post -Uri "$api/users" -Headers $headers -ContentType 'application/json' -Body $userBody | Out-Null
    $user = @(Invoke-RestMethod -Uri "$api/users?username=$username&exact=true" -Headers $headers) |
        Where-Object { $_.username -eq $username } | Select-Object -First 1
    if (-not $user) { throw 'Temporary Keycloak user was not created.' }
    $userUuid = $user.id

    $tokenUri = "$KeycloakUrl/realms/logitrack/protocol/openid-connect/token"
    $tokenBody = @{
        grant_type = 'password'
        client_id = $clientId
        username = $username
        password = $userPassword
    }
    $noRoleToken = (Invoke-RestMethod -Method Post -Uri $tokenUri -Body $tokenBody).access_token
    $driverRole = Invoke-RestMethod -Uri "$api/roles/driver" -Headers $headers
    $roleBody = ConvertTo-Json -InputObject @(@{ id = $driverRole.id; name = $driverRole.name }) -Depth 4
    Invoke-RestMethod -Method Post -Uri "$api/users/$userUuid/role-mappings/realm" -Headers $headers -ContentType 'application/json' -Body $roleBody | Out-Null
    $driverToken = (Invoke-RestMethod -Method Post -Uri $tokenUri -Body $tokenBody).access_token

    $shipmentId = [guid]::NewGuid().ToString()
    $startUrl = "$TrackingUrl/api/tracking/$shipmentId/start"
    $results = @(
        @{ Name = 'Without token'; Actual = (Get-PostStatus $startUrl $null); Expected = 401 },
        @{ Name = 'Without driver role'; Actual = (Get-PostStatus $startUrl $noRoleToken); Expected = 403 },
        @{ Name = 'Driver, unknown shipment'; Actual = (Get-PostStatus $startUrl $driverToken); Expected = 404 }
    )
    foreach ($result in $results) {
        Write-Output "$($result.Name): $($result.Actual) (expected $($result.Expected))"
        if ($result.Actual -ne $result.Expected) { throw "Unexpected status for $($result.Name)." }
    }
} finally {
    if ($userUuid) { Invoke-RestMethod -Method Delete -Uri "$api/users/$userUuid" -Headers $headers | Out-Null }
    if ($clientUuid) { Invoke-RestMethod -Method Delete -Uri "$api/clients/$clientUuid" -Headers $headers | Out-Null }
}
