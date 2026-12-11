#!/bin/sh
# Serves the findings exhibit's SonarQube (run.sh, seeded by seed.sh) through the HEART gateway with the sonarqube
# connector: its issues as finding: findings, at http://localhost:8095. The gateway calls SonarQube with the seed's
# token (sonarqube/sonar.env, never printed); clients present finding-token.
#   sonarqube/gateway.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
# shellcheck disable=SC1090
. "$here/sonar.env"
connector="$root/heart/heart-gateway/connectors/sonarqube"
export GATEWAY_CONNECTOR="$connector" UPSTREAM_SPEC="$connector/upstream.openapi.yaml"
export UPSTREAM_URL=http://localhost:9000 UPSTREAM_AUTH=bearer UPSTREAM_TOKEN="$SONAR_TOKEN"
# The gateway keeps only each client token's SHA-256.
HEART_AUTH_BEARER_TOKENS=$(printf '%s' finding-token | shasum -a 256 | cut -d' ' -f1)
export HEART_AUTH_BEARER_TOKENS PORT="${PORT:-8095}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/21.0.12-graal}"
# Where the gateway sends its mapping's lineage when it starts: the exhibit's Marquez (marquez/compose.yaml).
# Set OPENLINEAGE_URL empty to send none; a Marquez that is down is said, and the gateway serves all the same.
export OPENLINEAGE_URL="${OPENLINEAGE_URL-http://localhost:5050}"
exec "$root/heart/heart-gateway/build/install/heart-gateway/bin/heart-gateway"
