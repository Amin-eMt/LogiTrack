"""Provision a dedicated registration client in a local Keycloak realm.

Run explicitly with --apply. The generated secret is written to an ignored file.
"""
import argparse
import getpass
import json
import os
from pathlib import Path
import secrets
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode, urlparse
from urllib.request import Request, urlopen


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", default="http://localhost:8180")
    parser.add_argument("--realm", default="logitrack")
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    parsed = urlparse(args.url)
    if not args.apply or parsed.scheme != "http" or parsed.hostname not in ("localhost", "127.0.0.1", "::1"):
        sys.exit("Usage local uniquement, avec --apply et une URL HTTP loopback.")
    if not args.realm.replace("-", "").isalnum():
        sys.exit("Nom de realm invalide.")
    output = Path(".env.registration")
    if output.exists():
        sys.exit(".env.registration existe déjà. Aucun changement effectué.")
    base = args.url.rstrip("/")
    realm = quote(args.realm, safe="")
    username = os.environ.get("REGISTRATION_BOOTSTRAP_ADMIN_USER")
    if not username:
        username = input("Administrateur Keycloak [admin] : ").strip() or "admin"
    password = os.environ.get("REGISTRATION_BOOTSTRAP_ADMIN_PASSWORD") or getpass.getpass(
        "Mot de passe administrateur Keycloak : ")

    def call(method, path, token=None, data=None, form=False):
        headers = {}
        if token:
            headers["Authorization"] = "Bearer " + token
        if data is not None:
            headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
            data = (urlencode(data) if form else json.dumps(data)).encode()
        with urlopen(Request(base + path, data=data, headers=headers, method=method), timeout=15) as response:
            body = response.read()
            return (json.loads(body) if body else None), response.headers

    created_id = None
    token = None
    admin = "/admin/realms/" + realm
    try:
        auth, _ = call("POST", "/realms/master/protocol/openid-connect/token", data={
            "grant_type": "password", "client_id": "admin-cli", "username": username, "password": password,
        }, form=True)
        token = auth["access_token"]
        client_id = "logitrack-registration"
        matches, _ = call("GET", admin + "/clients?" + urlencode({"clientId": client_id}), token)
        if matches:
            sys.exit("Le client existe déjà. Aucun secret n’a été modifié.")
        secret = secrets.token_urlsafe(48)
        _, headers = call("POST", admin + "/clients", token, {
            "clientId": client_id, "protocol": "openid-connect", "publicClient": False,
            "serviceAccountsEnabled": True, "standardFlowEnabled": False,
            "directAccessGrantsEnabled": False, "fullScopeAllowed": True, "secret": secret,
        })
        created_id = headers["Location"].rstrip("/").split("/")[-1]
        # Recent Keycloak versions require this scope for Admin REST tokens.
        scopes, _ = call("GET", admin + "/client-scopes", token)
        admin_scope = next((scope for scope in scopes if scope["name"] == "kc-admin-api"), None)
        if admin_scope:
            call("PUT", admin + "/clients/" + created_id + "/default-client-scopes/" + admin_scope["id"], token)
        account, _ = call("GET", admin + "/clients/" + created_id + "/service-account-user", token)
        managers, _ = call("GET", admin + "/clients?" + urlencode({"clientId": "realm-management"}), token)
        management_id = managers[0]["id"]
        roles = []
        for name in ("manage-users", "view-realm"):
            role, _ = call("GET", admin + "/clients/" + management_id + "/roles/" + name, token)
            roles.append(role)
        call("POST", admin + "/users/" + account["id"] + "/role-mappings/clients/" + management_id, token, roles)
        fd = os.open(output, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, "w", encoding="utf-8") as file:
            file.write("REGISTRATION_ENABLED=true\n")
            file.write("REGISTRATION_KEYCLOAK_BASE_URL=" + base + "\n")
            file.write("REGISTRATION_CLIENT_ID=" + client_id + "\n")
            file.write("REGISTRATION_CLIENT_SECRET=" + secret + "\n")
            file.write("REGISTRATION_KEYCLOAK_REALM=" + args.realm + "\n")
        print("Client local créé. Configuration écrite dans .env.registration.")
    except (HTTPError, URLError, OSError, ValueError, KeyError, IndexError):
        if created_id and token:
            try:
                call("DELETE", admin + "/clients/" + created_id, token)
            except (HTTPError, URLError, OSError, ValueError):
                print("Nettoyage du client créé à vérifier dans Keycloak.", file=sys.stderr)
        sys.exit("Configuration impossible. Vérifiez Keycloak et les droits administrateur.")


if __name__ == "__main__":
    main()
