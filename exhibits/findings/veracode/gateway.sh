#!/bin/sh
# Serves a Veracode application's findings through the HEART gateway with the veracode connector, as finding:
# findings, at http://localhost:8096. VERACODE_URL is the application's address: the stand-in (standin.jsh, the
# test suite's VeracodeUpstream on port 9100) by default; real Veracode needs request signing the gateway lacks yet.
# Clients present finding-token.
#   veracode/gateway.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
connector="$root/heart/heart-gateway/connectors/veracode"
export GATEWAY_CONNECTOR="$connector" UPSTREAM_SPEC="$connector/upstream.openapi.yaml"
export UPSTREAM_URL="${VERACODE_URL:-http://localhost:9100/appsec/v2/applications/f3b7c2a0-5d1e-4c8a-9b6f-2e4d8a1c7b90}"
export UPSTREAM_AUTH=none
HEART_AUTH_BEARER_TOKENS=$(printf '%s' finding-token | shasum -a 256 | cut -d' ' -f1)
export HEART_AUTH_BEARER_TOKENS PORT="${PORT:-8096}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/21.0.12-graal}"
exec "$root/heart/heart-gateway/build/install/heart-gateway/bin/heart-gateway"
