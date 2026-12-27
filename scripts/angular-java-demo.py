"""Run the Angular development profile with the local Java demo stack."""
import json
import os
import secrets
import subprocess
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
os.chdir(root)
project = "logitrack-angular-" + secrets.token_hex(4)
realm = json.loads(Path("keycloak/realm-export.json").read_text(encoding="utf-8"))
web = json.loads(Path("infrastructure/keycloak/logitrack-realm.json").read_text(encoding="utf-8-sig"))
client = next(c for c in web["clients"] if c["clientId"] == "logitrack-web")
demo = next(c for c in realm["clients"] if c["clientId"] == "demo-cli")
client["protocolMappers"] = demo["protocolMappers"]
client["defaultClientScopes"] = demo["defaultClientScopes"]
realm["clients"].append(client)

with tempfile.TemporaryDirectory() as directory:
    config = Path(directory) / "realm.json"
    config.write_text(json.dumps(realm), encoding="utf-8")
    override = Path(directory) / "compose.json"
    services = {
        "keycloak": {"volumes": [f"{config.as_posix()}:/opt/keycloak/data/import/logitrack-realm.json:ro"]},
        "rabbitmq": {"user": "999:999"},
    }
    if os.getenv("LOGITRACK_DEMO_IMAGES"):
        for service in ("identity-fleet-service", "shipment-service"):
            services[service] = {"image": f"{os.environ['LOGITRACK_DEMO_IMAGES']}-{service}:latest"}
    override.write_text(json.dumps({"services": services}), encoding="utf-8")
    compose = ["docker", "compose", "-p", project, "--env-file", ".env.demo",
               "-f", "docker-compose.local.yml", "-f", str(override)]
    bash = os.environ.get("GIT_BASH", r"C:\Program Files\Git\bin\bash.exe" if os.name == "nt" else "bash")
    subprocess.run([bash, "scripts/prepare-demo-env.sh"], check=True)
    if subprocess.check_output([*compose, "ps", "-aq"]).strip():
        raise SystemExit("Le projet Docker de test existe déjà.")
    try:
        build = "--no-build" if os.getenv("LOGITRACK_DEMO_IMAGES") else "--build"
        subprocess.run([*compose, "up", "-d", build], check=True)
        subprocess.run([bash, "demo.sh", "--fleet-only"], check=True)
        subprocess.run(["node", "node_modules/@angular/cli/bin/ng.js", "serve",
                        "--configuration", "java-local", "--host", "localhost"],
                       cwd="frontend/web-angular", check=True)
    finally:
        subprocess.run([*compose, "down", "--volumes"], check=True)
