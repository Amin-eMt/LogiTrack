"""Check LogiTrack HTTP health endpoints. Exit nonzero if any check fails."""
import argparse
import json
import time
import urllib.error
import urllib.request


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gateway", default="http://localhost:5000")
    parser.add_argument("--timeout", type=float, default=5)
    args = parser.parse_args()
    failed = False
    for path in ("/health", "/health/identity-fleet", "/health/shipment",
                 "/health/tracking", "/health/notifications"):
        url = args.gateway.rstrip("/") + path
        start = time.monotonic()
        try:
            with urllib.request.urlopen(url, timeout=args.timeout) as response:
                body = json.loads(response.read())
                status = str(body.get("status", "")).lower()
                ok = response.status == 200 and status in ("healthy", "up")
                print(f"{path}: {'OK' if ok else 'FAIL'} "
                      f"HTTP {response.status} {status} {(time.monotonic()-start)*1000:.0f} ms")
                failed |= not ok
        except (OSError, ValueError, urllib.error.URLError) as error:
            print(f"{path}: FAIL {error}")
            failed = True
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
