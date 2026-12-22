# The commands of this stack for the steps of app-model/review.sh, which sources this file.

demo_time="about 3 minutes"
mutate_flags=()

stack_check() { :; }

# The number of tests, and the parts that failed, in the log of a build.
stack_summary() { grep -E "Tests run: [0-9]+, F[^-]*$" "$1" | sed 's/^\[INFO\] /  /'; }
stack_problems() { grep -E "Tests run:|FAIL|ERROR\] +[A-Za-z]" "$1" | head -40; }

# The names of the tests that failed.
stack_failures() { grep -E "^\[ERROR\]   [A-Za-z0-9]+Test\.[A-Za-z0-9_]+" "$1" | sed 's/^\[ERROR\]   //; s/[:(].*//' | sort -u; }

# In the folder of an application: the test of the scenarios only, and the demo.
stack_scenarios() { ./mvnw -B test -Dtest=ModelScenariosTest -Dsurefire.failIfNoSpecifiedTests=false; }
# Only this computer can open it: it has accounts with known passwords, or no sign-in.
stack_demo() { ./mvnw -B -q spring-boot:test-run -Dspring-boot.run.arguments=--server.address=127.0.0.1; }
