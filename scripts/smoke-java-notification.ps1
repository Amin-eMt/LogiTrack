param(
    [int]$RabbitPort = 5673,
    [int]$ShipmentPort = 18082,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$name = 'logitrack-java-notification-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$password = [guid]::NewGuid().ToString('N')
$javaProcess = $null
$javaOut = Join-Path $env:TEMP ($name + '.out.log')
$javaErr = Join-Path $env:TEMP ($name + '.err.log')
$environmentNames = @(
    'SPRING_PROFILES_ACTIVE', 'SERVER_PORT', 'KEYCLOAK_ENABLED',
    'FLEET_RESERVATION_ENABLED', 'RABBITMQ_HOST', 'RABBITMQ_PORT',
    'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD',
    'LOGITRACK_SMOKE_RABBITMQ_HOST', 'LOGITRACK_SMOKE_RABBITMQ_PORT',
    'LOGITRACK_SMOKE_RABBITMQ_USER', 'LOGITRACK_SMOKE_RABBITMQ_PASSWORD',
    'LOGITRACK_SMOKE_SHIPMENT_URL'
)
$previousEnvironment = @{}
foreach ($variableName in $environmentNames) {
    $previousEnvironment[$variableName] = [Environment]::GetEnvironmentVariable($variableName, 'Process')
}

try {
    if (Get-NetTCPConnection -LocalPort $ShipmentPort -State Listen -ErrorAction SilentlyContinue) {
        throw "Port $ShipmentPort is already in use."
    }
    docker info --format '{{.ServerVersion}}' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop first.' }

    $shipmentPom = Join-Path $root 'backend/java/shipment-service/pom.xml'
    $mavenWrapper = Join-Path $root 'backend/java/shipment-service/mvnw.cmd'
    $mavenArgs = @('-q', '-f', $shipmentPom, '-DskipTests', 'package')
    if ($Offline) { $mavenArgs = @('-o') + $mavenArgs }
    & $mavenWrapper @mavenArgs
    if ($LASTEXITCODE -ne 0) { throw 'Shipment Java build failed.' }

    docker run -d --rm --name $name -p "127.0.0.1:${RabbitPort}:5672" `
        -e RABBITMQ_DEFAULT_USER=smoke -e "RABBITMQ_DEFAULT_PASS=$password" `
        rabbitmq:4.2.9-management | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'RabbitMQ container failed to start.' }
    Start-Sleep -Seconds 15
    $ready = $false
    for ($attempt = 0; $attempt -lt 3; $attempt++) {
        docker exec $name rabbitmq-diagnostics -q ping
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 5
    }
    if (-not $ready) { throw 'RabbitMQ was not ready.' }

    docker cp (Join-Path $root 'infrastructure/rabbitmq/definitions.json') "${name}:/tmp/definitions.json" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not copy RabbitMQ definitions.' }
    docker exec $name rabbitmqctl import_definitions /tmp/definitions.json | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Could not import RabbitMQ definitions.' }

    $env:SPRING_PROFILES_ACTIVE = 'local'
    $env:SERVER_PORT = [string]$ShipmentPort
    $env:KEYCLOAK_ENABLED = 'false'
    $env:FLEET_RESERVATION_ENABLED = 'false'
    $env:RABBITMQ_HOST = 'localhost'
    $env:RABBITMQ_PORT = [string]$RabbitPort
    $env:RABBITMQ_USERNAME = 'smoke'
    $env:RABBITMQ_PASSWORD = $password
    $jar = Join-Path $root 'backend/java/shipment-service/target/shipment-service-0.0.1-SNAPSHOT.jar'
    $javaProcess = Start-Process -FilePath (Get-Command java).Source -ArgumentList @('-jar', $jar) `
        -WindowStyle Hidden -RedirectStandardOutput $javaOut -RedirectStandardError $javaErr -PassThru

    $ready = $false
    for ($attempt = 0; $attempt -lt 45; $attempt++) {
        if ($javaProcess.HasExited) { throw "Shipment Java exited with code $($javaProcess.ExitCode)." }
        try {
            $health = Invoke-RestMethod -Uri "http://localhost:${ShipmentPort}/actuator/health" -TimeoutSec 2
            if ($health.status -eq 'UP') { $ready = $true; break }
        } catch { }
        Start-Sleep -Seconds 1
    }
    if (-not $ready) { throw 'Shipment Java did not become healthy.' }

    $env:LOGITRACK_SMOKE_RABBITMQ_HOST = 'localhost'
    $env:LOGITRACK_SMOKE_RABBITMQ_PORT = [string]$RabbitPort
    $env:LOGITRACK_SMOKE_RABBITMQ_USER = 'smoke'
    $env:LOGITRACK_SMOKE_RABBITMQ_PASSWORD = $password
    $env:LOGITRACK_SMOKE_SHIPMENT_URL = "http://localhost:$ShipmentPort"
    dotnet run --no-restore --project (Join-Path $root 'backend/dotnet/notification-broker-smoke/NotificationBrokerSmoke.csproj') -- --java
    if ($LASTEXITCODE -ne 0) { throw 'Java to .NET notification smoke failed.' }
} catch {
    Write-Output "Smoke failed: $($_.Exception.Message)"
    if (Test-Path -LiteralPath $javaOut) { Get-Content -LiteralPath $javaOut -Tail 35 }
    if (Test-Path -LiteralPath $javaErr) { Get-Content -LiteralPath $javaErr -Tail 20 }
    throw
} finally {
    if ($javaProcess -and -not $javaProcess.HasExited) {
        Stop-Process -Id $javaProcess.Id -Force -ErrorAction SilentlyContinue
    }
    docker rm -f $name 2>$null | Out-Null
    Remove-Item -LiteralPath $javaOut,$javaErr -ErrorAction SilentlyContinue
    foreach ($variableName in $environmentNames) {
        [Environment]::SetEnvironmentVariable($variableName, $previousEnvironment[$variableName], 'Process')
    }
}
