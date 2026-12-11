#!/bin/sh
# Serves a Veracode application's findings through the HEART gateway with the veracode connector, as finding:
# findings, at http://localhost:8096. VERACODE_URL is the application's address: the stand-in (standin.jsh, the
# test suite's VeracodeUpstream on port 9100) by default; real Veracode needs request signing the gateway lacks yet.
# Clients present finding-token.
#   veracode/gateway.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
# GATEWAY_CONNECTOR, when set, is a connector folder to try instead, such as a copy with a change not yet
# committed; its folder's name is the job's name in the lineage.
connector="${GATEWAY_CONNECTOR:-$root/heart/heart-gateway/connectors/veracode}"
export GATEWAY_CONNECTOR="$connector" UPSTREAM_SPEC="$connector/upstream.openapi.yaml"
export UPSTREAM_URL="${VERACODE_URL:-http://localhost:9100/appsec/v2/applications/f3b7c2a0-5d1e-4c8a-9b6f-2e4d8a1c7b90}"
export UPSTREAM_AUTH=none
HEART_AUTH_BEARER_TOKENS=$(printf '%s' finding-token | shasum -a 256 | cut -d' ' -f1)
export HEART_AUTH_BEARER_TOKENS PORT="${PORT:-8096}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/21.0.12-graal}"
# Where the gateway sends its mapping's lineage when it starts: the exhibit's Marquez (marquez/compose.yaml).
# Set OPENLINEAGE_URL empty to send none; a Marquez that is down is said, and the gateway serves all the same.
export OPENLINEAGE_URL="${OPENLINEAGE_URL-http://localhost:5050}"
# Where the connector's files are read: on GitHub, at the commit this runs, so Marquez's LOCATION opens the
# mapping as it is now. A commit not yet pushed opens nothing there until it is.
export GATEWAY_CONNECTOR_URL="${GATEWAY_CONNECTOR_URL-https://github.com/JogoShugh/heart-rise-artie/blob/$(git -C "$root" rev-parse HEAD)/heart/heart-gateway/connectors/veracode}"
exec "$root/heart/heart-gateway/build/install/heart-gateway/bin/heart-gateway"
