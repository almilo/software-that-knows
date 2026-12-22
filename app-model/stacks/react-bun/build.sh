#!/usr/bin/env bash
# Builds an application of this stack from a knowledge model, and tests it.
#
#   ./build.sh [--browser] <work dir> <mapping.ttl> <data.ttl> <scenarios.ttl> <tests dir> <use case id>... -- <model.ttl>...
#
# 1. A copy of the runtime (runtime/), which knows no domain.
# 2. The generator writes the migration, the views and actions, the test data and the scenarios into src/generated/.
# 3. The tests of the domain (<tests dir>), if it has some.
# 4. The lint with the type check, then the tests with a PostgreSQL database in Docker: the stack must give the
#    results of the reference engine. With --browser also the browser tests.
# Needs Java 25 (JAVA: the java to run), Maven, Bun and Docker. --browser needs Google Chrome.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
browser=false
if [ "${1:-}" = "--browser" ]; then browser=true; shift; fi
work="$1" tests="$5"

(cd "$root" && mvn -B -q -pl stacks/react-bun/generator -am package dependency:build-classpath \
  -DskipTests -Dmdep.outputFile=target/classpath.txt)
rm -rf "$work" && git init -q "$work" # Its own repository: the tools skip what a repository around it ignores.
(cd "$here/runtime" && tar -cf - --exclude node_modules .) | tar -xf - -C "$work"
generator="$here/generator"
"${JAVA:-java}" -cp "$generator/target/classes:$(cat "$generator/target/classpath.txt")" \
  org.softwarethatknows.app.reactbun.Generate "$work" "${@:2:3}" "${@:6}" | tee "$work/.generated"
[ ! -d "$tests" ] || cp -R "$tests/." "$work/"

cd "$work"
bun install --frozen-lockfile
bun run format src/generated
bun run lint
# A free port for the browser tests, so that two builds can run at the same time.
PORT="$(bun -e 'const server = Bun.serve({ port: 0, fetch: () => new Response() }); console.log(server.port); server.stop()')"
export PORT
# Both groups of tests run, also when the first one fails.
failed=0
"$here/with-database.sh" bun run test || failed=1
! $browser || "$here/with-database.sh" bun run acceptance-tests || failed=1
exit $failed
