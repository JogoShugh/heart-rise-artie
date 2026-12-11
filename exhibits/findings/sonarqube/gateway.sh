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
# GATEWAY_CONNECTOR, when set, is a connector folder to try instead, such as a copy with a change not yet
# committed; its folder's name is the job's name in the lineage.
connector="${GATEWAY_CONNECTOR:-$root/heart/heart-gateway/connectors/sonarqube}"
export GATEWAY_CONNECTOR="$connector" UPSTREAM_SPEC="$connector/upstream.openapi.yaml"
export UPSTREAM_URL=http://localhost:9000 UPSTREAM_AUTH=bearer UPSTREAM_TOKEN="$SONAR_TOKEN"
# The gateway keeps only each client token's SHA-256.
HEART_AUTH_BEARER_TOKENS=$(printf '%s' finding-token | shasum -a 256 | cut -d' ' -f1)
export HEART_AUTH_BEARER_TOKENS PORT="${PORT:-8095}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/21.0.12-graal}"
# Where the gateway sends its mapping's lineage when it starts: the exhibit's Marquez (marquez/compose.yaml).
# Set OPENLINEAGE_URL empty to send none; a Marquez that is down is said, and the gateway serves all the same.
export OPENLINEAGE_URL="${OPENLINEAGE_URL-http://localhost:5050}"
# Where the connector's files are read: on GitHub, at the commit this runs, so Marquez's LOCATION opens the
# mapping as it is now. A commit not yet pushed opens nothing there until it is.
export GATEWAY_CONNECTOR_URL="${GATEWAY_CONNECTOR_URL-https://github.com/JogoShugh/heart-rise-artie/blob/$(git -C "$root" rev-parse HEAD)/heart/heart-gateway/connectors/sonarqube}"
exec "$root/heart/heart-gateway/build/install/heart-gateway/bin/heart-gateway"
