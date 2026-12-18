param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$FleetUrl = 'http://localhost:8081',
    [string]$ShipmentUrl = 'http://localhost:8082'
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$keycloakDir = Join-Path $repoRoot 'infrastructure/keycloak'
$javaClients = Get-Content -LiteralPath (Join-Path $keycloakDir 'java-services.local.json') | ConvertFrom-Json
$trackingClient = Get-Content -LiteralPath (Join-Path $keycloakDir 'tracking-service.local.json') | ConvertFrom-Json
$tokenUrl = "$KeycloakUrl/realms/logitrack/protocol/openid-connect/token"

function Get-ServiceToken([string]$clientId, [string]$clientSecret) {
    return (Invoke-RestMethod -Method Post -Uri $tokenUrl -Body @{
        grant_type = 'client_credentials'
        client_id = $clientId
        client_secret = $clientSecret
    }).access_token
}

function Post-Json([string]$url, $data, $headers) {
    return Invoke-RestMethod -Method Post -Uri $url -Headers $headers -ContentType 'application/json' -Body ($data | ConvertTo-Json -Depth 5)
}

$fleetToken = Get-ServiceToken $javaClients.ShipmentServiceClientId $javaClients.ShipmentServiceClientSecret
$shipmentToken = Get-ServiceToken $trackingClient.Shipment__ClientId $trackingClient.Shipment__ClientSecret
$fleetHeaders = @{ Authorization = "Bearer $fleetToken" }
$shipmentHeaders = @{ Authorization = "Bearer $shipmentToken" }
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
$driverSub = [guid]::NewGuid().ToString()
$plate = "DEMO-$suffix"

$carrierUser = Post-Json "$FleetUrl/api/utilisateurs" @{
    keycloakSub = "carrier-$suffix"
    email = "carrier-$suffix@example.invalid"
    role = 'TRANSPORTEUR'
} $fleetHeaders
$driverUser = Post-Json "$FleetUrl/api/utilisateurs" @{
    keycloakSub = $driverSub
    email = "driver-$suffix@example.invalid"
    role = 'CHAUFFEUR'
} $fleetHeaders
$carrier = Post-Json "$FleetUrl/api/transporteurs" @{
    utilisateurId = [string]$carrierUser.id
    nomEntreprise = 'Demo Carrier'
} $fleetHeaders
Post-Json "$FleetUrl/api/chauffeurs" @{
    utilisateurId = [string]$driverUser.id
    transporteurId = [string]$carrier.id
    permis = 'C'
} $fleetHeaders | Out-Null
Post-Json "$FleetUrl/api/vehicules" @{
    transporteurId = [string]$carrier.id
    immatriculation = $plate
    capaciteKg = 1000
} $fleetHeaders | Out-Null

$request = Post-Json "$ShipmentUrl/api/shipments/requests" @{
    clientUserId = "client-$suffix"
    origin = 'Rabat'
    destination = 'Casablanca'
    goodsDescription = 'Colis demo'
    weightKg = 100
} $shipmentHeaders
$offer = Post-Json "$ShipmentUrl/api/shipments/requests/$($request.id)/offers" @{
    carrierUserId = "carrier-$suffix"
    requestId = [string]$request.id
    price = 150
    estimatedDeliveryDays = 2
} $shipmentHeaders
$shipment = Post-Json "$ShipmentUrl/api/shipments/offers/$($offer.id)/accept" @{
    driverUserId = $driverSub
    vehiclePlate = $plate
} $shipmentHeaders

$reservation = Invoke-RestMethod -Uri "$FleetUrl/api/reservations/$($shipment.id)" -Headers $fleetHeaders
$assignment = Invoke-RestMethod -Uri "$ShipmentUrl/internal/shipments/$($shipment.id)/assignment" -Headers $shipmentHeaders
if ($shipment.status -ne 'ASSIGNED' -or -not $reservation.id -or
    $assignment.shipmentId -ne $shipment.id -or $assignment.driverUserId -ne $driverSub) {
    throw 'Shipment, Fleet reservation, or internal assignment did not match.'
}
Write-Output "Assignment smoke passed: shipment=$($shipment.id), reservation=$($reservation.id), status=ASSIGNED."
