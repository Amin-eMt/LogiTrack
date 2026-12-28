# Run after starting the gateway (Development), Identity & Fleet, and Shipment locally.
# The Java routes are supplied by gateway PR #7. No token or secret is required.
param(
    [string]$GatewayBaseUrl = 'http://localhost:5000'
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$baseUrl = $GatewayBaseUrl.TrimEnd('/')
$checks = @(
    @{ Path = '/health'; Expected = 200 },
    @{ Path = '/health/identity-fleet'; Expected = 200 },
    @{ Path = '/health/shipment'; Expected = 200 },
    @{ Path = '/api/shipments/requests'; Expected = 401 },
    @{ Path = '/api/reservations/by-resource'; Expected = 401 },
    @{ Path = '/api/vehicules'; Expected = 401 },
    @{ Path = '/api/chauffeurs'; Expected = 401 },
    @{ Path = '/api/transporteurs'; Expected = 401 },
    @{ Path = '/api/utilisateurs'; Expected = 401 },
    @{ Path = '/internal/shipments/smoke'; Expected = 401 }
)

$client = [System.Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(10)
$failed = $false

try {
    foreach ($check in $checks) {
        $url = "$baseUrl$($check.Path)"
        try {
            $response = $client.GetAsync($url).GetAwaiter().GetResult()
            $status = [int]$response.StatusCode
            $response.Dispose()
        }
        catch {
            Write-Output "FAIL $($check.Path) -> impossible de joindre $url : $($_.Exception.Message)"
            $failed = $true
            continue
        }

        if ($status -eq $check.Expected) {
            Write-Output "OK   $($check.Path) -> $status"
        }
        else {
            Write-Output "FAIL $($check.Path) -> $status (attendu : $($check.Expected))"
            $failed = $true
        }
    }
}
finally {
    $client.Dispose()
}

if ($failed) { exit 1 }
Write-Output 'Verification des routes Java via YARP reussie.'
