param(
    [string]$GatewayBaseUrl = 'http://localhost:5000'
)

$ErrorActionPreference = 'Stop'
$baseUrl = $GatewayBaseUrl.TrimEnd('/')

function Get-HttpStatus {
    param([string]$Url)

    try {
        $response = Invoke-WebRequest -Uri $Url -Method Get -UseBasicParsing
        return [int]$response.StatusCode
    }
    catch [System.Net.WebException] {
        if ($null -eq $_.Exception.Response) {
            throw "Impossible de joindre $Url : $($_.Exception.Message)"
        }
        return [int]$_.Exception.Response.StatusCode
    }
}

$checks = @(
    @{ Path = '/health'; Expected = 200 },
    @{ Path = '/health/tracking'; Expected = 200 },
    @{ Path = '/health/notifications'; Expected = 200 },
    @{ Path = '/auth/tracking'; Expected = 401 },
    @{ Path = '/api/tracking/smoke'; Expected = 401 }
)

$failed = $false
foreach ($check in $checks) {
    $url = "$baseUrl$($check.Path)"
    $status = Get-HttpStatus -Url $url
    if ($status -eq $check.Expected) {
        Write-Output "OK   $($check.Path) -> $status"
    }
    else {
        Write-Output "FAIL $($check.Path) -> $status (attendu : $($check.Expected))"
        $failed = $true
    }
}

if ($failed) { exit 1 }
Write-Output 'Verification .NET/YARP reussie.'
