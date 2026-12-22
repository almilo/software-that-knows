#!/usr/bin/env bash
# Builds a slice of the Book Library from the knowledge model, on the tutorial's starter project, and
# runs the tutorial's own tests of that slice on it, unchanged.
#
#   ./build.sh [--browser] <work dir> UC-001 [UC-002 ...]
#
# 1. A clean checkout of the starter (branch main, pinned).
# 2. The generator writes the migration of all entities and the Java of the views of the use cases.
# 3. From the finished application (branch complete, pinned), unchanged: the use case tests, their
#    test data, the test annotations they use, its architecture tests and its pom.xml (which adds
#    one test dependency to the starter's). Not its code. With --browser also its browser tests of
#    those use cases and its journey tests.
# 4. Our own tests (tests/): the invariants under concurrent actions. And the generated test of
#    the scenarios: the stack must give the results of the reference engine.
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
starter=170a13bad6123961526ba107fd455817605ac8b2
complete=007e2563f44e1aefc1504379eb3f0be018208cff
repo=https://github.com/AI-Unified-Process/book-library.git
pkg=src/test/java/ai/unified/process/demo/book/library

rm -rf "$work" && git clone -q "$repo" "$work" && git -C "$work" checkout -q "$starter"
git -C "$work" fetch -q origin complete

# The generator of the stack, and the classpath of the core it uses.
(cd "$root" && mvn -B -q -pl stacks/spring-vaadin/generator -am package dependency:build-classpath \
  -DskipTests -Dmdep.outputFile=target/classpath.txt)
classpath="$generator/target/classes:$(cat "$generator/target/classpath.txt")"
# MODEL_DIR: another copy of the model folder of the domain (review.sh mutate uses it).
model="${MODEL_DIR:-$domain/model}"
vocabulary="$root/core/vocabulary/app.ttl"
"${JAVA:-java}" -cp "$classpath" org.softwarethatknows.app.springvaadin.Generate "$work" "$here/mapping.ttl" "$@" -- \
  "$vocabulary" "$model/book-library.ttl" | tee "$work/.generated"
# The test of the scenarios: the steps of the scenarios, with the results of the reference engine.
"${JAVA:-java}" -cp "$classpath" org.softwarethatknows.app.springvaadin.ScenarioTestGenerator "$work" "$here/mapping.ttl" \
  "$domain/data/tutorial-data.ttl" "$model/scenarios.ttl" "$@" -- \
  "$vocabulary" "$model/book-library.ttl" | tee -a "$work/.generated"

take() { mkdir -p "$work/$(dirname "$1")"; git -C "$work" show "$complete:$1" > "$work/$1"; echo "Taken unchanged: $1"; }
for f in UseCase.java TestCase.java package-info.java; do take "$pkg/usecase/$f"; done
take pom.xml
take "$pkg/ArchitectureTest.java"
take "$pkg/TestLayerConventionsTest.java"
tests=ArchitectureTest,TestLayerConventionsTest,ModelScenariosTest
its=""
for uc in "$@"; do
  n="${uc//-/}"
  lower="$(printf '%s' "$n" | tr '[:upper:]' '[:lower:]')"
  for f in $(git -C "$work" ls-tree -r --name-only "$complete" -- src/test | grep -E "/${n}[A-Za-z]*(Test|IT)\.java$|R__${lower}_"); do
    case "$f" in
      *IT.java) $browser || continue; take "$f"; its="$its,$(basename "$f" .java)";;
      *Test.java) take "$f"; tests="$tests,$(basename "$f" .java)";;
      *) take "$f";;
    esac
  done
done
if $browser; then
  for f in $(git -C "$work" ls-tree -r --name-only "$complete" -- "$pkg/journey"); do
    take "$f"
    case "$f" in *IT.java) its="$its,$(basename "$f" .java)";; esac
  done
fi
cp -r "$here/tests/src" "$work/"
for f in $(cd "$here/tests" && find src -name "*Test.java"); do echo "Our own: $f"; tests="$tests,$(basename "$f" .java)"; done
cd "$work"
if $browser; then
  ./mvnw -B verify -Dtest="$tests" -Dit.test="${its#,}" -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false
else
  ./mvnw -B test -Dtest="$tests" -Dsurefire.failIfNoSpecifiedTests=false
fi
