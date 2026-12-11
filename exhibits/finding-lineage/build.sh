#!/bin/sh
# Builds the deck beside the report (docs/reports/finding-lineage/pictures): the slides from slides.mjs, then the
# deck itself with heart-deck. The screenshots are the report's own (docs/reports/finding-lineage/story).
set -eu
here=$(cd "$(dirname "$0")" && pwd)
node "$here/slides.mjs"
node "$here/../heart-deck/build.mjs" "$here" "$@"
