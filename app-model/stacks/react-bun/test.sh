#!/usr/bin/env bash
# Tests the stack without a domain: builds the application of the fixture of the core (core/fixture).
#   ./test.sh [<work dir>]
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
core="$(cd "$here/../../core" && pwd)"
"$here/build.sh" "${1:-$here/../../.review/fixture/react-bun}" "$here/generator/src/test/resources/fixture-mapping.ttl" \
  "$core/fixture/data.ttl" "$core/fixture/scenarios.ttl" - UC-1 UC-2 UC-3 -- "$core/vocabulary/app.ttl" "$core/fixture/model.ttl"
