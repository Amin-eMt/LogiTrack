"""Create a local H2 request, offer and assignment with real mobile PKCE tokens.

Requires Keycloak, YARP, Fleet and Shipment. Uses four environment variables:
LOGITRACK_CLIENT_USERNAME, LOGITRACK_CLIENT_PASSWORD,
LOGITRACK_CARRIER_USERNAME and LOGITRACK_CARRIER_PASSWORD.
The carrier must have completed its Fleet vehicle profile. Run once per fresh
H2 database: the accepted shipment reserves that carrier's unique vehicle.
"""

import os

from mobile_auth_smoke import mobile_session


BASE = "http://localhost:5000"


def api(session, token, method, path, payload=None):
    response = session.request(
        method,
        BASE + path,
        headers={"Authorization": f"Bearer {token}"},
        json=payload,
        timeout=30,
    )
    if not response.ok:
        raise RuntimeError(
            f"{method} {path} returned HTTP {response.status_code}: {response.text[:500]}"
        )
    return response.json()


def main():
    client_session, client_token, client_claims = mobile_session(
        os.environ["LOGITRACK_CLIENT_USERNAME"],
        os.environ["LOGITRACK_CLIENT_PASSWORD"],
    )
    carrier_session, carrier_token, carrier_claims = mobile_session(
        os.environ["LOGITRACK_CARRIER_USERNAME"],
        os.environ["LOGITRACK_CARRIER_PASSWORD"],
    )
    request = api(
        client_session,
        client_token,
        "POST",
        "/api/shipments/requests",
        {
            "clientUserId": client_claims["sub"],
            "origin": "Rabat Agdal",
            "destination": "Casablanca Maarif",
            "goodsDescription": "Colis de démonstration",
            "weightKg": 50,
        },
    )
    print("Request created:", request["status"])
    offer = api(
        carrier_session,
        carrier_token,
        "POST",
        f"/api/shipments/requests/{request['id']}/offers",
        {
            "requestId": request["id"],
            "carrierUserId": carrier_claims["sub"],
            "price": 250,
            "estimatedDeliveryDays": 1,
        },
    )
    print("Offer created:", offer["status"])
    shipment = api(
        client_session,
        client_token,
        "POST",
        f"/api/shipments/offers/{offer['id']}/accept",
    )
    print("Shipment assigned:", shipment.get("status"), shipment.get("id"))


if __name__ == "__main__":
    main()
