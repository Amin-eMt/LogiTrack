param([switch]$Stop, [switch]$DockerJava)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$stateFile = Join-Path $root 'infrastructure/demo-processes.local.json'

if ($Stop) {
    if (-not (Test-Path -LiteralPath $stateFile)) {
        Write-Output 'Aucun processus de démonstration enregistré.'
        return
    }
    $processes = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    foreach ($entry in $processes) {
        $running = Get-Process -Id $entry.Id -ErrorAction SilentlyContinue
        if ($running) {
            Stop-Process -Id $entry.Id -Force
            Write-Output "$($entry.Name) arrêté."
        }
    }
    Remove-Item -LiteralPath $stateFile
    Write-Output 'Les services Docker restent démarrés.'
    return
}

if (Test-Path -LiteralPath $stateFile) {
    $existing = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    if ($existing | Where-Object { Get-Process -Id $_.Id -ErrorAction SilentlyContinue }) {
        throw 'Des services de la démonstration tournent déjà. Utiliser -Stop avant un nouveau démarrage.'
    }
    Remove-Item -LiteralPath $stateFile
}

function Read-EnvFile([string]$path) {
    $values = @{}
    foreach ($line in Get-Content -LiteralPath $path) {
        if ($line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            $values[$Matches[1]] = $Matches[2]
        }
    }
    return $values
}

$started = [System.Collections.Generic.List[object]]::new()
function Start-Api([string]$name, [string]$file, [string[]]$arguments,
    [hashtable]$settings, [string]$healthUrl) {
    $port = ([Uri]$healthUrl).Port
    $listeners = @(
        Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty OwningProcess -Unique
    )
    if ($listeners.Count -gt 0) {
        throw "$name ne peut pas démarrer : le port $port est déjà utilisé par le processus $($listeners -join ', '). Arrêter l’ancienne démonstration puis réessayer."
    }

    $previous = @{}
    foreach ($key in $settings.Keys) {
        $previous[$key] = [Environment]::GetEnvironmentVariable($key, 'Process')
        [Environment]::SetEnvironmentVariable($key, [string]$settings[$key], 'Process')
    }
    try {
        $stdout = Join-Path $env:TEMP "logitrack-app-$name.out.log"
        $stderr = Join-Path $env:TEMP "logitrack-app-$name.err.log"
        $workingDirectory = if ([IO.Path]::GetExtension($arguments[0]) -eq '.dll') {
            Split-Path -Parent $arguments[0]
        } else { $root }
        $process = Start-Process -FilePath $file -ArgumentList $arguments `
            -WorkingDirectory $workingDirectory -WindowStyle Hidden -RedirectStandardOutput $stdout `
            -RedirectStandardError $stderr -PassThru
        $script:started.Add([pscustomobject]@{ Name = $name; Id = $process.Id })
    } finally {
        foreach ($key in $settings.Keys) {
            [Environment]::SetEnvironmentVariable($key, $previous[$key], 'Process')
        }
    }
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        if ($process.HasExited) {
            throw "$name s'est arrêté (code $($process.ExitCode)). Voir $stderr"
        }
        try {
            $health = Invoke-RestMethod -Uri $healthUrl -TimeoutSec 2
            if ($health.status -in @('UP', 'healthy')) {
                Write-Output "$name prêt."
                return
            }
        } catch { }
        Start-Sleep -Seconds 1
    }
    throw "$name n'est pas prêt. Voir $stderr"
}

try {
    if ($DockerJava) {
        & (Join-Path $PSScriptRoot 'Start-LocalDockerJava.ps1')
    }
    $requiredFiles = @(
        'infrastructure/keycloak/.env',
        'infrastructure/keycloak/java-services.local.json',
        'infrastructure/keycloak/tracking-service.local.json'
    )
    if (-not $DockerJava) { $requiredFiles += 'infrastructure/rabbitmq/.env' }
    foreach ($path in $requiredFiles) {
        if (-not (Test-Path -LiteralPath (Join-Path $root $path))) {
            throw "Configuration locale absente : $path"
        }
    }
    $issuer = 'http://localhost:8180/realms/logitrack'
    # Probe the IPv4-published Docker port directly; the token issuer remains
    # the canonical localhost URL expected in issued JWTs.
    $discovery = Invoke-RestMethod -Uri "http://127.0.0.1:8180/realms/logitrack/.well-known/openid-configuration" -TimeoutSec 10
    if ($discovery.issuer -ne $issuer) { throw 'Keycloak logitrack est indisponible.' }
    $rabbit = if ($DockerJava) {
        @{ RABBITMQ_USERNAME = 'shipment-demo'; RABBITMQ_PASSWORD = 'local-demo-only' }
    } else {
        Read-EnvFile (Join-Path $root 'infrastructure/rabbitmq/.env')
    }
    $javaClients = Get-Content -LiteralPath (Join-Path $root 'infrastructure/keycloak/java-services.local.json') -Raw | ConvertFrom-Json
    $trackingClient = Get-Content -LiteralPath (Join-Path $root 'infrastructure/keycloak/tracking-service.local.json') -Raw | ConvertFrom-Json

    if (-not $DockerJava) {
    $javaCommon = @{
        SPRING_PROFILES_ACTIVE = 'local,integration'
        # Services validate the canonical issuer returned by Keycloak discovery.
        # The Android emulator uses 10.0.2.2 only as a network alias; it is not the JWT issuer.
        KEYCLOAK_ISSUER_URI = $issuer
        KEYCLOAK_JWK_SET_URI = "$issuer/protocol/openid-connect/certs"
        KEYCLOAK_TOKEN_URL = "$issuer/protocol/openid-connect/token"
    }
    $fleet = $javaCommon.Clone()
    $fleet.KEYCLOAK_AUDIENCE = 'logitrack-identity-fleet-api'
    Start-Api 'fleet' (Get-Command java).Source `
        @('-jar', (Join-Path $root 'backend/java/identity-fleet-service/target/identity-fleet-service-0.0.1-SNAPSHOT.jar')) `
        $fleet 'http://localhost:8081/actuator/health'

    $shipment = $javaCommon.Clone()
    $shipment.KEYCLOAK_AUDIENCE = 'logitrack-shipment-api'
    $shipment.FLEET_RESERVATION_BASE_URL = 'http://localhost:8081'
    $shipment.FLEET_SERVICE_CLIENT_ID = $javaClients.ShipmentServiceClientId
    $shipment.FLEET_SERVICE_CLIENT_SECRET = $javaClients.ShipmentServiceClientSecret
    $shipment.LOGITRACK_FLEET_RESERVATION_SERVICE_AUTH_TOKEN_URL = "$issuer/protocol/openid-connect/token"
    $shipment.LOGITRACK_FLEET_OAUTH2_TOKEN_URI = "$issuer/protocol/openid-connect/token"
    $shipment.LOGITRACK_FLEET_OAUTH2_CLIENT_ID = $javaClients.ShipmentServiceClientId
    $shipment.LOGITRACK_FLEET_OAUTH2_CLIENT_SECRET = $javaClients.ShipmentServiceClientSecret
    $shipment.RABBITMQ_HOST = 'localhost'
    $shipment.RABBITMQ_USERNAME = $rabbit.RABBITMQ_USERNAME
    $shipment.RABBITMQ_PASSWORD = $rabbit.RABBITMQ_PASSWORD
    Start-Api 'shipment' (Get-Command java).Source `
        @('-jar', (Join-Path $root 'backend/java/shipment-service/target/shipment-service-0.0.1-SNAPSHOT.jar')) `
        $shipment 'http://localhost:8082/actuator/health'
    }

    $dotnetCommon = @{
        ASPNETCORE_ENVIRONMENT = 'Development'
    }
    $tracking = $dotnetCommon.Clone()
    $tracking.ASPNETCORE_URLS = 'http://localhost:5095'
    $tracking.Shipment__ClientId = $trackingClient.Shipment__ClientId
    $tracking.Shipment__ClientSecret = $trackingClient.Shipment__ClientSecret
    if ($DockerJava) { $tracking.Shipment__BaseUrl = 'http://localhost:18082' }
    $tracking.RabbitMq__Host = 'localhost'
    if ($DockerJava) { $tracking.RabbitMq__Port = '5673' }
    $tracking.RabbitMq__Username = $rabbit.RABBITMQ_USERNAME
    $tracking.RabbitMq__Password = $rabbit.RABBITMQ_PASSWORD
    Start-Api 'tracking' (Get-Command dotnet).Source `
        @((Join-Path $root 'backend/dotnet/tracking-delivery-service/bin/Debug/net10.0/TrackingDeliveryService.dll')) `
        $tracking 'http://localhost:5095/health'

    $notification = $dotnetCommon.Clone()
    $notification.ASPNETCORE_URLS = 'http://localhost:5246'
    $notification.RabbitMq__Enabled = 'true'
    $notification.RabbitMq__Host = 'localhost'
    if ($DockerJava) { $notification.RabbitMq__Port = '5673' }
    $notification.RabbitMq__Username =
        if ($DockerJava) { 'notification-demo' } else { $rabbit.RABBITMQ_USERNAME }
    $notification.RabbitMq__Password = $rabbit.RABBITMQ_PASSWORD
    $notification.RabbitMq__Queue = 'notification.events'
    Start-Api 'notification' (Get-Command dotnet).Source `
        @((Join-Path $root 'backend/dotnet/notification-service/bin/Debug/net10.0/NotificationService.dll')) `
        $notification 'http://localhost:5246/health'

    $gateway = $dotnetCommon.Clone()
    $gateway.ASPNETCORE_URLS = 'http://localhost:5000'
    # The host gateway cannot resolve Java's Docker DNS names.
    $gateway['ReverseProxy__Clusters__identity-fleet__Destinations__service__Address'] =
        if ($DockerJava) { 'http://127.0.0.1:18081/' } else { 'http://127.0.0.1:8081/' }
    $gateway.ReverseProxy__Clusters__shipment__Destinations__service__Address =
        if ($DockerJava) { 'http://127.0.0.1:18082/' } else { 'http://127.0.0.1:8082/' }
    Start-Api 'gateway' (Get-Command dotnet).Source `
        @((Join-Path $root 'backend/dotnet/gateway/bin/Debug/net10.0/Gateway.dll')) `
        $gateway 'http://localhost:5000/health'

    $started | ConvertTo-Json | Set-Content -LiteralPath $stateFile -Encoding utf8
    Write-Output 'Services API prêts. Lancer npm start dans frontend/web-angular.'
} catch {
    foreach ($entry in $started) {
        Stop-Process -Id $entry.Id -Force -ErrorAction SilentlyContinue
    }
    throw
}
