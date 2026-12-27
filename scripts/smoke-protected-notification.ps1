param([switch]$Offline, [switch]$FullGateway, [int]$RabbitPort = 5673,
    [string]$JavaSourceRoot = '')

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not $JavaSourceRoot) { $JavaSourceRoot = $root }
$JavaSourceRoot = (Resolve-Path -LiteralPath $JavaSourceRoot).Path
$started = [System.Collections.Generic.List[System.Diagnostics.Process]]::new()
$logs = [System.Collections.Generic.List[string]]::new()
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
$rabbitName = "logitrack-protected-notification-$suffix"
$rabbitStarted = $false
$rabbitUser = 'smoke'
$rabbitPassword = [guid]::NewGuid().ToString('N')

function Start-LocalService([string]$label, [string]$file, [string[]]$arguments,
    [hashtable]$settings, [string]$healthUrl, [string]$workingDirectory = $root) {
    $previous = @{}
    foreach ($key in $settings.Keys) {
        $previous[$key] = [Environment]::GetEnvironmentVariable($key, 'Process')
        [Environment]::SetEnvironmentVariable($key, [string]$settings[$key], 'Process')
    }
    $outputLog = Join-Path $env:TEMP "logitrack-$label-$suffix.out.log"
    $errorLog = Join-Path $env:TEMP "logitrack-$label-$suffix.err.log"
    $script:logs.Add($outputLog)
    $script:logs.Add($errorLog)
    try {
        $process = Start-Process -FilePath $file -ArgumentList $arguments -WindowStyle Hidden `
            -WorkingDirectory $workingDirectory `
            -RedirectStandardOutput $outputLog -RedirectStandardError $errorLog -PassThru
        $script:started.Add($process)
    } finally {
        foreach ($key in $settings.Keys) {
            [Environment]::SetEnvironmentVariable($key, $previous[$key], 'Process')
        }
    }

    for ($attempt = 0; $attempt -lt 50; $attempt++) {
        if ($process.HasExited) { throw "$label exited with code $($process.ExitCode)." }
        try {
            $health = Invoke-RestMethod -Uri $healthUrl -TimeoutSec 2
            if ($health.status -in @('UP', 'healthy')) {
                Write-Output "$label ready."
                return
            }
        } catch { }
        Start-Sleep -Seconds 1
    }
    throw "$label did not become healthy."
}

try {
    $ports = @(8081, 8082, 5246, $RabbitPort)
    if ($FullGateway) { $ports += @(5095, 5000) }
    foreach ($port in $ports) {
        if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
            throw "Port $port is already in use."
        }
    }
    $keycloak = Invoke-RestMethod -Uri 'http://localhost:8180/realms/logitrack/.well-known/openid-configuration' -TimeoutSec 10
    if (-not $keycloak.issuer) { throw 'Keycloak realm is not ready.' }
    $javaClients = Get-Content -LiteralPath (Join-Path $root 'infrastructure/keycloak/java-services.local.json') | ConvertFrom-Json

    $mavenArgs = @('-q', '-DskipTests', 'package')
    if ($Offline) { $mavenArgs = @('-o') + $mavenArgs }
    foreach ($service in @('identity-fleet-service', 'shipment-service')) {
        $directory = Join-Path $JavaSourceRoot "backend/java/$service"
        & (Join-Path $directory 'mvnw.cmd') -f (Join-Path $directory 'pom.xml') @mavenArgs
        if ($LASTEXITCODE -ne 0) { throw "$service build failed." }
    }
    dotnet build --no-restore (Join-Path $root 'backend/dotnet/notification-service/NotificationService.csproj') -v quiet
    if ($LASTEXITCODE -ne 0) { throw 'Notification .NET build failed.' }
    if ($FullGateway) {
        foreach ($project in @('tracking-delivery-service/TrackingDeliveryService.csproj', 'gateway/Gateway.csproj')) {
            dotnet build --no-restore (Join-Path $root "backend/dotnet/$project") -v quiet
            if ($LASTEXITCODE -ne 0) { throw "$project .NET build failed." }
        }
    }

    docker run -d --rm --name $rabbitName -p "127.0.0.1:${RabbitPort}:5672" `
        -e "RABBITMQ_DEFAULT_USER=$rabbitUser" -e "RABBITMQ_DEFAULT_PASS=$rabbitPassword" `
        rabbitmq:4.2.9-management | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Temporary RabbitMQ container failed to start.' }
    $rabbitStarted = $true
    Start-Sleep -Seconds 15
    docker exec $rabbitName rabbitmq-diagnostics -q ping
    if ($LASTEXITCODE -ne 0) { throw 'Temporary RabbitMQ was not ready.' }
    docker cp (Join-Path $root 'infrastructure/rabbitmq/definitions.json') "${rabbitName}:/tmp/definitions.json" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy RabbitMQ definitions.' }
    docker exec $rabbitName rabbitmqctl import_definitions /tmp/definitions.json | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not import RabbitMQ definitions.' }

    $issuer = 'http://localhost:8180/realms/logitrack'
    $commonJava = @{
        SPRING_PROFILES_ACTIVE = 'local,integration'
        KEYCLOAK_ISSUER_URI = $issuer
        KEYCLOAK_JWK_SET_URI = "$issuer/protocol/openid-connect/certs"
    }
    $fleetSettings = $commonJava.Clone()
    $fleetSettings.KEYCLOAK_AUDIENCE = 'logitrack-identity-fleet-api'
    $fleetSettings.SPRING_DATASOURCE_URL = 'jdbc:h2:mem:logitrack;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS identity_fleet'
    Start-LocalService 'fleet' (Get-Command java).Source `
        @('-jar', (Join-Path $JavaSourceRoot 'backend/java/identity-fleet-service/target/identity-fleet-service-0.0.1-SNAPSHOT.jar')) `
        $fleetSettings 'http://localhost:8081/actuator/health'

    $shipmentSettings = $commonJava.Clone()
    $shipmentSettings.KEYCLOAK_AUDIENCE = 'logitrack-shipment-api'
    $shipmentSettings.SPRING_DATASOURCE_URL = 'jdbc:h2:mem:logitrack;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS shipment'
    $shipmentSettings.FLEET_RESERVATION_BASE_URL = 'http://localhost:8081'
    $shipmentSettings.FLEET_SERVICE_CLIENT_ID = $javaClients.ShipmentServiceClientId
    $shipmentSettings.FLEET_SERVICE_CLIENT_SECRET = $javaClients.ShipmentServiceClientSecret
    $shipmentSettings.LOGITRACK_FLEET_OAUTH2_TOKEN_URI = "$issuer/protocol/openid-connect/token"
    $shipmentSettings.LOGITRACK_FLEET_OAUTH2_CLIENT_ID = $javaClients.ShipmentServiceClientId
    $shipmentSettings.LOGITRACK_FLEET_OAUTH2_CLIENT_SECRET = $javaClients.ShipmentServiceClientSecret
    $shipmentSettings.RABBITMQ_HOST = 'localhost'
    $shipmentSettings.RABBITMQ_PORT = [string]$RabbitPort
    $shipmentSettings.RABBITMQ_USERNAME = $rabbitUser
    $shipmentSettings.RABBITMQ_PASSWORD = $rabbitPassword
    Start-LocalService 'shipment' (Get-Command java).Source `
        @('-jar', (Join-Path $JavaSourceRoot 'backend/java/shipment-service/target/shipment-service-0.0.1-SNAPSHOT.jar')) `
        $shipmentSettings 'http://localhost:8082/actuator/health'

    $notificationSettings = @{
        ASPNETCORE_ENVIRONMENT = 'Development'
        ASPNETCORE_URLS = 'http://localhost:5246'
        Keycloak__Authority = $issuer
        Keycloak__Audience = 'logitrack-dotnet-api'
        RabbitMq__Enabled = 'true'
        RabbitMq__Host = 'localhost'
        RabbitMq__Port = [string]$RabbitPort
        RabbitMq__Username = $rabbitUser
        RabbitMq__Password = $rabbitPassword
        RabbitMq__Queue = 'notification.events'
    }
    Start-LocalService 'notification' (Get-Command dotnet).Source `
        @((Join-Path $root 'backend/dotnet/notification-service/bin/Debug/net10.0/NotificationService.dll')) `
        $notificationSettings 'http://localhost:5246/health' `
        (Join-Path $root 'backend/dotnet/notification-service')

    if ($FullGateway) {
        $trackingClient = Get-Content -LiteralPath (Join-Path $root 'infrastructure/keycloak/tracking-service.local.json') -Raw | ConvertFrom-Json
        $trackingSettings = @{
            ASPNETCORE_ENVIRONMENT = 'Development'
            ASPNETCORE_URLS = 'http://localhost:5095'
            Keycloak__Authority = $issuer
            Keycloak__Audience = 'logitrack-dotnet-api'
            Shipment__BaseUrl = 'http://localhost:8082'
            Shipment__ClientId = $trackingClient.Shipment__ClientId
            Shipment__ClientSecret = $trackingClient.Shipment__ClientSecret
        }
        Start-LocalService 'tracking' (Get-Command dotnet).Source `
            @((Join-Path $root 'backend/dotnet/tracking-delivery-service/bin/Debug/net10.0/TrackingDeliveryService.dll')) `
            $trackingSettings 'http://localhost:5095/health' `
            (Join-Path $root 'backend/dotnet/tracking-delivery-service')

        $gatewaySettings = @{
            ASPNETCORE_ENVIRONMENT = 'Development'
            ASPNETCORE_URLS = 'http://localhost:5000'
            Keycloak__Authority = $issuer
            Keycloak__Audience = 'logitrack-dotnet-api'
            Keycloak__InternalShipmentAudience = 'logitrack-shipment-api'
            Keycloak__FleetAudience = 'logitrack-identity-fleet-api'
        }
        Start-LocalService 'gateway' (Get-Command dotnet).Source `
            @((Join-Path $root 'backend/dotnet/gateway/bin/Debug/net10.0/Gateway.dll')) `
            $gatewaySettings 'http://localhost:5000/health' `
            (Join-Path $root 'backend/dotnet/gateway')
        foreach ($route in @('identity-fleet', 'shipment', 'tracking', 'notifications')) {
            $health = Invoke-RestMethod -Uri "http://localhost:5000/health/$route" -TimeoutSec 5
            if ($health.status -notin @('UP', 'healthy')) { throw "Gateway health route $route failed." }
        }
        Write-Output 'All gateway health routes are ready.'
        & (Join-Path $root 'scripts/smoke-actor-assignment.ps1') `
            -FleetUrl 'http://localhost:5000' -ShipmentUrl 'http://localhost:5000' `
            -TrackingUrl 'http://localhost:5000' -NotificationUrl 'http://localhost:5000' `
            -TestGps -TestSignalR -TestNotification
    } else {
        & (Join-Path $root 'scripts/smoke-actor-assignment.ps1') -SkipTracking -TestNotification
    }
    if (-not $?) { throw 'Protected backend smoke failed.' }
} catch {
    Write-Output "Smoke failed: $($_.Exception.Message)"
    foreach ($path in $logs) {
        if (Test-Path -LiteralPath $path) {
            Write-Output "Last lines from $([IO.Path]::GetFileName($path)):"
            Get-Content -LiteralPath $path -Tail 20
        }
    }
    throw
} finally {
    foreach ($process in $started) {
        if (-not $process.HasExited) { Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue }
    }
    if ($rabbitStarted) { docker rm -f $rabbitName 2>$null | Out-Null }
    foreach ($path in $logs) { Remove-Item -LiteralPath $path -ErrorAction SilentlyContinue }
}
