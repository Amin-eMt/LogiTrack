param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$FleetUrl = 'http://localhost:8081',
    [string]$ShipmentUrl = 'http://localhost:8082'
)

& (Join-Path $PSScriptRoot 'smoke-actor-assignment.ps1') `
    -KeycloakUrl $KeycloakUrl -FleetUrl $FleetUrl -ShipmentUrl $ShipmentUrl -SkipTracking
if (-not $?) { exit 1 }
