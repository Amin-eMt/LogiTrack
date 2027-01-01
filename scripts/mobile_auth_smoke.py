"""Local OIDC smoke test using a real mobile PKCE token.

Requires Python with requests. Set LOGITRACK_TEST_ROLE (client or carrier),
LOGITRACK_TEST_USERNAME and LOGITRACK_TEST_PASSWORD in the process environment.
Never prints credentials or tokens.
"""

import base64
import hashlib
import json
import os
import secrets
from html.parser import HTMLParser
from urllib.parse import parse_qs, urlparse

import requests


class LoginForm(HTMLParser):
    def __init__(self):
        super().__init__()
        self.action = None
        self.fields = {}
        self.in_form = False

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "form" and attrs.get("id") == "kc-form-login":
            self.in_form = True
            self.action = attrs.get("action")
        elif self.in_form and tag == "input" and attrs.get("name"):
            self.fields[attrs["name"]] = attrs.get("value", "")

    def handle_endtag(self, tag):
        if tag == "form":
            self.in_form = False


def mobile_session(username, password):
    issuer = "http://localhost:8180/realms/logitrack"
    redirect = "com.logitrack.mobile:/oauth2redirect"
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    session = requests.Session()
    response = session.get(
        f"{issuer}/protocol/openid-connect/auth",
        params={"client_id": "logitrack-mobile", "redirect_uri": redirect,
                "response_type": "code", "scope": "openid profile email",
                "code_challenge": challenge, "code_challenge_method": "S256",
                "state": secrets.token_urlsafe(16), "prompt": "login"},
        timeout=15,
    )
    response.raise_for_status()
    form = LoginForm()
    form.feed(response.text)
    if not form.action:
        raise RuntimeError("Keycloak login form was not found")
    # Keycloak marks localhost development cookies Secure; requests does not
    # apply browsers' localhost exception for HTTP.
    for cookie in session.cookies:
        cookie.secure = False
    fields = dict(form.fields)
    fields.update(username=username, password=password)
    response = session.post(form.action, data=fields, allow_redirects=False, timeout=15)
    location = response.headers.get("Location", "")
    code = parse_qs(urlparse(location).query).get("code", [None])[0]
    if not code:
        raise RuntimeError(f"Keycloak login did not return an authorization code (HTTP {response.status_code})")
    token_response = session.post(
        f"{issuer}/protocol/openid-connect/token",
        data={"grant_type": "authorization_code", "client_id": "logitrack-mobile",
              "redirect_uri": redirect, "code": code, "code_verifier": verifier},
        timeout=15,
    )
    token_response.raise_for_status()
    access_token = token_response.json()["access_token"]
    encoded_claims = access_token.split(".")[1]
    claims = json.loads(base64.urlsafe_b64decode(encoded_claims + "=" * (-len(encoded_claims) % 4)))
    return session, access_token, claims


def main():
    role = os.environ["LOGITRACK_TEST_ROLE"]
    if role not in ("client", "carrier"):
        raise ValueError("LOGITRACK_TEST_ROLE must be client or carrier")
    session, access_token, claims = mobile_session(
        os.environ["LOGITRACK_TEST_USERNAME"],
        os.environ["LOGITRACK_TEST_PASSWORD"],
    )
    print("issuer:", claims.get("iss"))
    print("audiences:", claims.get("aud"))
    print("roles:", claims.get("realm_access", {}).get("roles"))
    expected_audience = "logitrack-shipment-api" if role == "client" else "logitrack-identity-fleet-api"
    if expected_audience not in claims.get("aud", []):
        raise RuntimeError(f"Missing expected audience: {expected_audience}")
    headers = {"Authorization": f"Bearer {access_token}"}
    subject = claims["sub"]
    path = f"/api/shipments/requests/client/{subject}" if role == "client" else "/api/transporteurs/onboarding"
    for base in ("http://localhost:5000", "http://localhost:18082" if role == "client" else "http://localhost:18081"):
        result = session.get(base + path, headers=headers, timeout=15)
        print(base, path, result.status_code, result.headers.get("WWW-Authenticate", ""))
        if result.status_code == 401:
            raise RuntimeError(f"JWT rejected by {base}")


if __name__ == "__main__":
    main()
