#!/bin/sh
# Sends each finding gateway's mapping to Marquez (compose.yaml), so its UI shows where every finding field comes
# from: http://localhost:3000. A gateway serves its mapping at /mappings/finding as an OpenLineage JobEvent, lineage
# known by design. Marquez 0.50 draws the job's datasets from that alone, but keeps column lineage only from a run,
# and reads how a field is made only from the facet's older transformationType and transformationDescription. So
# this sends the same lineage once more as one run, START then COMPLETE, under a new run id, each field's how
# copied into those older members.
#   marquez/post.sh [gateway ...]     defaults: http://localhost:8095 (SonarQube) http://localhost:8096 (Veracode)
set -eu
marquez="${MARQUEZ_URL:-http://localhost:5050}/api/v1/lineage"
run_schema='https://openlineage.io/spec/2-0-2/OpenLineage.json#/$defs/RunEvent'
[ $# -gt 0 ] || set -- http://localhost:8095 http://localhost:8096
post() { curl -sS -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' --data @- "$marquez"; }
as_run='.schemaURL = $schema | .eventType = $type | .run = {runId: $run} | .eventTime = (now | todate)
  | .outputs[0].facets.columnLineage.fields |= map_values(. + {
      transformationType: .inputFields[0].transformations[0].subtype,
      transformationDescription: .inputFields[0].transformations[0].description})'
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
