import json
import os
import secrets
import socket
import subprocess
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
for service in ("identity-fleet-service", "shipment-service"):
    jar = ROOT / "backend/java" / service / "target" / (service + "-0.0.1-SNAPSHOT.jar")
    if not jar.is_file():
        raise SystemExit(f"Build {service} with Maven before running this check.")
(ROOT / "target").mkdir(exist_ok=True)
name = "logitrack-pg-check-" + secrets.token_hex(4)
password = secrets.token_hex(24)
env = {**os.environ, "POSTGRES_USER": "logitrack_test",
       "POSTGRES_PASSWORD": password, "POSTGRES_DB": "logitrack_test"}
processes = []
logs = []
container = False
flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0

def command(*args):
    return subprocess.run(args, env=env, capture_output=True, text=True,
                          creationflags=flags)

def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]

def request(port, path, body=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(f"http://127.0.0.1:{port}{path}", data=data,
                                 headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=15) as response:
            raw = response.read()
            return response.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as exc:
        return exc.code, None

def check(port, path, body):
    status, result = request(port, path, body)
    if status != 200:
        raise RuntimeError(f"{path}: HTTP {status}")
    return result

try:
    p = command("docker", "run", "--rm", "-d", "--name", name,
                "-p", "127.0.0.1::5432", "-e", "POSTGRES_USER",
                "-e", "POSTGRES_PASSWORD", "-e", "POSTGRES_DB",
                "postgis/postgis:16-3.4")
    if p.returncode:
        raise RuntimeError("Docker PostgreSQL startup failed")
    container = True
    for _ in range(90):
        if command("docker", "exec", name, "pg_isready", "-h", "127.0.0.1", "-p", "5432", "-U", "logitrack_test").returncode == 0:
            break
        time.sleep(2)
    else:
        raise RuntimeError("PostgreSQL readiness timeout")
    port = command("docker", "port", name, "5432/tcp").stdout.strip().rsplit(":", 1)[1]
    fleet, shipment = free_port(), free_port()
    while shipment == fleet:
        shipment = free_port()
    # Do not inherit application configuration that could point to a shared database.
    system_env = {key: os.environ[key] for key in
                  ("PATH", "JAVA_HOME", "SystemRoot", "WINDIR", "TEMP", "TMP", "USERPROFILE", "HOME")
                  if key in os.environ}
    base = {**system_env, "DATASOURCE_URL": f"jdbc:postgresql://127.0.0.1:{port}/logitrack_test",
            "DATASOURCE_USERNAME": "logitrack_test", "DATASOURCE_PASSWORD": password,
            "FLYWAY_ENABLED": "true", "KEYCLOAK_ENABLED": "false",
            "RABBITMQ_HOST": "127.0.0.1", "RABBITMQ_PORT": "1",
            "SERVER_ADDRESS": "127.0.0.1", "FLEET_RESERVATION_ENABLED": "true",
            "FLEET_RESERVATION_BASE_URL": f"http://127.0.0.1:{fleet}"}
    for service, service_port in [("identity-fleet-service", fleet), ("shipment-service", shipment)]:
        log = open(ROOT / "target" / (service + "-postgres-check.log"), "w", encoding="utf-8")
        logs.append(log)
        jar = ROOT / "backend/java" / service / "target" / (service + "-0.0.1-SNAPSHOT.jar")
        process = subprocess.Popen(["java", "-jar", str(jar)], stdout=log, stderr=subprocess.STDOUT,
                                   env={**base, "SERVER_PORT": str(service_port)}, creationflags=flags)
        processes.append(process)
        for _ in range(120):
            if process.poll() is not None:
                raise RuntimeError(service + " startup failed; inspect local log")
            try:
                if request(service_port, "/actuator/health")[0] == 200:
                    break
            except (OSError, ValueError):
                pass
            time.sleep(2)
        else:
            raise RuntimeError(service + " readiness timeout")
        print(service + " PostgreSQL ready")
    user = check(fleet, "/api/utilisateurs", {"keycloakSub": "carrier-pg", "email": "carrier@pg.invalid", "role": "TRANSPORTEUR"})
    print("Carrier profile created")
    carrier = check(fleet, "/api/transporteurs", {"utilisateurId": user["id"], "nomEntreprise": "PG Test"})
    driver = check(fleet, "/api/utilisateurs", {"keycloakSub": "driver-pg", "email": "driver@pg.invalid", "role": "CHAUFFEUR"})
    check(fleet, "/api/chauffeurs", {"utilisateurId": driver["id"], "transporteurId": carrier["id"], "permis": "CE"})
    print("Driver profile created")
    check(fleet, "/api/vehicules", {"transporteurId": carrier["id"], "immatriculation": "PG-TEST", "capaciteKg": 1000})
    driver2 = check(fleet, "/api/utilisateurs", {"keycloakSub": "driver-pg-2", "email": "driver2@pg.invalid", "role": "CHAUFFEUR"})
    check(fleet, "/api/chauffeurs", {"utilisateurId": driver2["id"], "transporteurId": carrier["id"]})
    check(fleet, "/api/vehicules", {"transporteurId": carrier["id"], "immatriculation": "PG-TEST-2", "capaciteKg": 1000})
    for path in ("/api/chauffeurs/transporteur/", "/api/vehicules/transporteur/"):
        status, items = request(fleet, path + carrier["id"])
        if status != 200 or len(items) != 2:
            raise RuntimeError(f"{path}: expected two resources, HTTP {status}")
    req = check(shipment, "/api/shipments/requests", {"clientUserId": "client-pg", "origin": "A", "destination": "B", "goodsDescription": "Test", "weightKg": 100})
    offer = check(shipment, "/api/shipments/requests/" + req["id"] + "/offers",
                  {"requestId": req["id"], "carrierUserId": "carrier-pg", "price": 100, "estimatedDeliveryDays": 1})
    result = check(shipment, "/api/shipments/offers/" + offer["id"] + "/accept",
                   {"driverUserId": "driver-pg", "vehiclePlate": "PG-TEST"})
    if result.get("status") != "ASSIGNED":
        raise RuntimeError("Unexpected shipment status")
    print("PostgreSQL migrations and Shipment to Fleet assignment passed")
finally:
    for process in reversed(processes):
        process.terminate()
        try:
            process.wait(timeout=15)
        except subprocess.TimeoutExpired:
            process.kill()
    for log in logs:
        log.close()
    if container:
        command("docker", "stop", name)
