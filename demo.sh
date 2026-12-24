#!/usr/bin/env bash
# Local integration: real Keycloak JWT, Fleet reservation and Tracking REST read.
set -euo pipefail
cd "$(dirname "$0")"
for cmd in docker curl jq; do command -v "$cmd" >/dev/null || { echo "$cmd required" >&2; exit 1; }; done
bash scripts/prepare-demo-env.sh
set -a
source .env.demo
set +a
compose() { docker compose --env-file .env.demo -f docker-compose.local.yml "$@"; }
compose up -d --build
wait_for() {
    for ((i=0;i<90;i++)); do
        if curl -fsS --max-time 3 "$1" >/dev/null 2>&1; then return; fi
        sleep 2
    done
    echo "Service unavailable: $1" >&2; exit 1
}
KC=http://localhost:8080/realms/logitrack
FLEET=http://localhost:8081
SHIP=http://localhost:8082
wait_for "$KC/.well-known/openid-configuration"
wait_for "$FLEET/actuator/health"
wait_for "$SHIP/actuator/health"
user_token() {
    printf 'grant_type=password&client_id=demo-cli&username=%s&password=%s&scope=openid' "$1" "$DEMO_USER_PASSWORD" |
        curl -fsS --max-time 15 "$KC/protocol/openid-connect/token" \
            -H 'Content-Type: application/x-www-form-urlencoded' --data-binary @- |
        jq -er '.access_token'
}
service_token() {
    printf 'grant_type=client_credentials&client_id=%s&client_secret=%s' "$1" "$2" |
        curl -fsS --max-time 15 "$KC/protocol/openid-connect/token" \
            -H 'Content-Type: application/x-www-form-urlencoded' --data-binary @- |
        jq -er '.access_token'
}
post() {
    printf '%s' "$3" | curl -fsS --max-time 30 "$1" -H "Authorization: Bearer $2" \
        -H 'Content-Type: application/json' --data-binary @-
}
get() { curl -fsS --max-time 15 "$1" -H "Authorization: Bearer $2"; }
expect_http() {
    local expected=$1 url=$2 token="" actual
    if (( $# >= 3 )); then token=$3; fi
    actual=$(curl -sS --max-time 15 -o /dev/null -w '%{http_code}' "$url" -H "Authorization: Bearer $token")
    [[ "$actual" == "$expected" ]] || { echo "Expected $expected, got $actual: $url" >&2; exit 1; }
    echo "[OK] HTTP $expected: $url"
}
CLIENT_TOKEN=$(user_token client-demo-001)
ADMIN_TOKEN=$(user_token admin-demo-001)
CARRIER_TOKEN=$(user_token carrier-demo-001)
DRIVER_TOKEN=$(user_token driver-demo-001)
TRACKING_TOKEN=$(service_token tracking-service "$DEMO_TRACKING_SECRET")
FLEET_SERVICE_TOKEN=$(service_token shipment-service "$DEMO_SHIPMENT_SECRET")
CLIENT_SUB=$(get "$KC/protocol/openid-connect/userinfo" "$CLIENT_TOKEN" | jq -er '.sub')
CARRIER_SUB=$(get "$KC/protocol/openid-connect/userinfo" "$CARRIER_TOKEN" | jq -er '.sub')
DRIVER_SUB=$(get "$KC/protocol/openid-connect/userinfo" "$DRIVER_TOKEN" | jq -er '.sub')
expect_http 401 "$SHIP/api/shipments/requests"
expect_http 401 "$FLEET/api/vehicules"
expect_http 401 "$SHIP/api/shipments/requests" "$FLEET_SERVICE_TOKEN"
expect_http 401 "$FLEET/api/vehicules" "$TRACKING_TOKEN"
# Release only the reservation from this script's preceding local run.
if [[ -f target/demo-jwt-result.json ]]; then
    OLD_SHIPMENT=$(jq -er '.shipmentId' target/demo-jwt-result.json)
    OLD_STATUS=$(curl -sS --max-time 15 -o /dev/null -w '%{http_code}' -X POST \
        "$FLEET/api/reservations/$OLD_SHIPMENT/release" -H "Authorization: Bearer $FLEET_SERVICE_TOKEN")
    [[ "$OLD_STATUS" == 204 || "$OLD_STATUS" == 404 ]] || { echo "Previous demo release failed: $OLD_STATUS" >&2; exit 1; }
fi
profile() {
    local sub=$1 role=$2 email=$3 found
    found=$(get "$FLEET/api/utilisateurs" "$ADMIN_TOKEN" | jq -r --arg sub "$sub" '.[] | select(.keycloakSub == $sub) | .id')
    if [[ -z "$found" ]]; then
        post "$FLEET/api/utilisateurs" "$ADMIN_TOKEN" \
            "$(jq -nc --arg sub "$sub" --arg role "$role" --arg email "$email" '{keycloakSub:$sub,role:$role,email:$email}')" | jq -er '.id'
    else printf '%s' "$found"; fi
}
CARRIER_PROFILE=$(profile "$CARRIER_SUB" TRANSPORTEUR carrier@demo.invalid)
DRIVER_PROFILE=$(profile "$DRIVER_SUB" CHAUFFEUR driver@demo.invalid)
CARRIER_ID=$(get "$FLEET/api/transporteurs" "$CARRIER_TOKEN" | jq -r --arg id "$CARRIER_PROFILE" '.[] | select(.utilisateurId == $id) | .id')
if [[ -z "$CARRIER_ID" ]]; then
    CARRIER_ID=$(post "$FLEET/api/transporteurs" "$ADMIN_TOKEN" \
        "$(jq -nc --arg id "$CARRIER_PROFILE" '{utilisateurId:$id,nomEntreprise:"Demo Carrier"}')" | jq -er '.id')
fi
DRIVER_ID=$(get "$FLEET/api/chauffeurs" "$CARRIER_TOKEN" | jq -r --arg id "$DRIVER_PROFILE" '.[] | select(.utilisateurId == $id) | .id')
if [[ -z "$DRIVER_ID" ]]; then
    DRIVER_ID=$(post "$FLEET/api/chauffeurs" "$CARRIER_TOKEN" \
        "$(jq -nc --arg uid "$DRIVER_PROFILE" --arg cid "$CARRIER_ID" '{utilisateurId:$uid,transporteurId:$cid,permis:"DEMO",disponible:true}')" | jq -er '.id')
fi
PLATE="DEMO-$(date +%s)"
VEHICLE_ID=$(post "$FLEET/api/vehicules" "$CARRIER_TOKEN" \
    "$(jq -nc --arg cid "$CARRIER_ID" --arg plate "$PLATE" '{transporteurId:$cid,immatriculation:$plate,capaciteKg:1000,disponible:true}')" | jq -er '.id')
REQUEST=$(post "$SHIP/api/shipments/requests" "$CLIENT_TOKEN" \
    "$(jq -nc --arg sub "$CLIENT_SUB" '{clientUserId:$sub,origin:"Casablanca",destination:"Tanger",goodsDescription:"Electronics",weightKg:500}')")
REQUEST_ID=$(jq -er '.id' <<<"$REQUEST")
OFFER=$(post "$SHIP/api/shipments/requests/$REQUEST_ID/offers" "$CARRIER_TOKEN" \
    "$(jq -nc --arg sub "$CARRIER_SUB" --arg id "$REQUEST_ID" '{requestId:$id,carrierUserId:$sub,price:1250,estimatedDeliveryDays:2}')")
OFFER_ID=$(jq -er '.id' <<<"$OFFER")
SHIPMENT=$(post "$SHIP/api/shipments/offers/$OFFER_ID/accept" "$CLIENT_TOKEN" \
    "$(jq -nc --arg oid "$OFFER_ID" --arg sub "$DRIVER_SUB" --arg plate "$PLATE" '{offerId:$oid,driverUserId:$sub,vehiclePlate:$plate}')")
SHIPMENT_ID=$(jq -er '.id' <<<"$SHIPMENT")
jq -e --arg sub "$DRIVER_SUB" '.status == "ASSIGNED" and .driverUserId == $sub' <<<"$SHIPMENT" >/dev/null
RESERVATION=$(get "$FLEET/api/reservations/$SHIPMENT_ID" "$FLEET_SERVICE_TOKEN")
RESERVATION_ID=$(jq -er '.id' <<<"$RESERVATION")
jq -e --arg sid "$SHIPMENT_ID" --arg did "$DRIVER_ID" --arg vid "$VEHICLE_ID" \
    '.shipmentId == $sid and .chauffeurId == $did and .vehiculeId == $vid and .statut == "ACTIVE"' <<<"$RESERVATION" >/dev/null
expect_http 401 "$SHIP/internal/shipments/$SHIPMENT_ID/assignment"
expect_http 403 "$SHIP/internal/shipments/$SHIPMENT_ID/assignment" "$CLIENT_TOKEN"
ASSIGNMENT=$(get "$SHIP/internal/shipments/$SHIPMENT_ID/assignment" "$TRACKING_TOKEN")
jq -e --arg sid "$SHIPMENT_ID" --arg sub "$DRIVER_SUB" \
    '.shipmentId == $sid and .driverUserId == $sub and .status == "ASSIGNED"' <<<"$ASSIGNMENT" >/dev/null
expect_http 404 "$SHIP/internal/shipments/00000000-0000-0000-0000-000000000000/assignment" "$TRACKING_TOKEN"
get "$SHIP/api/shipments/requests/$REQUEST_ID" "$CLIENT_TOKEN" | jq -e '.status == "ACCEPTED"' >/dev/null
get "$SHIP/api/shipments/requests/$REQUEST_ID/offers/$OFFER_ID" "$CARRIER_TOKEN" | jq -e '.status == "ACCEPTED"' >/dev/null
mkdir -p target
jq -n --arg rid "$REQUEST_ID" --arg oid "$OFFER_ID" --arg sid "$SHIPMENT_ID" \
    --arg res "$RESERVATION_ID" --arg sub "$DRIVER_SUB" \
    '{requestId:$rid,offerId:$oid,shipmentId:$sid,reservationId:$res,driverUserId:$sub}' > target/demo-jwt-result.json
cat target/demo-jwt-result.json
echo '[OK] Real JWT, audiences, service account Fleet reservation and Tracking role verified.'
echo '[INFO] RabbitMQ publication is checked separately; .NET consumers are outside this Java demo.'
