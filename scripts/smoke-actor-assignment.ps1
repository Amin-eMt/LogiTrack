param(
    [string]$KeycloakUrl = 'http://localhost:8180',
    [string]$FleetUrl = 'http://localhost:8081',
    [string]$ShipmentUrl = 'http://localhost:8082',
    [string]$TrackingUrl = 'http://localhost:5095',
    [string]$NotificationUrl = 'http://localhost:5246',
    [switch]$SkipTracking,
    [switch]$TestGps,
    [switch]$TestSignalR,
    [switch]$TestIncident,
    [switch]$TestNotification,
    [switch]$TestRegistration
)

$ErrorActionPreference = 'Stop'
if ($SkipTracking -and $TestGps) { throw 'TestGps requires Tracking.' }
if ($SkipTracking -and $TestIncident) { throw 'TestIncident requires Tracking.' }
if ($TestSignalR -and -not $TestGps) { throw 'TestSignalR requires TestGps.' }
$root = Split-Path -Parent $PSScriptRoot
$keycloakDir = Join-Path $root 'infrastructure/keycloak'
$envFile = Join-Path $keycloakDir '.env'
$javaClients = Get-Content -LiteralPath (Join-Path $keycloakDir 'java-services.local.json') | ConvertFrom-Json
$passwordLine = Get-Content -LiteralPath $envFile | Where-Object { $_ -match '^KEYCLOAK_ADMIN_PASSWORD=' } | Select-Object -First 1
if (-not $passwordLine) { throw 'Local Keycloak admin password is missing.' }
$adminPassword = $passwordLine.Substring('KEYCLOAK_ADMIN_PASSWORD='.Length)
function Get-AdminHeaders {
    if (-not $script:adminToken -or [DateTimeOffset]::UtcNow.AddSeconds(15) -ge $script:adminTokenExpiresAt) {
        $response = Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/master/protocol/openid-connect/token" -Body @{
            grant_type = 'password'; client_id = 'admin-cli'; username = 'admin'; password = $adminPassword
        }
        $script:adminToken = $response.access_token
        $script:adminTokenExpiresAt = [DateTimeOffset]::UtcNow.AddSeconds([int]$response.expires_in)
    }
    return @{ Authorization = "Bearer $script:adminToken" }
}
$script:adminToken = $null
$script:adminTokenExpiresAt = [DateTimeOffset]::MinValue
$api = "$KeycloakUrl/admin/realms/logitrack"
$tokenUrl = "$KeycloakUrl/realms/logitrack/protocol/openid-connect/token"
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 8)
$clientId = "actor-smoke-$suffix"
$clientUuid = $null
$users = @()
$driverSocket = $null
$otherDriverSocket = $null

function Get-TokenClaims([string]$token) {
    $part = $token.Split('.')[1].Replace('-', '+').Replace('_', '/')
    $part = $part.PadRight($part.Length + (4 - $part.Length % 4) % 4, '=')
    return [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($part)) | ConvertFrom-Json
}

function Get-ServiceToken {
    return (Invoke-RestMethod -Method Post -Uri $tokenUrl -Body @{
        grant_type = 'client_credentials'
        client_id = $javaClients.ShipmentServiceClientId
        client_secret = $javaClients.ShipmentServiceClientSecret
    }).access_token
}

function Post-Json([string]$url, $data, $headers) {
    return Invoke-RestMethod -Method Post -Uri $url -Headers $headers -ContentType 'application/json' -Body ($data | ConvertTo-Json -Depth 6)
}

function Assert-PostStatus([string]$name, [string]$url, $data, [string]$token, [int]$expected) {
    $headers = @{ Authorization = "Bearer $token" }
    try {
        $actual = [int](Invoke-WebRequest -Method Post -Uri $url -Headers $headers -ContentType 'application/json' -Body ($data | ConvertTo-Json -Depth 6) -UseBasicParsing).StatusCode
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    Write-Output "$name`: $actual (expected $expected)"
    if ($actual -ne $expected) { throw "Unexpected response for $name." }
}

function Assert-GetStatus([string]$name, [string]$url, [string]$token, [int]$expected) {
    $headers = @{ Authorization = "Bearer $token" }
    $body = $null
    try {
        $response = Invoke-WebRequest -Method Get -Uri $url -Headers $headers -UseBasicParsing
        $actual = [int]$response.StatusCode
        $body = $response.Content
    } catch {
        if (-not $_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
    }
    Write-Host "$name`: $actual (expected $expected)"
    if ($actual -ne $expected) { throw "Unexpected response for $name." }
    return $body
}

function Receive-SignalRFrame($socket, [int]$timeoutMs) {
    $buffer = New-Object byte[] 4096
    $cancel = [Threading.CancellationTokenSource]::new($timeoutMs)
    try {
        $text = [Text.StringBuilder]::new()
        do {
            $result = $socket.ReceiveAsync([ArraySegment[byte]]::new($buffer), $cancel.Token).GetAwaiter().GetResult()
            if ($result.MessageType -eq [Net.WebSockets.WebSocketMessageType]::Close) {
                throw 'SignalR socket closed before a complete frame was received.'
            }
            [void]$text.Append([Text.Encoding]::UTF8.GetString($buffer, 0, $result.Count))
        } until ($text.ToString().Contains([string][char]30))
        return $text.ToString()
    } finally {
        $cancel.Dispose()
    }
}

function Open-TrackingSocket([string]$baseUrl, [string]$token) {
    $uri = [Uri]::new(($baseUrl -replace '^http', 'ws').TrimEnd('/') + "/hubs/tracking?access_token=$token")
    $socket = [Net.WebSockets.ClientWebSocket]::new()
    $socket.ConnectAsync($uri, [Threading.CancellationToken]::None).GetAwaiter().GetResult() | Out-Null
    $handshake = [Text.Encoding]::UTF8.GetBytes('{"protocol":"json","version":1}' + [char]30)
    $socket.SendAsync([ArraySegment[byte]]::new($handshake),
        [Net.WebSockets.WebSocketMessageType]::Text, $true,
        [Threading.CancellationToken]::None).GetAwaiter().GetResult() | Out-Null
    $reply = Receive-SignalRFrame $socket 5000
    if ($reply -notlike "{}$([char]30)*") { throw "Unexpected SignalR handshake: $reply" }
    return $socket
}

function New-Actor([string]$role, [string[]]$additionalRoles = @()) {
    $username = "$role-$suffix-$([guid]::NewGuid().ToString('N').Substring(0, 6))"
    $password = [guid]::NewGuid().ToString('N')
    $body = @{
        username = $username; firstName = 'Actor'; lastName = 'Smoke'
        email = "$username@example.invalid"; emailVerified = $true; enabled = $true
        requiredActions = @(); credentials = @(@{ type = 'password'; value = $password; temporary = $false })
    }
    Post-Json "$api/users" $body (Get-AdminHeaders) | Out-Null
    $user = @(Invoke-RestMethod -Uri "$api/users?username=$username&exact=true" -Headers (Get-AdminHeaders)) |
        Where-Object { $_.username -eq $username } | Select-Object -First 1
    if (-not $user) { throw "Keycloak actor $username was not created." }
    $script:users += $user.id
    $roleBodyItems = @($role) + $additionalRoles | Select-Object -Unique | ForEach-Object {
        $realmRole = Invoke-RestMethod -Uri "$api/roles/$_" -Headers (Get-AdminHeaders)
        @{ id = $realmRole.id; name = $realmRole.name }
    }
    $roleBody = ConvertTo-Json -InputObject @($roleBodyItems) -Depth 4
    Invoke-RestMethod -Method Post -Uri "$api/users/$($user.id)/role-mappings/realm" -Headers (Get-AdminHeaders) -ContentType 'application/json' -Body $roleBody | Out-Null
    $token = (Invoke-RestMethod -Method Post -Uri $tokenUrl -Body @{
        grant_type = 'password'; client_id = $clientId; username = $username; password = $password
    }).access_token
    $claims = Get-TokenClaims $token
    if ($claims.sub -ne $user.id -or $role -notin @($claims.realm_access.roles) -or
        'logitrack-shipment-api' -notin @($claims.aud) -or
        'logitrack-identity-fleet-api' -notin @($claims.aud) -or
        'logitrack-dotnet-api' -notin @($claims.aud)) {
        throw "Actor $role has unexpected token claims."
    }
    return @{ Id = $user.id; Token = $token }
}


function New-RegisteredActor([string]$type, $admin) {
    $email = "journey-$type-$suffix@example.invalid".ToLowerInvariant()
    $password = [guid]::NewGuid().ToString('N')
    $data = @{ prenom='Journey'; nom='Test'; email=$email; password=$password; type=$type }
    if ($type -eq 'TRANSPORTEUR') {
        $data.immatriculation = "ACTOR-$suffix"; $data.capaciteKg = 1000
        Add-Type -AssemblyName System.Net.Http
        $http = [Net.Http.HttpClient]::new()
        $form = [Net.Http.MultipartFormDataContent]::new()
        try {
            $json = [Net.Http.StringContent]::new(($data | ConvertTo-Json), [Text.Encoding]::UTF8, 'application/json')
            $form.Add($json, 'registration')
            $file = [Net.Http.ByteArrayContent]::new([Text.Encoding]::ASCII.GetBytes("%PDF-1.4`nDOCUMENT FICTIF TEST LOGITRACK`n%%EOF"))
            $file.Headers.ContentType = [Net.Http.Headers.MediaTypeHeaderValue]::new('application/pdf')
            $form.Add($file, 'document', 'test.pdf')
            $response = $http.PostAsync("$FleetUrl/api/registrations", $form).GetAwaiter().GetResult()
            if ([int]$response.StatusCode -ne 202) { throw "Carrier registration failed: $([int]$response.StatusCode)" }
            $registration = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult() | ConvertFrom-Json
        } finally { $form.Dispose(); $http.Dispose() }
    } else {
        $response = Invoke-WebRequest -Method Post -Uri "$FleetUrl/api/registrations" -ContentType 'application/json' -Body ($data | ConvertTo-Json) -UseBasicParsing
        if ($response.StatusCode -ne 201) { throw 'Client registration did not return 201.' }
        $registration = $response.Content | ConvertFrom-Json
    }
    $user = @(Invoke-RestMethod "$api/users?email=$email&exact=true" -Headers (Get-AdminHeaders)) | Where-Object {$_.email -eq $email} | Select-Object -First 1
    if (-not $user) { throw 'Registered Keycloak user not found.' }
    $script:users += $user.id
    if ($type -eq 'TRANSPORTEUR') {
        if ($registration.status -ne 'PENDING' -or $user.enabled) { throw 'Carrier must be disabled pending approval.' }
        $denied = $false
        try { Invoke-RestMethod -Method Post $tokenUrl -Body @{grant_type='password';client_id=$clientId;username=$email;password=$password} | Out-Null } catch { $denied = $true }
        if (-not $denied) { throw 'Pending carrier could log in.' }
        $review = Post-Json "$FleetUrl/api/admin/carrier-registrations/$($registration.registrationId)/approve" @{} @{Authorization="Bearer $($admin.Token)"}
        if ($review.status -ne 'APPROVED') { throw 'Approval failed.' }
    } elseif ($registration.status -ne 'ACTIVE') { throw 'Client registration not active.' }
    $token = (Invoke-RestMethod -Method Post $tokenUrl -Body @{grant_type='password';client_id=$clientId;username=$email;password=$password}).access_token
    if ($type -eq 'TRANSPORTEUR') {
        $first = Invoke-RestMethod "$FleetUrl/api/transporteurs/onboarding" -Headers @{Authorization="Bearer $token"}
        $token = (Invoke-RestMethod -Method Post $tokenUrl -Body @{grant_type='password';client_id=$clientId;username=$email;password=$password}).access_token
        $second = Invoke-RestMethod "$FleetUrl/api/transporteurs/onboarding" -Headers @{Authorization="Bearer $token"}
        if (-not $first.vehicleId -or $first.vehicleId -ne $second.vehicleId) { throw 'Vehicle lost after second login.' }
        Write-Output 'Registration passed: pending login denied, admin approval, two logins retain the same vehicle.' | Write-Host
    }
    return @{Id=$user.id;Token=$token}
}

try {
    $clientBody = @{
        clientId = $clientId; protocol = 'openid-connect'; enabled = $true
        publicClient = $true; serviceAccountsEnabled = $false
        standardFlowEnabled = $false; directAccessGrantsEnabled = $true
        fullScopeAllowed = $true
    }
    Post-Json "$api/clients" $clientBody (Get-AdminHeaders) | Out-Null
    $client = @(Invoke-RestMethod -Uri "$api/clients?clientId=$clientId" -Headers (Get-AdminHeaders)) |
        Where-Object { $_.clientId -eq $clientId } | Select-Object -First 1
    if (-not $client) { throw 'Temporary Keycloak client was not created.' }
    $clientUuid = $client.id
    foreach ($audience in @('logitrack-shipment-api', 'logitrack-identity-fleet-api', 'logitrack-dotnet-api')) {
        $mapper = @{
            name = "audience-$audience"; protocol = 'openid-connect'
            protocolMapper = 'oidc-audience-mapper'
            config = @{
                'included.client.audience' = $audience
                'access.token.claim' = 'true'; 'id.token.claim' = 'false'
            }
        }
        Post-Json "$api/clients/$clientUuid/protocol-mappers/models" $mapper (Get-AdminHeaders) | Out-Null
    }

    $fleetAdmin = New-Actor 'admin'
    $client = if ($TestRegistration) { New-RegisteredActor 'CLIENT' $fleetAdmin } else { New-Actor 'client' }
    $otherClient = New-Actor 'client'
    $carrier = if ($TestRegistration) { New-RegisteredActor 'TRANSPORTEUR' $fleetAdmin } else { New-Actor 'transporteur' @('driver') }
    $driver = $carrier
    if ($TestGps) { $otherDriver = New-Actor 'driver' }
    $fleetHeaders = @{ Authorization = "Bearer $(Get-ServiceToken)" }
    $carrierHeaders = @{ Authorization = "Bearer $($carrier.Token)" }
    $plate = "ACTOR-$suffix"
    $registration = if ($TestRegistration) { Invoke-RestMethod "$FleetUrl/api/transporteurs/onboarding" -Headers $carrierHeaders } else { Post-Json "$FleetUrl/api/transporteurs/onboarding" @{
        immatriculation = $plate; capaciteKg = 1000
    } $carrierHeaders }
    if ($registration.subject -ne $carrier.Id -or -not $registration.vehicleId -or
        $registration.immatriculation -ne $plate) {
        throw 'Carrier onboarding did not register the vehicle for the authenticated subject.'
    }
    $driver = $carrier

    $requestBody = @{
        clientUserId = $client.Id; origin = 'Rabat'; destination = 'Casablanca'
        goodsDescription = 'Actor smoke parcel'; weightKg = 100
    }
    Assert-PostStatus 'Carrier cannot create request' "$ShipmentUrl/api/shipments/requests" $requestBody $carrier.Token 403
    $spoofedRequest = $requestBody.Clone(); $spoofedRequest.clientUserId = $otherClient.Id
    Assert-PostStatus 'Client cannot spoof request owner' "$ShipmentUrl/api/shipments/requests" $spoofedRequest $client.Token 403
    $request = Post-Json "$ShipmentUrl/api/shipments/requests" $requestBody @{ Authorization = "Bearer $($client.Token)" }

    $offerUrl = "$ShipmentUrl/api/shipments/requests/$($request.id)/offers"
    $offerBody = @{
        requestId = [string]$request.id; carrierUserId = $carrier.Id
        price = 150; estimatedDeliveryDays = 2
    }
    Assert-PostStatus 'Client cannot create offer' $offerUrl $offerBody $client.Token 403
    $spoofedOffer = $offerBody.Clone(); $spoofedOffer.carrierUserId = $otherClient.Id
    Assert-PostStatus 'Carrier cannot spoof offer owner' $offerUrl $spoofedOffer $carrier.Token 403

    $overweightRequest = Post-Json "$ShipmentUrl/api/shipments/requests" @{
        clientUserId = $client.Id; origin = 'Rabat'; destination = 'Casablanca'
        goodsDescription = 'Overweight smoke parcel'; weightKg = 1001
    } @{ Authorization = "Bearer $($client.Token)" }
    $overweightOfferBody = $offerBody.Clone()
    $overweightOfferBody.requestId = [string]$overweightRequest.id
    Assert-PostStatus 'Carrier offer exceeds vehicle capacity' `
        "$ShipmentUrl/api/shipments/requests/$($overweightRequest.id)/offers" `
        $overweightOfferBody $carrier.Token 409

    $offer = Post-Json $offerUrl $offerBody @{ Authorization = "Bearer $($carrier.Token)" }

    $acceptUrl = "$ShipmentUrl/api/shipments/offers/$($offer.id)/accept"
    $acceptBody = @{}
    Assert-PostStatus 'Carrier cannot accept offer' $acceptUrl $acceptBody $carrier.Token 403
    Assert-PostStatus 'Other client cannot accept offer' $acceptUrl $acceptBody $otherClient.Token 403
    $shipment = Post-Json $acceptUrl $acceptBody @{ Authorization = "Bearer $($client.Token)" }
    if ($shipment.driverUserId -ne $carrier.Id -or $shipment.vehiclePlate -ne $plate) {
        throw 'Accepted offer did not assign the carrier account and its registered vehicle.'
    }
    $missions = Assert-GetStatus 'Carrier reads canonical missions' "$ShipmentUrl/api/shipments/missions" $carrier.Token 200 | ConvertFrom-Json
    if (@($missions.items | Where-Object { $_.shipmentId -eq $shipment.id }).Count -ne 1) {
        throw 'Accepted shipment is absent from carrier missions.'
    }
    Assert-GetStatus 'Client cannot read carrier mission list' "$ShipmentUrl/api/shipments/missions" $client.Token 403 | Out-Null
    $reservation = Invoke-RestMethod -Uri "$FleetUrl/api/reservations/$($shipment.id)" -Headers $fleetHeaders
    if ($shipment.status -ne 'ASSIGNED' -or -not $reservation.id) { throw 'Shipment or Fleet reservation is missing.' }
    if ($TestNotification) {
        $notificationListUrl = "$NotificationUrl/api/notifications?page=0&size=20"
        Assert-GetStatus 'Notifications require a token' $notificationListUrl '' 401 | Out-Null
        $notification = $null
        for ($attempt = 0; $attempt -lt 20 -and -not $notification; $attempt++) {
            $page = Assert-GetStatus 'Assigned driver reads notifications' $notificationListUrl $driver.Token 200 | ConvertFrom-Json
            $notification = @($page.items | Where-Object {
                $_.type -eq 'ShipmentAssigned' -and $_.recipientUserId -eq $driver.Id
            }) | Select-Object -First 1
            if (-not $notification) { Start-Sleep -Seconds 1 }
        }
        if (-not $notification -or -not $notification.sourceEventId) {
            throw 'ShipmentAssigned notification was not delivered to the assigned driver.'
        }
        $clientNotificationPage = $null
        $carrierNotificationPage = $null
        for ($attempt = 0; $attempt -lt 20; $attempt++) {
            $clientNotificationPage = Invoke-RestMethod `
                -Uri "$NotificationUrl/api/notifications?page=0&size=100" `
                -Headers @{ Authorization = "Bearer $($client.Token)" }
            $carrierNotificationPage = Invoke-RestMethod `
                -Uri "$NotificationUrl/api/notifications?page=0&size=100" `
                -Headers @{ Authorization = "Bearer $($carrier.Token)" }
            $clientTypes = @($clientNotificationPage.items | ForEach-Object { $_.type })
            $carrierTypes = @($carrierNotificationPage.items | ForEach-Object { $_.type })
            if (($clientTypes -contains 'ShipmentRequestCreated') -and
                ($clientTypes -contains 'OfferCreated') -and
                ($carrierTypes -contains 'ShipmentRequestCreated') -and
                ($carrierTypes -contains 'OfferAccepted') -and
                ($carrierTypes -contains 'ShipmentAssigned')) {
                break
            }
            Start-Sleep -Seconds 1
        }
        if (($clientTypes -notcontains 'ShipmentRequestCreated') -or
            ($clientTypes -notcontains 'OfferCreated')) {
            throw 'The client did not receive request-created and offer-created notifications.'
        }
        if (($carrierTypes -notcontains 'ShipmentRequestCreated') -or
            ($carrierTypes -notcontains 'OfferAccepted') -or
            ($carrierTypes -notcontains 'ShipmentAssigned')) {
            throw 'The carrier did not receive request, acceptance and mission notifications.'
        }
        Write-Output 'Client receives request and offer notifications; carrier receives request, acceptance and mission notifications.'
        $otherPage = Assert-GetStatus 'Other client reads own notifications' $notificationListUrl $otherClient.Token 200 | ConvertFrom-Json
        if ($otherPage.totalItems -ne 0) { throw 'Another account can see the driver notification.' }
        $readUrl = "$NotificationUrl/api/notifications/$($notification.id)/read"
        try {
            $foreignStatus = [int](Invoke-WebRequest -Method Put -Uri $readUrl `
                -Headers @{ Authorization = "Bearer $($otherClient.Token)" } -UseBasicParsing).StatusCode
        } catch {
            if (-not $_.Exception.Response) { throw }
            $foreignStatus = [int]$_.Exception.Response.StatusCode
        }
        if ($foreignStatus -ne 404) { throw "Other client marked driver notification as read: $foreignStatus." }
        $readStatus = [int](Invoke-WebRequest -Method Put -Uri $readUrl `
            -Headers @{ Authorization = "Bearer $($driver.Token)" } -UseBasicParsing).StatusCode
        if ($readStatus -ne 204) { throw "Assigned driver could not mark notification as read: $readStatus." }
        Write-Output 'Notification smoke passed: driver receives ShipmentAssigned, other account is isolated, read is authorized.'
    }
    if (-not $SkipTracking) {
        if ($TestGps) {
            $gpsUrl = "$TrackingUrl/api/tracking/$($shipment.id)/positions"
            $currentUrl = "$TrackingUrl/api/tracking/$($shipment.id)/current"
            $gpsTime = [DateTimeOffset]::UtcNow
            $gpsBody = @{
                latitude = 33.9716; longitude = -6.8498
                measuredAtUtc = $gpsTime.ToString('o')
            }
            Assert-PostStatus 'GPS before mission start' $gpsUrl $gpsBody $driver.Token 409
            Assert-GetStatus 'Current GPS before mission start' $currentUrl $driver.Token 409 | Out-Null
        }
        Assert-PostStatus 'Assigned driver starts mission' "$TrackingUrl/api/tracking/$($shipment.id)/start" @{} $driver.Token 204
        if ($TestNotification) {
            $startedNotice = $null
            for ($attempt=0; $attempt -lt 20 -and -not $startedNotice; $attempt++) {
                $clientPage = Invoke-RestMethod "$NotificationUrl/api/notifications?page=0&size=100" -Headers @{Authorization="Bearer $($client.Token)"}
                $startedNotice = $clientPage.items | Where-Object { $_.type -eq 'TransportStarted' -and $_.shipmentId -eq $shipment.id }
                if (-not $startedNotice) { Start-Sleep -Seconds 1 }
            }
            if (-not $startedNotice) { throw 'Client did not receive mission-start notification.' }
            Write-Output 'Client receives transport-start notification.'
        }
        if ($TestIncident) {
            $incident = Post-Json "$TrackingUrl/api/incidents" @{
                shipmentId = [string]$shipment.id; type = 'DELAY'
                description = 'Temporary E2E incident smoke test.'
            } @{ Authorization = "Bearer $($driver.Token)" }
            if ($incident.shipmentId -ne [string]$shipment.id -or
                $incident.reportedByDriverUserId -ne $driver.Id -or
                $incident.type -ne 'DELAY') {
                throw 'Incident response does not match the active shipment and driver.'
            }
            $incidentUrl = "$TrackingUrl/api/incidents/$($incident.id)"
            Assert-PostStatus 'Other driver cannot report incident' "$TrackingUrl/api/incidents" @{
                shipmentId = [string]$shipment.id; type = 'DELAY'; description = 'Unauthorized smoke test.'
            } $otherDriver.Token 403
            Assert-GetStatus 'Assigned driver reads reported incident' $incidentUrl $driver.Token 200 | Out-Null
            Assert-GetStatus 'Owning client reads reported incident' $incidentUrl $client.Token 200 | Out-Null
            Assert-GetStatus 'Other client cannot read reported incident' $incidentUrl $otherClient.Token 403 | Out-Null
            Write-Output 'Incident smoke passed: assigned driver reports; only driver and owning client can read.'
        }
        if ($TestGps) {
            if ($TestSignalR) {
                $driverSocket = Open-TrackingSocket $TrackingUrl $driver.Token
                $otherDriverSocket = Open-TrackingSocket $TrackingUrl $otherDriver.Token
            }
            Assert-GetStatus 'Current GPS before first position' $currentUrl $driver.Token 404 | Out-Null
            Assert-PostStatus 'Other driver cannot send GPS' $gpsUrl $gpsBody $otherDriver.Token 403
            Assert-GetStatus 'Other driver cannot read current GPS' $currentUrl $otherDriver.Token 403 | Out-Null
            $invalidGps = $gpsBody.Clone(); $invalidGps.latitude = 91
            Assert-PostStatus 'Invalid GPS latitude' $gpsUrl $invalidGps $driver.Token 400
            Assert-PostStatus 'Assigned driver sends GPS' $gpsUrl $gpsBody $driver.Token 204
            if ($TestSignalR) {
                $message = $null
                for ($i = 0; $i -lt 5 -and -not $message; $i++) {
                    $frame = Receive-SignalRFrame $driverSocket 5000
                    foreach ($part in @($frame.Split([char]30) | Where-Object { $_ })) {
                        $candidate = $part | ConvertFrom-Json
                        if ($candidate.type -eq 1 -and $candidate.target -eq 'PositionUpdated') {
                            $message = $candidate
                            break
                        }
                        if ($candidate.type -ne 6) {
                            throw "Unexpected SignalR message type $($candidate.type)."
                        }
                    }
                }
                if ($message.type -ne 1 -or $message.target -ne 'PositionUpdated' -or
                    $message.arguments[0].shipmentId -ne [string]$shipment.id -or
                    $message.arguments[0].latitude -ne $gpsBody.latitude) {
                    throw 'Assigned driver received an unexpected SignalR message.'
                }
                Write-Output 'Assigned driver received PositionUpdated via SignalR.'
                try {
                    Receive-SignalRFrame $otherDriverSocket 1500 | Out-Null
                    throw 'Other driver received a SignalR message.'
                } catch [OperationCanceledException] {
                    Write-Output 'Other driver received no GPS event.'
                }
            }
            $current = Assert-GetStatus 'Assigned driver reads current GPS' $currentUrl $driver.Token 200 | ConvertFrom-Json
            if ($current.latitude -ne $gpsBody.latitude -or $current.longitude -ne $gpsBody.longitude -or
                [DateTimeOffset]$current.measuredAtUtc -ne $gpsTime) {
                throw 'Current GPS response differs from the accepted position.'
            }
            $olderGps = $gpsBody.Clone()
            $olderGps.measuredAtUtc = $gpsTime.AddMinutes(-1).ToString('o')
            Assert-PostStatus 'Older GPS measurement' $gpsUrl $olderGps $driver.Token 409
        }
        if ($TestGps) {
            if ($TestSignalR) {
                Write-Output 'Actor smoke passed: request, offer, Fleet reservation, mission start, GPS write/read, and authorized SignalR delivery.'
            } else {
                Write-Output 'Actor smoke passed: request, offer, Fleet reservation, mission start, GPS write and current GPS read.'
            }
        } else {
            Write-Output 'Actor smoke passed: request, offer, assignment, Fleet reservation, and mission start.'
        }
    } else {
        Write-Output 'Actor smoke passed: request, offer, assignment, and Fleet reservation.'
    }
} finally {
    if ($driverSocket -is [Net.WebSockets.ClientWebSocket]) { $driverSocket.Dispose() }
    if ($otherDriverSocket -is [Net.WebSockets.ClientWebSocket]) { $otherDriverSocket.Dispose() }
    foreach ($userId in $users) {
        Invoke-RestMethod -Method Delete -Uri "$api/users/$userId" -Headers (Get-AdminHeaders) | Out-Null
    }
    if ($clientUuid) {
        Invoke-RestMethod -Method Delete -Uri "$api/clients/$clientUuid" -Headers (Get-AdminHeaders) | Out-Null
    }
}
