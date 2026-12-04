#!/usr/bin/env bash
# A plain curl walk against one workflow service: what a client gets without asking, what it gets when it
# asks, and an act sent from what the form says. Usage: ./curl-walk.sh 8481   (MVC)   or   8482 (WebFlux)
set -euo pipefail
base="http://localhost:${1:-8481}"
profile='<https://github.com/jbadeau/hal-schema-forms>'

show() {
  echo "\$ $*"
  "$@"
  echo
  echo
}

echo "# Not asking: the answer the service always gave, with Vary added"
show curl -si "$base/runs/1/steps/unit-tests"

echo "# Asking by Accept-Profile: forms beside the links this step's state allows"
show curl -si -H "Accept-Profile: $profile" "$base/runs/1/steps/unit-tests"

echo "# Asking by the profile parameter of Accept, on the run: a form with the schema of its body"
show curl -s -H 'Accept: application/hal+json;profile="https://github.com/jbadeau/hal-schema-forms"' "$base/runs/1"

echo "# Acting as the restart form says: POST, application/json, an empty object"
form=$(curl -s -H "Accept-Profile: $profile" "$base/runs/1/steps/unit-tests" | jq '._forms.restart')
method=$(jq -r '.method' <<<"$form")
target=$(jq -r '._links.target.href' <<<"$form")
type=$(jq -r '.contentType' <<<"$form")
show curl -s -X "$method" -H "Content-Type: $type" -H "Accept-Profile: $profile" -d '{}' "$target"

echo "# The service still checks what it is sent: a blank owner is its own 400"
show curl -s -o /dev/null -w '%{http_code}\n' -X POST -H 'Content-Type: application/json' -d '{"owner": ""}' "$base/runs/1/assignment"

echo "# A finished run: its links, and no forms"
show curl -s -H "Accept-Profile: $profile" "$base/runs/2"
