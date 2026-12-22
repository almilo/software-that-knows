#!/usr/bin/env bash
# Builds a slice of the Book Library from the knowledge model on React, Bun and PostgreSQL, and tests it
# (stacks/react-bun/build.sh). The tests of the domain are in tests/: actions at the same time, and the browser
# tests of the tutorial, repeated step by step for this user interface.
#
#   ./build.sh [--browser] <work dir> UC-001 [UC-002 ...]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../../.." && pwd)"
domain="$(cd "$here/../.." && pwd)"
flag=()
if [ "${1:-}" = "--browser" ]; then flag=(--browser); shift; fi
work="$1"; shift
# MODEL_DIR: another copy of the model folder of the domain (review.sh mutate uses it).
model="${MODEL_DIR:-$domain/model}"
"$root/stacks/react-bun/build.sh" ${flag[@]+"${flag[@]}"} "$work" "$here/mapping.ttl" "$domain/data/tutorial-data.ttl" \
  "$model/scenarios.ttl" "$here/tests" "$@" -- "$root/core/vocabulary/app.ttl" "$model/book-library.ttl"
