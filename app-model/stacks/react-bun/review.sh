# The commands of this stack for the steps of app-model/review.sh, which sources this file.

demo_time="less than 1 minute"
# The tests that are independent of the model are the browser tests.
mutate_flags=(--browser)

stack_check() { command -v bun >/dev/null || fail "Bun is not installed (https://bun.sh)"; }

# The number of tests, and the parts that failed, in the log of a build.
stack_summary() { grep -E "^ +[0-9]+ (pass|fail)|^ +[0-9]+ (passed|failed)" "$1"; }
stack_problems() { grep -E "^\(fail\)|^ +✘|error" "$1" | head -40; }

# The names of the tests that failed.
stack_failures() { sed -nE 's/^\(fail\) (.*) \[.*/\1/p; s/^ +✘ .* › (.*) \([0-9.]+m?s\)$/\1/p' "$1" | sort -u; }

# In the folder of an application: the test of the scenarios only, and the demo.
stack_scenarios() { "$root/stacks/react-bun/with-database.sh" bun test ./test/scenarios.test.ts; }
stack_demo() { TEST_DATA=reset "$root/stacks/react-bun/with-database.sh" bun run start; }
