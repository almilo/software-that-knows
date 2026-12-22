#!/usr/bin/env bash
# The review of a knowledge model on a stack, one step at a time.
#
#   ./review.sh <step>                 while there is one target only
#   ./review.sh <domain>/<stack> <step>
#
# The steps, in the order of a first review:
#
#   workbench    The review, on a page it opens, with three linked views. Spec: compares the original
#                documents with a text generated from the knowledge model. Acceptance: each requirement and each
#                decision, with examples to repeat in the demo; a person who knows the domain confirms it,
#                asks a question or requests a change. The answers are in
#                domains/<domain>/model/acceptance.ttl. Glossaries: the terms of the domain and
#                those of the knowledge model.
#   demo         Starts the generated application with the original test data at http://localhost:8080.
#                The first time, it generates and tests the application first (about 3 minutes).
#                Stop it with Ctrl+C. After a change of the knowledge model, run slice, then demo.
#   model        The tests of the core, of the knowledge model and of the generator (about 10 seconds).
#   slice        Generates the application and runs the original tests and the scenarios on it (1 minute).
#   browser      The same, with the original browser tests in Chromium (about 3 minutes).
#   mutate       Changes one rule in a copy of the knowledge model: an original test must fail (1 minute).
#   oracle       Changes the same rule in the generated code only: a scenario must fail (1 minute).
#   all          workbench, model, slice, mutate, oracle (about 3 minutes). It does not open
#                the page; at the end it shows where it is.
#
# Other commands:
#
#   check        Checks the tools: Java 25, Maven, git, and Docker. Each step does it first.
#   snapshot     After a change of the knowledge model: copies the generated code of the last slice to
#                generated/, and writes workbench.html: the copies in Git.
#   help         Shows this text.
#
# The settings are in domains/<domain>/review.env and domains/<domain>/targets/<stack>/review.env.
# Everything the steps write goes to .review/<domain>/ (not in Git).
set -euo pipefail
root="$(cd "$(dirname "$0")" && pwd)"

usage() {
  sed -n '2,/^# Everything/p' "$0" | sed 's/^# \{0,1\}//'
  local all; all="$(targets | tr '\n' ' ')"
  printf '\nTargets: %s\n' "${all:-none yet}"
}
targets() {
  (cd "$root/domains" 2>/dev/null && ls -d -- */targets/*/ 2>/dev/null | sed 's|/targets/|/|; s|/$||') || true
}

# The target: given, or the only one there is.
case "${1:-help}" in
  help|-h|--help) usage; exit 0 ;;
  */*) target="$1"; shift ;;
  *)
    count="$(targets | grep -c . || true)"
    if [ "$count" = 0 ]; then
      printf 'There is no target yet: a target is domains/<domain>/targets/<stack>/, with a review.env.\n' >&2
      exit 2
    elif [ "$count" != 1 ]; then
      usage >&2
      printf '\nGive the target: ./review.sh <domain>/<stack> %s\n' "$1" >&2
      exit 2
    fi
    target="$(targets)" ;;
esac
step="${1:-help}"
[ $# -eq 0 ] || shift
domain="${target%%/*}"
stack="${target#*/}"
domain_dir="$root/domains/$domain"
target_dir="$domain_dir/targets/$stack"
if [ ! -f "$domain_dir/review.env" ] || [ ! -f "$target_dir/review.env" ]; then
  printf 'No target %s. Targets: %s\n' "$target" "$(targets | tr '\n' ' ')" >&2
  exit 2
fi
# shellcheck source=/dev/null
source "$domain_dir/review.env"
# shellcheck source=/dev/null
source "$target_dir/review.env"
out="$root/.review/$domain"
app="$out/$stack/app"
pages=()

say() { printf '\n== %s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
fail() { printf '\nFAIL: %s\n' "$*" >&2; exit 1; }

engine_classpath() {
  (cd "$root" && mvn -B -q -pl core/review -am package dependency:build-classpath -DskipTests \
    -Dmdep.outputFile=target/classpath.txt)
  echo "$root/core/review/target/classes:$(cat "$root/core/review/target/classpath.txt")"
}

# Opens a page in the browser; all only collects it, and shows it at the end.
show() {
  if [ "$step" = all ]; then pages+=("$1"); return; fi
  if command -v open >/dev/null; then open "$1"; pass "the page is open in your browser: $1"
  elif command -v xdg-open >/dev/null; then xdg-open "$1" >/dev/null 2>&1; pass "the page is open in your browser: $1"
  else pass "open this page in your browser: $1"; fi
}

# Replaces a text in a file, literally: no pattern.
replace() {
  grep -qF "$2" "$1" || fail "\"$2\" is not in $1, where this step expects it"
  FROM="$2" TO="$3" perl -pi -e 's/\Q$ENV{FROM}\E/$ENV{TO}/g' "$1"
}

checked=false
check() {
  $checked && return
  local version runtime
  version="$(mvn -v 2>/dev/null | sed -n 's/^Java version: \([0-9]*\).*/\1/p')"
  [ -n "$version" ] || fail "Maven is not installed (mvn), or it finds no Java"
  [ "$version" -ge 25 ] || fail "Maven runs on Java $version; set JAVA_HOME to a JDK 25"
  # Every tool the steps start (java, the starter's ./mvnw) uses the JDK that Maven uses.
  runtime="$(mvn -v 2>/dev/null | sed -n 's/^.*runtime: //p')"
  export JAVA_HOME="$runtime" JAVA="$runtime/bin/java"
  command -v git >/dev/null || fail "git is not installed"
  if [ "${1:-}" = docker ]; then
    docker info >/dev/null 2>&1 || fail "Docker does not answer: start Docker (this step needs a database)"
    pass "Java $version, Maven, git, Docker"
  else
    pass "Java $version, Maven, git"
  fi
  checked=true
}

sources() {
  if [ ! -d "$out/sources/.git" ]; then
    say "getting the original documents (git clone, once)"
    rm -rf "$out/sources"
    git clone -q "$repo" "$out/sources"
  fi
  git -C "$out/sources" checkout -q "$complete"
}

workbench() {
  say "workbench: the original documents beside the text generated from the knowledge model, and the acceptance"
  check
  mkdir -p "$out/$stack"
  sources
  page "$out/$stack/workbench.html" "$out/sources"
  show "$out/$stack/workbench.html"
  page "$out/$stack/workbench-in-git.html" "$out/no-documents"
  cmp -s "$out/$stack/workbench-in-git.html" "$target_dir/workbench.html" \
    || fail "$target_dir/workbench.html, the copy in Git, is old: run snapshot"
  pass "workbench.html (the copy in Git) is current"
}

# Writes the page. Without the folder of the original documents, it has only the passages that the knowledge
# model quotes, with links: the copy in Git must not publish the documents of another project.
page() {
  "$JAVA" -cp "$(engine_classpath)" org.softwarethatknows.app.review.Workbench "$1" "$2" \
    "$domain_dir/$data" "$domain_dir/model/scenarios.ttl" "$domain_dir/model/acceptance.ttl" "${release[@]}" -- \
    "$root/core/vocabulary/app.ttl" "$domain_dir/model/$domain.ttl" "$root/stacks/$stack/${decisions:-decisions.ttl}" || exit 2
}

model() {
  say "model: the tests of the core, of the knowledge model and of the generator"
  check
  mkdir -p "$out"
  (cd "$root" && mvn -B test -pl "core/review,domains/$domain/engine-tests,domains/$domain/targets/$stack" -am) \
    > "$out/model.log" 2>&1 || true
  grep -q "BUILD SUCCESS" "$out/model.log" || { grep -E "Tests run:.*Fail|FAIL|ERROR\]  " "$out/model.log" | head -20; fail "the tests (log: $out/model.log)"; }
  local total
  total="$(sed -n 's/^\[INFO\] Tests run: \([0-9]*\), Failures: 0, Errors: 0, Skipped: 0$/\1/p' "$out/model.log" \
    | awk '{ s += $1 } END { print s }')"
  pass "$total tests pass (log: $out/model.log)"
}

slice() {
  local flag=()
  [ "${1:-}" = "--browser" ] && flag=(--browser)
  local name=slice; [ ${#flag[@]} -eq 0 ] || name=browser
  say "$name: generates ${use_cases[*]} on the starter, runs the original tests ${flag[*]:+(with the browser) }and the scenarios"
  check docker
  mkdir -p "$out/$stack"
  "$target_dir/build.sh" ${flag[@]+"${flag[@]}"} "$app" "${use_cases[@]}" > "$out/$stack/slice.log" 2>&1 \
    || { grep -E "Tests run:|FAIL|ERROR\] +[A-Za-z]" "$out/$stack/slice.log" | head -40; fail "the slice (log: $out/$stack/slice.log)"; }
  grep -E "Tests run: [0-9]+, F[^-]*$" "$out/$stack/slice.log" | sed 's/^\[INFO\] /  /'
  pass "the original tests and the scenarios pass on the generated code (log: $out/$stack/slice.log)"
  snapshot_check
}

# The copy of the generated files in Git must be what the generators write now.
snapshot_check() {
  local fresh committed
  fresh="$(sed -n "s|^Generated $app/||p" "$app/.generated" | sort)"
  committed="$(cd "$target_dir/generated" && find . -type f | sed 's|^\./||' | sort)"
  [ "$fresh" = "$committed" ] || fail "generated/ has other files than the generators write: run snapshot"
  while read -r f; do
    cmp -s "$app/$f" "$target_dir/generated/$f" || fail "generated/$f differs from the generated file: run snapshot"
  done <<< "$fresh"
  pass "generated/ (the copy in Git) is equal to the generated code"
}

snapshot() {
  say "snapshot: copy the generated code of the last slice to generated/"
  [ -f "$app/.generated" ] || fail "there is no slice yet: run slice first"
  rm -rf "$target_dir/generated"
  sed -n "s|^Generated $app/||p" "$app/.generated" | while read -r f; do
    mkdir -p "$target_dir/generated/$(dirname "$f")"
    cp "$app/$f" "$target_dir/generated/$f"
  done
  check
  page "$target_dir/workbench.html" "$out/no-documents"
  pass "copied to $target_dir/generated/, and wrote $target_dir/workbench.html; git diff shows what changed"
}

mutate() {
  say "mutate: $mutate_says; an original test must fail"
  check docker
  local mutant="$out/$stack/mutant-model"
  rm -rf "$mutant" && mkdir -p "$mutant"
  cp "$domain_dir/model/"*.ttl "$mutant/"
  replace "$mutant/$mutate_file" "$mutate_from" "$mutate_to"
  if MODEL_DIR="$mutant" "$target_dir/build.sh" "$out/$stack/mutant" "${use_cases[@]}" > "$out/$stack/mutate.log" 2>&1; then
    fail "all tests pass with a changed knowledge model: the tests do not depend on it"
  fi
  grep -q "$mutate_test" "$out/$stack/mutate.log" \
    || fail "the build failed, but not in $mutate_test (log: $out/$stack/mutate.log)"
  printf '  the tests that fail, as expected:\n'
  grep -E "^\[ERROR\]   [A-Za-z0-9]+Test\.[A-Za-z0-9_]+" "$out/$stack/mutate.log" | sed 's/^\[ERROR\]   /    /; s/[:(].*//' | sort -u || true
  pass "the original test $mutate_test fails when the knowledge model changes (the knowledge model in Git does not change)"
}

# The test of the scenarios compares the stack with the engine. A change in the generated code that
# the knowledge model does not make must fail it.
oracle() {
  say "oracle: $oracle_says; a scenario must fail"
  check docker
  [ -d "$app" ] || slice
  local copy="$out/$stack/oracle"
  rm -rf "$copy" && cp -R "$app" "$copy"
  replace "$copy/$oracle_file" "$oracle_from" "$oracle_to"
  if (cd "$copy" && ./mvnw -B test -Dtest=ModelScenariosTest -Dsurefire.failIfNoSpecifiedTests=false) > "$out/$stack/oracle.log" 2>&1; then
    fail "the scenarios pass on changed code: they do not compare the stack with the engine"
  fi
  grep -q "$oracle_test" "$out/$stack/oracle.log" \
    || fail "the build failed, but not in $oracle_test (log: $out/$stack/oracle.log)"
  printf '  the scenarios that fail, as expected:\n'
  grep -E "^\[ERROR\]   ModelScenariosTest\.[a-z_]+" "$out/$stack/oracle.log" | sed 's/^\[ERROR\]   /    /; s/[:(].*//' | sort -u || true
  pass "the scenario $oracle_test fails when the generated code differs from the knowledge model"
}

demo() {
  say "demo: the generated application with the original test data"
  check docker
  if [ ! -d "$app" ]; then
    printf 'There is no generated application yet: generating and testing it first (about 3 minutes).\n'
    slice
  fi
  say "demo: open http://localhost:8080 (stop with Ctrl+C)"
  printf '%s\n\n' "$demo_text"
  # Only this computer can open it: it has accounts with known passwords, or no sign-in.
  cd "$app" && ./mvnw -B -q spring-boot:test-run -Dspring-boot.run.arguments=--server.address=127.0.0.1
}

case "$step" in
  demo) demo ;;
  workbench) workbench ;;
  model) model ;;
  slice) slice ;;
  browser) slice --browser ;;
  mutate) mutate ;;
  oracle) oracle ;;
  all)
    check docker
    workbench; model; slice; mutate; oracle
    say "all steps pass. The page to read:"
    printf '  %s\n' "${pages[@]}" ;;
  check) check docker ;;
  snapshot) snapshot ;;
  help) usage ;;
  *) usage >&2; printf '\nNo step "%s".\n' "$step" >&2; exit 2 ;;
esac
