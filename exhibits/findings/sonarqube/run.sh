#!/bin/sh
# Starts the findings exhibit's SonarQube (compose.yaml) and waits until it is up.
#   sonarqube/run.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
docker compose -f "$here/compose.yaml" up -d
printf 'SonarQube: starting' >&2
until curl -sf http://localhost:9000/api/system/status | grep -q '"status":"UP"'; do
  printf '.' >&2; sleep 5
done
echo ' up' >&2
