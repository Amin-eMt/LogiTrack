param([switch]$Offline, [int]$RabbitPort = 5673)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$started = [System.Collections.Generic.List[System.Diagnostics.Process]]::new()
$logs = [System.Collections.Generic.List[string]]::new()
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
$rabbitName = "logitrack-protected-notification-$suffix"
$rabbitStarted = $false
$rabbitUser = 'smoke'
$rabbitPassword = [guid]::NewGuid().ToString('N')

function Start-LocalService([string]$label, [string]$file, [string[]]$arguments,
    [hashtable]$settings, [string]$healthUrl) {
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
    foreach ($port in @(8081, 8082, 5246, $RabbitPort)) {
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
        $directory = Join-Path $root "backend/java/$service"
        & (Join-Path $directory 'mvnw.cmd') -f (Join-Path $directory 'pom.xml') @mavenArgs
        if ($LASTEXITCODE -ne 0) { throw "$service build failed." }
    }
    dotnet build --no-restore (Join-Path $root 'backend/dotnet/notification-service/NotificationService.csproj') -v quiet
    if ($LASTEXITCODE -ne 0) { throw 'Notification .NET build failed.' }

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
    Start-LocalService 'fleet' (Get-Command java).Source `
        @('-jar', (Join-Path $root 'backend/java/identity-fleet-service/target/identity-fleet-service-0.0.1-SNAPSHOT.jar')) `
        $fleetSettings 'http://localhost:8081/actuator/health'

    $shipmentSettings = $commonJava.Clone()
    $shipmentSettings.KEYCLOAK_AUDIENCE = 'logitrack-shipment-api'
    $shipmentSettings.FLEET_RESERVATION_BASE_URL = 'http://localhost:8081'
    $shipmentSettings.FLEET_SERVICE_CLIENT_ID = $javaClients.ShipmentServiceClientId
    $shipmentSettings.FLEET_SERVICE_CLIENT_SECRET = $javaClients.ShipmentServiceClientSecret
    $shipmentSettings.RABBITMQ_HOST = 'localhost'
    $shipmentSettings.RABBITMQ_PORT = [string]$RabbitPort
    $shipmentSettings.RABBITMQ_USERNAME = $rabbitUser
    $shipmentSettings.RABBITMQ_PASSWORD = $rabbitPassword
    Start-LocalService 'shipment' (Get-Command java).Source `
        @('-jar', (Join-Path $root 'backend/java/shipment-service/target/shipment-service-0.0.1-SNAPSHOT.jar')) `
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
        $notificationSettings 'http://localhost:5246/health'

    & (Join-Path $root 'scripts/smoke-actor-assignment.ps1') -SkipTracking -TestNotification
    if (-not $?) { throw 'Protected notification smoke failed.' }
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
