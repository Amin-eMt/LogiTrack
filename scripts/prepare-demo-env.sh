#!/usr/bin/env bash
# Local generated credentials; .env.demo is excluded by .gitignore.
set -euo pipefail
if [[ ! -f .env.demo ]]; then
    command -v openssl >/dev/null || { echo 'openssl is required to generate local demo credentials' >&2; exit 1; }
    umask 077
    {
        for name in DEMO_USER_PASSWORD DEMO_SHIPMENT_SECRET DEMO_TRACKING_SECRET; do
            printf '%s=%s\n' "$name" "$(openssl rand -hex 24)"
        done
    } > .env.demo
fi
