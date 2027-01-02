"""Local-only LogiTrack business smoke test. See docs/devops/smoke-test.md."""
import argparse
import json
import os
from pathlib import Path
import queue
import secrets
import subprocess
import sys
import threading
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlparse
from urllib.request import HTTPRedirectHandler, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


HTTP = build_opener(NoRedirect)


def local_url(value):
    parsed = urlparse(value)
    if (parsed.scheme != "http" or parsed.hostname not in ("localhost", "127.0.0.1", "::1")
            or parsed.username or parsed.password or parsed.query or parsed.fragment):
        raise ValueError("Seules les URL HTTP locales sans identifiants sont autorisées")
    return value.rstrip("/")


def call(method, url, token=None, body=None, form=False, raw=None, content_type=None, expected=(200,)):
    headers = {}
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        content_type = "application/x-www-form-urlencoded" if form else "application/json"
        raw = (urlencode(body) if form else json.dumps(body)).encode()
    if content_type:
        headers["Content-Type"] = content_type
    try:
        with HTTP.open(Request(url, data=raw, headers=headers, method=method), timeout=40) as response:
            status, data = response.status, response.read()
    except HTTPError as error:
        status, data = error.code, b""
    # Never log request bodies, headers, credentials or response bodies.
    print(f"{method} {url.split('?')[0]} HTTP {status}", flush=True)
    if status not in expected:
        raise RuntimeError(f"HTTP {status}, attendu {expected}")
    return json.loads(data) if data else None


def multipart(registration):
    boundary = "LogiTrack" + secrets.token_hex(12)
    prefix = (f'--{boundary}\r\nContent-Disposition: form-data; name="registration"\r\n'
              'Content-Type: application/json\r\n\r\n').encode()
    document = (f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="document"; '
                'filename="synthetic.pdf"\r\nContent-Type: application/pdf\r\n\r\n').encode()
    return (prefix + json.dumps(registration).encode() + document
            + b"%PDF-1.4\nSynthetic test document\n%%EOF"
            + f"\r\n--{boundary}--\r\n".encode()), "multipart/form-data; boundary=" + boundary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--allow-local-writes", action="store_true",
                        help="Autoriser la création de données fictives dans l'environnement local")
    args = parser.parse_args()
    if not args.allow_local_writes:
        parser.error("--allow-local-writes est requis")
    gateway = local_url(os.getenv("LOGITRACK_GATEWAY_URL", "http://127.0.0.1:5000"))
    keycloak = local_url(os.getenv("LOGITRACK_KEYCLOAK_URL", "http://127.0.0.1:8180"))
    fleet = local_url(os.getenv("LOGITRACK_FLEET_VERIFY_URL", "http://127.0.0.1:18081"))
    required = ("SMOKE_KEYCLOAK_ADMIN_USER", "SMOKE_KEYCLOAK_ADMIN_PASSWORD", "DEMO_SHIPMENT_SECRET")
    if any(not os.getenv(name) for name in required):
        raise RuntimeError("Variables requises : " + ", ".join(required))
    realm = keycloak + "/realms/logitrack"
    admin = keycloak + "/admin/realms/logitrack"
    suffix = secrets.token_hex(6)
    client_name = "smoke-" + suffix
    password = secrets.token_urlsafe(32)
    admin_email = "smoke-admin-" + suffix + "@example.invalid"
    client_email = "smoke-client-" + suffix + "@example.invalid"
    carrier_email = "smoke-carrier-" + suffix + "@example.invalid"
    plate = "SM-" + suffix.upper()

    def master_token():
        return call("POST", keycloak + "/realms/master/protocol/openid-connect/token", body={
            "grant_type": "password", "client_id": "admin-cli",
            "username": os.environ[required[0]], "password": os.environ[required[1]]}, form=True)["access_token"]

    def login(email):
        return call("POST", realm + "/protocol/openid-connect/token", body={
            "grant_type": "password", "client_id": client_name, "username": email,
            "password": password, "scope": "openid email profile"}, form=True)["access_token"]

    token = master_token()
    temporary_client_id = temporary_admin_id = None
    try:
        audiences = ("logitrack-dotnet-api", "logitrack-shipment-api", "logitrack-identity-fleet-api")
        mappers = [{"name": audience, "protocol": "openid-connect",
                    "protocolMapper": "oidc-audience-mapper",
                    "config": {"included.client.audience": audience, "access.token.claim": "true",
                               "id.token.claim": "false"}} for audience in audiences]
        call("POST", admin + "/clients", token, {
            "clientId": client_name, "protocol": "openid-connect", "publicClient": True,
            "directAccessGrantsEnabled": True, "standardFlowEnabled": False,
            "protocolMappers": mappers}, expected=(201,))
        temporary_client_id = call("GET", admin + "/clients?" + urlencode({"clientId": client_name}), token)[0]["id"]
        call("POST", admin + "/users", token, {
            "username": admin_email, "email": admin_email, "enabled": True, "emailVerified": True,
            "firstName": "Smoke", "lastName": "Admin",
            "credentials": [{"type": "password", "value": password, "temporary": False}]}, expected=(201,))
        temporary_admin_id = call("GET", admin + "/users?" + urlencode(
            {"username": admin_email, "exact": "true"}), token)[0]["id"]
        role = call("GET", admin + "/roles/admin", token)
        call("POST", admin + "/users/" + temporary_admin_id + "/role-mappings/realm",
             token, [role], expected=(204,))

        result = call("POST", gateway + "/api/registrations", body={
            "nom": "Smoke", "prenom": "Client", "email": client_email, "password": password,
            "type": "CLIENT"}, expected=(201,))
        if (result["role"], result["status"]) != ("CLIENT", "ACTIVE"):
            raise RuntimeError("État client inattendu")
        raw, content_type = multipart({"nom": "Smoke", "prenom": "Transporteur",
            "email": carrier_email, "password": password, "type": "TRANSPORTEUR",
            "immatriculation": plate, "capaciteKg": 1000})
        result = call("POST", gateway + "/api/registrations", raw=raw, content_type=content_type, expected=(202,))
        if (result["role"], result["status"]) != ("TRANSPORTEUR", "PENDING"):
            raise RuntimeError("État transporteur inattendu")
        admin_token = login(admin_email)
        call("POST", gateway + "/api/admin/carrier-registrations/" + result["registrationId"] + "/approve",
             admin_token, {})
        carrier = login(carrier_email)
        identity = call("GET", realm + "/protocol/openid-connect/userinfo", carrier)
        profile = call("GET", gateway + "/api/transporteurs/onboarding", carrier)
        if (profile["subject"] != identity["sub"] or profile["immatriculation"] != plate
                or not profile["carrierId"] or not profile["vehicleId"]):
            raise RuntimeError("Profil Fleet incohérent")
        client = login(client_email)
        client_info = call("GET", realm + "/protocol/openid-connect/userinfo", client)
        demand = call("POST", gateway + "/api/shipments/requests", client, {
            "clientUserId": client_info["sub"], "origin": "Casablanca", "destination": "Tanger",
            "goodsDescription": "Smoke test", "weightKg": 500})
        offer = call("POST", gateway + "/api/shipments/requests/" + demand["id"] + "/offers", carrier, {
            "requestId": demand["id"], "carrierUserId": identity["sub"], "price": 1250,
            "estimatedDeliveryDays": 2})
        shipment = call("POST", gateway + "/api/shipments/offers/" + offer["id"] + "/accept", client, {})
        if shipment["status"] != "ASSIGNED" or shipment["driverUserId"] != identity["sub"]:
            raise RuntimeError("Affectation incohérente")
        shipment_id = shipment["id"]
        service = call("POST", realm + "/protocol/openid-connect/token", body={
            "grant_type": "client_credentials", "client_id": "shipment-service",
            "client_secret": os.environ["DEMO_SHIPMENT_SECRET"]}, form=True)["access_token"]
        reservation = call("GET", fleet + "/api/reservations/" + shipment_id, service)
        if reservation["shipmentId"] != shipment_id or reservation["statut"] != "ACTIVE" or not reservation["id"]:
            raise RuntimeError("Réservation Fleet incohérente")
        call("POST", gateway + "/api/tracking/" + shipment_id + "/start", carrier, {}, expected=(200, 204))
        listener = subprocess.Popen(["node", str(Path(__file__).with_name("smoke-signalr.cjs"))],
                                    stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
        try:
            listener.stdin.write(json.dumps({"url": gateway, "token": client, "shipmentId": shipment_id}) + "\n")
            listener.stdin.flush()
            ready = queue.Queue()
            threading.Thread(target=lambda: ready.put(listener.stdout.readline()), daemon=True).start()
            if ready.get(timeout=30).strip() != "READY":
                raise RuntimeError("Connexion SignalR indisponible")
            call("POST", gateway + "/api/tracking/" + shipment_id + "/positions", carrier, {
                "latitude": 33.57, "longitude": -7.59,
                "measuredAtUtc": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())}, expected=(200, 201, 204))
            output, _ = listener.communicate(timeout=35)
            if listener.returncode or "POSITION_RECEIVED" not in output:
                raise RuntimeError("Position SignalR non reçue")
        finally:
            if listener.poll() is None:
                listener.kill()
                listener.wait()
        for _ in range(40):
            notifications = call("GET", gateway + "/api/notifications", carrier)
            if any(n.get("type") == "ShipmentAssigned" and n.get("shipmentId") == shipment_id
                   for n in notifications["items"]):
                break
            time.sleep(1)
        else:
            raise RuntimeError("Notification ShipmentAssigned absente")
        print("Parcours complet réussi", flush=True)
    finally:
        # Only remove the temporary Keycloak fixtures created by this run.
        if temporary_admin_id or temporary_client_id:
            cleanup_token = master_token()
            try:
                if temporary_admin_id:
                    call("DELETE", admin + "/users/" + temporary_admin_id, cleanup_token, expected=(204,))
            finally:
                if temporary_client_id:
                    call("DELETE", admin + "/clients/" + temporary_client_id, cleanup_token, expected=(204,))


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, ValueError, KeyError, URLError, OSError, queue.Empty, subprocess.TimeoutExpired) as error:
        print("Échec du smoke test : " + str(error), file=sys.stderr)
        sys.exit(1)
