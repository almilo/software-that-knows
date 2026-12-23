#!/usr/bin/env bash
# Generates every application model again and checks it.
#
#   ./check.sh             the generator and the models, on the reference engine
#   ./check.sh --stacks    also the two applications, with the project's own tests (Docker, Bun, Google Chrome)
#
# The engine, the vocabulary, the scenarios and the stacks are those of app-model/, which is on another branch: a
# checkout of its commit goes to .work/. Needs Java 25 (JAVA_HOME) and Maven.
set -euo pipefail
cd "$(dirname "$0")"
here="$PWD"
commit=0343dfc191b01702b9c3d70668313138f4a41f2f
branch=claude/inspiring-cerf-0zqm0k-t0sq1c
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$PATH"
java -version 2>&1 | grep -q 'version "25' || { echo "error: Java 25 is needed (JAVA_HOME)" >&2; exit 1; }

work="$here/.work"; app="$work/checkout/app-model"
mkdir -p "$work"
git cat-file -e "$commit^{commit}" 2>/dev/null || git fetch -q origin "$branch"
[ -d "$app" ] || git worktree add -q --detach "$work/checkout" "$commit"
git -C "$work/checkout" checkout -q -- . && git -C "$work/checkout" clean -qfd -- app-model
# Durations and the current time, which the application model did not have (README.md).
git -C "$work/checkout" apply "$here/app-model.patch"
(cd "$app" && mvn -B -q -pl stacks/react-bun/generator,stacks/spring-vaadin/generator -am package dependency:build-classpath \
  -DskipTests -Dmdep.outputFile=target/classpath.txt) > "$work/build.log" 2>&1 || { cat "$work/build.log"; exit 1; }
cp="$app/core/engine/target/classes:$(cat "$app/stacks/react-bun/generator/target/classpath.txt")"
run() { java -cp "$cp" "$@" 2>> "$work/java.log"; }
failed=0
# expect <text> <number of tests that pass> <file> [<known gap>...]: a gap that is closed is also reported.
expect() {
  local text="$1" want="$2" file="$3" passed bad gap; shift 3
  passed="$(grep -cE $'^pass |\t[bt][0-9_a-z]*\tpass' "$file" || true)"; bad="$(grep -E $'^FAIL |\tfail\t' "$file" || true)"
  for gap in "$@"; do
    if grep -qF "FAIL $gap" <<< "$bad"; then echo "gap   $gap"; bad="$(grep -vF "FAIL $gap" <<< "$bad" || true)"; else bad+="not a gap any more: $gap"; fi
  done
  if [ "$passed" = "$want" ] && [ -z "$bad" ]; then echo "ok    $text: $passed"; else echo "FAIL  $text: $passed of $want"; echo "$bad"; failed=1; fi
}
same() { if diff -r "$2" "$3" > /dev/null; then echo "ok    $1"; else echo "FAIL  $1"; diff -r "$2" "$3" | head -20 || true; failed=1; fi; }

run test/SameRules.java eu-rent/cim.ttl test/models/eu-rent-rules-by-hand.ttl eu-rent/rules.ttl > "$work/same-eu.tsv" & same_eu=$! # about a minute

echo "== The models of the tests"
for d in library clinic library-create clinic-create library-edit clinic-edit; do
  run Generate.java "$work/$d.pim.ttl" vocabulary/activity.ttl "test/models/$d.cim.ttl" "test/models/$d.profile.ttl" > "$work/$d.log" || { cat "$work/$d.log"; exit 1; }
done
m="$here/test/models"; v="$app/core/vocabulary/app.ttl"
run test/BorrowBook.java "$v" "Borrow=$m/library.cim.ttl,$work/library.pim.ttl" > "$work/borrow.tsv" || true
run test/ReturnBookAddPet.java "$v" "R:Return=$m/library.cim.ttl,$work/library.pim.ttl" "P:AddPet=$m/clinic.cim.ttl,$work/clinic.pim.ttl" > "$work/return.tsv" || true
for d in library clinic; do
  run test/Create.java "$v" $d "$m/$d-create.cim.ttl" "$work/$d-create.pim.ttl" > "$work/create-$d.txt" || true
  run test/Edit.java "$v" $d "$m/$d-edit.cim.ttl" "$work/$d-edit.pim.ttl" > "$work/edit-$d.txt" || true
done
expect "Borrow Book" 22 "$work/borrow.tsv"
expect "Return Book and Add Pet" 28 "$work/return.tsv"
expect "Add Book, Create Member" 10 "$work/create-library.txt" "CreateMember: the new member can sign in"
expect "Register Owner, Book Visit" 11 "$work/create-clinic.txt" "RegisterOwner: name of spaces" "BookVisit: no date is today"
expect "Edit Book, Edit Member" 11 "$work/edit-library.txt"
expect "Edit Owner, Edit Pet" 11 "$work/edit-clinic.txt"

echo "== The Book Library with its real rules"
run Rules.java rules "$work/rules.ttl" book-library/cim.ttl book-library/profile.ttl; same "book-library/rules.ttl is up to date" book-library/rules.ttl "$work/rules.ttl"
run Rules.java text "$work/domain.md" book-library/cim.ttl; same "book-library/domain.md is up to date" book-library/domain.md "$work/domain.md"
run Rules.java hidden book-library/cim.ttl > "$work/hidden.txt"; same "the text hides only what is technical (test/hidden.txt)" test/hidden.txt <(sed -E 's/_:[0-9a-f]+/a value/' "$work/hidden.txt" | sort)
rules() { run Rules.java rules "$work/$1.rules.ttl" "$m/$1.ttl" "$m/$2.ttl"; run test/SameRules.java "$m/$1.ttl" "$m/$1.ttl" "$work/$1.rules.ttl" > "$work/same-$1.txt" || true; }
rules library.cim rules-library & rules clinic.cim rules-clinic & rules clinic-views rules-clinic-views &
run test/SameRules.java book-library/cim.ttl test/models/rules-by-hand.ttl book-library/rules.ttl > "$work/same.txt" || true; wait
cat "$work"/same*.txt > "$work/all-same.tsv"
expect "Generated queries find what the queries of a person find" 13 "$work/all-same.tsv"
run Generate.java "$work/pim.ttl" vocabulary/activity.ttl book-library/cim.ttl book-library/rules.ttl book-library/profile.ttl | cut -c1-60
same "book-library/pim.ttl is up to date" book-library/pim.ttl "$work/pim.ttl"
domain="$app/domains/book-library"
views() { run test/Views.java "$1" > "$2"; }
views "$domain/model/book-library.ttl" "$work/views-project.tsv"; views "$work/pim.ttl" "$work/views.tsv"
same "the two views are those of the project" "$work/views-project.tsv" "$work/views.tsv"
run Generate.java "$work/more-library.ttl" vocabulary/activity.ttl book-library/cim.ttl book-library/rules.ttl book-library/profile.ttl test/models/library-views.ttl > "$work/more.log"
run Generate.java "$work/more-clinic.ttl" vocabulary/activity.ttl test/models/clinic-views.ttl >> "$work/more.log"
views "$work/more-library.ttl" "$work/more-library.tsv"; views "$work/more-clinic.ttl" "$work/more-clinic.tsv"
cat "$work/more-library.tsv" "$work/more-clinic.tsv" | grep -vE '^(SearchCatalog|ReturnBooks)' > "$work/more.tsv"
same "more views: as recorded (test/more-views.tsv), right or not" test/more-views.tsv "$work/more.tsv"
{ cat book-library/cim.ttl; echo; cat book-library/rules.ttl; echo; cat "$work/pim.ttl"; echo; cat book-library/rest.ttl; } > "$domain/model/book-library.ttl"
if (cd "$app" && mvn -B test -pl domains/book-library/engine-tests -am -Dtest=BookLibraryTest -Dsurefire.failIfNoSpecifiedTests=false) > "$work/engine.log" 2>&1
then echo "ok    the project's tests of the model: $(grep -oE 'Tests run: [0-9]+' "$work/engine.log" | tail -1)"; else echo "FAIL  the project's tests of the model"; grep ERROR "$work/engine.log" | head -8; failed=1; fi

# The database of the application: the same tables and checks as from the model that a person wrote.
react="$app/stacks/react-bun/generator"
database() { java -cp "$react/target/classes:$(cat "$react/target/classpath.txt")" org.softwarethatknows.app.reactbun.Generate "$work/$1" "$domain/targets/react-bun/mapping.ttl" \
  "$domain/data/tutorial-data.ttl" "$domain/model/scenarios.ttl" UC-001 UC-002 UC-003 -- "$v" "$2" > /dev/null 2>> "$work/java.log"; }
git -C "$work/checkout" show "$commit:app-model/domains/book-library/model/book-library.ttl" > "$work/published.ttl"
rm -rf "$work/db-published" "$work/db-new"; mkdir "$work/db-published" "$work/db-new"
database db-published "$work/published.ttl"; database db-new "$domain/model/book-library.ttl"
same "the database is that of the published model" "$work/db-published/src/generated/migration.sql" "$work/db-new/src/generated/migration.sql"

extended="$work/model-views"; rm -rf "$extended"; mkdir "$extended"
{ cat book-library/cim.ttl; echo; cat book-library/rules.ttl; echo; cat "$work/more-library.ttl"; echo; cat book-library/rest.ttl test/models/library-views-pages.ttl; } > "$extended/book-library.ttl"
cat "$domain/model/scenarios.ttl" test/models/library-views-scenarios.ttl > "$extended/scenarios.ttl"
run test/Expected.java "$v" "$extended/book-library.ttl" "$domain/data/tutorial-data.ttl" test/models/library-views-scenarios.ttl > "$work/more-rows.txt" || true
same "the rows of more views: as recorded (test/more-views-rows.txt)" test/more-views-rows.txt "$work/more-rows.txt"

echo "== The gym: a domain that the generators had not seen"
run Rules.java rules "$work/gym-rules.ttl" gym/cim.ttl gym/profile.ttl; same "gym/rules.ttl is up to date" gym/rules.ttl "$work/gym-rules.ttl"
run Rules.java text "$work/gym-domain.md" gym/cim.ttl; same "gym/domain.md is up to date" gym/domain.md "$work/gym-domain.md"
run Generate.java "$work/gym-pim.ttl" vocabulary/activity.ttl gym/cim.ttl gym/rules.ttl gym/profile.ttl > "$work/gym.log"; same "gym/pim.ttl is up to date" gym/pim.ttl "$work/gym-pim.ttl"
for f in cim rules pim rest; do cat "gym/$f.ttl"; echo; done > "$work/gym-model.ttl"
run gym/Compare.java "$v" "$work/gym-model.ttl" gym/data.ttl gym/scenarios.ttl gym/expected.txt > "$work/gym.txt" || true
expect "Scenarios of the gym" 21 "$work/gym.txt" "G10 participants"
run test/SameRules.java gym/cim.ttl test/models/gym-rules-by-hand.ttl gym/rules.ttl > "$work/same-gym.tsv" || true
expect "Generated queries of the gym find what the queries of a person find" 7 "$work/same-gym.tsv"

echo "== EU-Rent: rules that somebody else wrote"
run Rules.java rules "$work/eu-rules.ttl" eu-rent/cim.ttl eu-rent/profile.ttl; same "eu-rent/rules.ttl is up to date" eu-rent/rules.ttl "$work/eu-rules.ttl"
run Rules.java text "$work/eu-domain.md" eu-rent/cim.ttl; same "eu-rent/domain.md is up to date" eu-rent/domain.md "$work/eu-domain.md"
run eu-rent/Cases.java eu-rent/data.ttl eu-rent/cases.tsv eu-rent/cim.ttl eu-rent/rules.ttl > "$work/eu.txt" || true
expect "Cases of EU-Rent" 43 "$work/eu.txt"
wait $same_eu || true
expect "Generated queries of EU-Rent find what the queries of a person find" 18 "$work/same-eu.tsv"
run Generate.java "$work/eu-pim.ttl" vocabulary/activity.ttl eu-rent/cim.ttl eu-rent/rules.ttl eu-rent/profile.ttl > "$work/eu.log" || true
if grep -q "STOPPED: Rental has two links to Driver" "$work/eu.log"; then echo "gap   EU-Rent: which driver of a rental books it"; else echo "FAIL  EU-Rent: the generator must stop at the two drivers"; failed=1; fi

echo "== Blood donors: a law"
run Rules.java rules "$work/blood-rules.ttl" blood/cim.ttl; same "blood/rules.ttl is up to date" blood/rules.ttl "$work/blood-rules.ttl"
run Rules.java text "$work/blood-domain.md" blood/cim.ttl; same "blood/domain.md is up to date" blood/domain.md "$work/blood-domain.md"
run eu-rent/Cases.java blood/data.ttl blood/cases.tsv blood/cim.ttl blood/rules.ttl > "$work/blood.txt" || true
expect "Cases of the blood donors" 98 "$work/blood.txt"

echo "== PROV-O"
[ -s "$work/prov.ttl" ] || curl -fsSL -o "$work/prov.ttl" https://www.w3.org/ns/prov.ttl
run test/Prov.java "$domain/data/tutorial-data.ttl" "$work/prov.ttl" | tee "$work/prov.txt"
for line in "restrictions 9, equal to the ones written by hand: true" "loans 13, with prov:generatedAtTime 13; returned 2, with prov:invalidatedAtTime 2" "^consistent true" "a loan as an activity: consistent false"; do
  grep -q "$line" "$work/prov.txt" || { echo "FAIL  PROV-O: $line"; failed=1; }
done

if [ "${1:-}" = "--stacks" ]; then
  echo "== The applications, with the pages of test/models/library-views.ttl too (some minutes)"
  cat test/models/library-views-vaadin.ttl >> "$domain/targets/spring-vaadin/mapping.ttl"
  for stack in react-bun spring-vaadin; do
    flag=(); [ $stack = spring-vaadin ] || flag=(--browser)
    if MODEL_DIR="$extended" "$domain/targets/$stack/build.sh" ${flag[@]+"${flag[@]}"} "$work/$stack" UC-001 UC-002 UC-003 UC-004 UC-005 UC-007 > "$work/$stack.log" 2>&1
    then echo "ok    $stack"; else echo "FAIL  $stack: .work/$stack.log"; failed=1; fi
    grep -E '^ *[0-9]+ (pass|fail|passed.*)$|Tests run: [0-9]+, Failures: [0-9]+, Errors: [0-9]+, Skipped: [0-9]+$' "$work/$stack.log" || true
  done
fi
if [ "${1:-}" = "--stacks" ]; then
  if "$app/stacks/react-bun/build.sh" "$work/gym-react" "$here/gym/react-bun.ttl" "$here/gym/data.ttl" "$here/gym/scenarios.ttl" /nonexistent UC-001 UC-002 UC-003 UC-007 -- "$v" "$work/gym-model.ttl" > "$work/gym-react.log" 2>&1
  then echo "ok    the gym on react-bun"; else echo "FAIL  the gym on react-bun: .work/gym-react.log"; failed=1; fi
fi
echo "The checkout stays in .work/ for the next run. To remove it: git worktree remove --force cim-to-pim/.work/checkout"
exit $failed
