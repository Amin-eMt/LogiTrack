<#
.SYNOPSIS
Starts local Keycloak, Fleet and Shipment Docker services with matching JWT configuration.
.DESCRIPTION
Run from any directory. Uses ignored local secret files. Java's local profile
uses persistent H2 files in dedicated Docker volumes.
#>

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$keycloakEnv = Join-Path $root 'infrastructure/keycloak/.env'
$javaSecrets = Join-Path $root 'infrastructure/keycloak/java-services.local.json'
$sharedNetwork = 'logitrack_logitrack-network'

if (-not (Test-Path -LiteralPath $keycloakEnv)) {
    throw 'Configuration Keycloak absente : créer infrastructure/keycloak/.env depuis .env.example.'
}

Push-Location $root
$previousSecret = [Environment]::GetEnvironmentVariable('DEMO_SHIPMENT_SECRET', 'Process')
$registrationPrevious = @{}
$registrationFile = Join-Path $root '.env.registration'
if (-not (Test-Path -LiteralPath $registrationFile)) { throw 'Configuration inscription absente : .env.registration' }
$registrationLines = Get-Content -LiteralPath $registrationFile
if (-not ($registrationLines | Where-Object { $_ -match '^REGISTRATION_DOCUMENT_KEY=.+$' })) {
    $keyBytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($keyBytes) } finally { $rng.Dispose() }
    Add-Content -LiteralPath $registrationFile -Value ('REGISTRATION_DOCUMENT_KEY=' + [Convert]::ToBase64String($keyBytes))
}
foreach ($line in Get-Content -LiteralPath $registrationFile) {
    if ($line -match '^(REGISTRATION_[A-Z_]+)=(.*)$') {
        $registrationPrevious[$Matches[1]] = [Environment]::GetEnvironmentVariable($Matches[1], 'Process')
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
try {
    docker network inspect $sharedNetwork *> $null
    if ($LASTEXITCODE -ne 0) {
        docker network create $sharedNetwork | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Création du réseau Docker partagé impossible.' }
    }

    docker compose --env-file $keycloakEnv -f docker-compose.yml up -d keycloak
    if ($LASTEXITCODE -ne 0) { throw 'Démarrage de Keycloak impossible.' }

    # Docker Desktop publishes this port on IPv4 loopback. Keep the canonical
    # issuer as localhost, but probe via 127.0.0.1 to avoid Windows preferring
    # an unavailable ::1 listener.
    $issuer = 'http://localhost:8180/realms/logitrack'
    $probeIssuer = 'http://127.0.0.1:8180/realms/logitrack'
    $ready = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        try {
            $configuration = Invoke-RestMethod -Uri "$probeIssuer/.well-known/openid-configuration" -TimeoutSec 3
            if ($configuration.issuer -eq $issuer) { $ready = $true; break }
        } catch { }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Keycloak ne répond pas sur le port 8180.' }

    & (Join-Path $root 'infrastructure/keycloak/Configure-DemoClients.ps1') -KeycloakUrl 'http://127.0.0.1:8180'
    if (-not (Test-Path -LiteralPath $javaSecrets)) {
        throw 'Les identifiants locaux des clients Java ne sont pas disponibles.'
    }
    $credentials = Get-Content -LiteralPath $javaSecrets -Raw | ConvertFrom-Json
    if (-not $credentials.ShipmentServiceClientSecret) {
        throw 'Le secret local du client Shipment est absent.'
    }
    [Environment]::SetEnvironmentVariable(
        'DEMO_SHIPMENT_SECRET', [string]$credentials.ShipmentServiceClientSecret, 'Process'
    )

    docker compose -f docker-compose.local.yml up -d postgres rabbitmq identity-fleet-service shipment-service
    if ($LASTEXITCODE -ne 0) { throw 'Démarrage de Fleet ou Shipment impossible.' }
    docker exec logitrack-rabbitmq-1 rabbitmqctl import_definitions /etc/rabbitmq/definitions.json
    if ($LASTEXITCODE -ne 0) { throw 'Import de la topologie RabbitMQ impossible.' }

    foreach ($endpoint in @('http://127.0.0.1:18081/actuator/health', 'http://127.0.0.1:18082/actuator/health')) {
        $ready = $false
        for ($attempt = 0; $attempt -lt 60; $attempt++) {
            try {
                $health = Invoke-RestMethod -Uri $endpoint -TimeoutSec 3
                if ($health.status -eq 'UP') { $ready = $true; break }
            } catch { }
            Start-Sleep -Seconds 2
        }
        if (-not $ready) { throw "Service non prêt : $endpoint" }
    }
    Write-Output 'Keycloak, Fleet et Shipment sont prêts. Les jetons mobiles utilisent les audiences attendues.'
} finally {
    [Environment]::SetEnvironmentVariable('DEMO_SHIPMENT_SECRET', $previousSecret, 'Process')
    foreach ($key in $registrationPrevious.Keys) { [Environment]::SetEnvironmentVariable($key, $registrationPrevious[$key], 'Process') }
    Pop-Location
}
