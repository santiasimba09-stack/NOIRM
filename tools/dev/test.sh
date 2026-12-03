#!/usr/bin/env bash
# The quick game-test runner. Runs only the game tests matching the words you give, and prints a short summary
# (counts + failure lines) instead of the whole log.
#
#   tools/dev/test.sh hound              # every test whose name, batch or class contains "hound" (keeps run/world)
#   tools/dev/test.sh hound,aburame      # several words (comma-separated)
#   tools/dev/test.sh =noirm_hound_spawn # an exact test or batch name
#   tools/dev/test.sh --once             # the full suite once (the release bar: this + green CI on the PR)
#   tools/dev/test.sh                    # same as --once
#   tools/dev/test.sh --twice            # the full suite twice in a row, stops at the first red run
#   tools/dev/test.sh --keep ...         # don't move run/world and run/config aside before a full run
#
# A full run (no words) first moves run/world and run/config into run/stale/<timestamp>/ (newest 2 kept) so it
# runs on a freshly generated world with default config: stale worlds and configs caused false failures. A run
# with words keeps the world (it is faster); --keep also skips the move for a full run.
# The full log is kept in build/gametest-<n>.log. Uses the shared heavy-Gradle lock, like every helper.
set -u
cd "$(dirname "$0")/../.."
runs=1; keep=0
while [ $# -gt 0 ]; do
  case "$1" in
    --twice) runs=2; shift ;;
    --once)  runs=1; shift ;;
    --keep)  keep=1; shift ;;
    --*)     echo "unknown flag $1 (see the top of $0)" >&2; exit 64 ;;
    *)       break ;;
  esac
done
filter="${1:-}"
mkdir -p build
status=0

fresh_world() {
  # Move the old world and config aside (not deleted: you can look at them), keep the newest two folders.
  local stamp; stamp=$(date +%Y%m%d-%H%M%S)
  if [ -d run/world ] || [ -d run/config ]; then
    mkdir -p "run/stale/$stamp"
    [ -d run/world ]  && mv run/world  "run/stale/$stamp/world"
    [ -d run/config ] && mv run/config "run/stale/$stamp/config"
    echo "== moved the old run/world and run/config to run/stale/$stamp (fresh world, default config)"
  fi
  ls -1d run/stale/*/ 2>/dev/null | sort | head -n -2 | xargs -r rm -rf
}

for n in $(seq 1 $runs); do
  log="build/gametest-$n.log"
  echo "== game tests${filter:+ matching '$filter'} (run $n/$runs), log: $log"
  if [ -z "$filter" ] && [ $keep = 0 ]; then
    fresh_world   # every full run starts fresh
  else
    # The game-test framework force-loads every test's area and saves that list in the world; thousands of stale
    # force-loaded chunks make the next start run out of memory. Each run force-loads what it needs again.
    rm -f run/world/data/chunks.dat
  fi
  flock /tmp/noirm-gradle-heavy.lock ./gradlew runGameTestServer ${filter:+-PnoirmTests="$filter"} > "$log" 2>&1
  python3 tools/dev/gtsummary.py "$log"
  status=$?
  [ $status -ne 0 ] && break
done
exit $status
