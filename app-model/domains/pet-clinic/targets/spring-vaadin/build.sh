#!/usr/bin/env bash
# Builds a slice of the Pet Clinic from the knowledge model, on the original starter project, and runs the
# original tests of that slice on it, unchanged.
#
#   ./build.sh [--browser] <work dir> UC-003 [UC-004 ...]
#
# 1. A clean checkout of the starter (branch start, pinned). It has the database, the frame of the pages, the
#    test data and the architecture tests.
# 2. The generator writes the Java of the use cases, and the test of their scenarios: the pages must give the
#    results of the reference engine.
# 3. From the finished application (branch main, pinned), unchanged: the use case tests. Not its code. With
#    --browser also its browser tests that go through those use cases only.
# 4. Two small files written by hand (additions/): the page for an address without a row, and a class of the
#    original tests.
# 5. ./mvnw test (or ./mvnw verify with --browser) for those tests and nothing else.
# Needs Java 25 (JAVA_HOME; JAVA: the java to run, default java on the PATH) and Docker. --browser needs Chromium
# (PLAYWRIGHT_BROWSERS_PATH).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../../.." && pwd)"
domain="$(cd "$here/../.." && pwd)"
generator="$root/stacks/spring-vaadin/generator"
browser=false
if [ "${1:-}" = "--browser" ]; then browser=true; shift; fi
work="$1"; shift
starter=91ff3d2443f751d2e54294ad1be702d1cd0bc8a3
complete=5ecf1c9e00fe3f1ee6a8721626e6bed122781794
repo=https://github.com/AI-Unified-Process/petclinic.git

rm -rf "$work" && git clone -q "$repo" "$work" && git -C "$work" checkout -q "$starter"

# The generator of the stack, and the classpath of the core it uses.
(cd "$root" && mvn -B -q -pl stacks/spring-vaadin/generator -am package dependency:build-classpath \
  -DskipTests -Dmdep.outputFile=target/classpath.txt)
classpath="$generator/target/classes:$(cat "$generator/target/classpath.txt")"
# MODEL_DIR: another copy of the model folder of the domain (review.sh mutate uses it).
model="${MODEL_DIR:-$domain/model}"
"${JAVA:-java}" -cp "$classpath" org.softwarethatknows.app.springvaadin.Generate "$work" "$here/mapping.ttl" \
  "$domain/data/seed-data.ttl" "$model/scenarios.ttl" "$@" -- \
  "$root/core/vocabulary/app.ttl" "$model/pet-clinic.ttl" | tee "$work/.generated"

take() { mkdir -p "$work/$(dirname "$1")"; git -C "$work" show "$complete:$1" > "$work/$1"; echo "Taken unchanged: $1"; }
tests=ArchitectureTest,TestLayerConventionsTest,ModelScenariosTest
for uc in "$@"; do
  for f in $(git -C "$work" ls-tree -r --name-only "$complete" -- src/test | grep -E "/${uc//-/}[A-Za-z]*Test\.java$"); do
    take "$f"; tests="$tests,$(basename "$f" .java)"
  done
done
its=
if $browser; then
  # A browser test names the use cases that it goes through: take it if the slice has them all.
  for f in $(git -C "$work" ls-tree -r --name-only "$complete" -- src/test | grep -E "/TC[0-9]+[A-Za-z]*IT\.java$"); do
    missing="$(git -C "$work" show "$complete:$f" | grep -m1 '^@TestCase' | grep -oE 'UC-[0-9]+' | grep -vxF "$(printf '%s\n' "$@")" || true)"
    if [ -z "$missing" ]; then take "$f"; its="$its,$(basename "$f" .java)"; fi
  done
fi
cp -r "$here/additions/src" "$work/"
echo "Written by hand:"; (cd "$here/additions" && find src -name "*.java")
cd "$work"
if $browser; then
  ./mvnw -B verify -Dtest="$tests" -Dit.test="${its#,}" -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false
else
  ./mvnw -B test -Dtest="$tests" -Dsurefire.failIfNoSpecifiedTests=false
fi
