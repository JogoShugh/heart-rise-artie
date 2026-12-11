#!/bin/sh
# Sends each running finding gateway's mapping to Marquez (compose.yaml) again, so its UI shows where every finding
# field comes from: http://localhost:3000. A gateway started with OPENLINEAGE_URL (gateway.sh sets it) sends this
# itself when it starts; this is for one already running, or a Marquez started after it. As the gateway does, it
# sends the job event served at /mappings/finding, then one run of it, START then COMPLETE, under a new run id:
# Marquez 0.50 keeps column lineage only from a run.
#   marquez/post.sh [gateway ...]     defaults: http://localhost:8095 (SonarQube) http://localhost:8096 (Veracode)
set -eu
marquez="${MARQUEZ_URL:-http://localhost:5050}/api/v1/lineage"
run_schema='https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent'
[ $# -gt 0 ] || set -- http://localhost:8095 http://localhost:8096
post() { curl -sS -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' --data @- "$marquez"; }
as_run='.schemaURL = $schema | .eventType = $type | .run = {runId: $run} | .eventTime = (now | todate)'
for gateway in "$@"; do
  event=$(curl -sSf -H "Authorization: Bearer ${GATEWAY_TOKEN:-finding-token}" "$gateway/mappings/finding")
  job=$(printf '%s' "$event" | jq -r '.job.name')
  printf '%s job event %s' "$job" "$(printf '%s' "$event" | post)"
  run=$(uuidgen | tr 'A-Z' 'a-z')
  for type in START COMPLETE; do
    printf ', %s %s' "$type" "$(printf '%s' "$event" |
      jq --arg run "$run" --arg type "$type" --arg schema "$run_schema" "$as_run" | post)"
  done
  echo
done
