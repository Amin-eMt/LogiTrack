"""Check LogiTrack service health through the local YARP gateway."""
import argparse
from datetime import datetime, timezone
import json
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlparse
from urllib.request import HTTPRedirectHandler, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


HTTP = build_opener(NoRedirect)
PATHS = ("/health", "/health/identity-fleet", "/health/shipment",
         "/health/tracking", "/health/notifications")


def check(base, path):
    start = time.monotonic()
    status = None
    healthy = False
    try:
        with HTTP.open(base + path, timeout=5) as response:
            status = response.status
            payload = json.loads(response.read(65536))
            healthy = status == 200 and str(payload.get("status", "")).lower() in ("up", "healthy")
    except HTTPError as error:
        status = error.code
    except (URLError, OSError, ValueError, AttributeError):
        pass
    return {"path": path, "httpStatus": status, "healthy": healthy,
            "latencyMs": round((time.monotonic() - start) * 1000)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gateway", default="http://127.0.0.1:5000")
    parser.add_argument("--interval", type=int, default=0, help="Seconds between checks, 0 for one check")
    parser.add_argument("--count", type=int, default=0, help="Number of checks, 0 for unlimited")
    args = parser.parse_args()
    url = urlparse(args.gateway)
    if (url.scheme != "http" or url.hostname not in ("localhost", "127.0.0.1", "::1")
            or url.username or url.password or url.query or url.fragment or url.path not in ("", "/")
            or args.interval < 0 or args.count < 0):
        parser.error("Utiliser une URL HTTP locale et des nombres positifs ou nuls")
    failed = False
    iteration = 0
    try:
        while True:
            results = [check(args.gateway.rstrip("/"), path) for path in PATHS]
            failed |= not all(item["healthy"] for item in results)
            print(json.dumps({"timestampUtc": datetime.now(timezone.utc).isoformat(),
                              "services": results}), flush=True)
            iteration += 1
            if not args.interval or (args.count and iteration >= args.count):
                break
            time.sleep(args.interval)
    except KeyboardInterrupt:
        return 130
    return int(failed)


if __name__ == "__main__":
    sys.exit(main())
