#!/usr/bin/env bash
# What springdoc says about an act, beside the form and the HAL-FORMS template a client gets for it.
# Usage: ./schemas-walk.sh 8481
set -euo pipefail
base="http://localhost:${1:-8481}"
profile='<https://github.com/jbadeau/hal-schema-forms>'

echo "# springdoc's document, for people: the reassign operation and its body's schema"
echo "\$ curl -s $base/v3/api-docs"
curl -s "$base/v3/api-docs" | jq '{
  operation: .paths["/runs/{id}/assignment"].post | {summary, description},
  body: .components.schemas.Reassign
}'
echo

echo "# The reassign form a client asking for forms gets: the same schema, standing alone, titled"
echo "\$ curl -s -H 'Accept-Profile: $profile' $base/runs/1"
curl -s -H "Accept-Profile: $profile" "$base/runs/1" | jq '._forms.reassign'
echo

echo "# The same run for a client asking for HAL-FORMS: templates, keyed by rel"
echo "\$ curl -si -H 'Accept: application/prs.hal-forms+json' $base/runs/1"
curl -si -H 'Accept: application/prs.hal-forms+json' "$base/runs/1" | sed -n '1p; /^[Cc]ontent-[Tt]ype/p'
curl -s -H 'Accept: application/prs.hal-forms+json' "$base/runs/1" | jq '._templates'
