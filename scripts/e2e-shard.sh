#!/usr/bin/env bash
# Prints the E2E classes that belong to one CI shard, comma-separated, ready for -Dit.test.
#
#   scripts/e2e-shard.sh <index> <total>      index goes from 1 to total
#
# The list comes from the directory, not from a table in the workflow: a new *E2E.java lands in
# a shard by itself, and none can be left out by forgetting to register it. Heaviest class first,
# always into the lightest shard. The weight is an estimate of seconds, measured: a class with
# one test takes about two, and each further test adds about one. It only affects balance, never
# coverage.
set -euo pipefail
export LC_ALL=C

index=${1:?usage: e2e-shard.sh <index> <total>}
total=${2:?usage: e2e-shard.sh <index> <total>}
if ((index < 1 || index > total)); then
  echo "e2e-shard.sh: index $index is outside 1..$total" >&2
  exit 1
fi

cd "$(dirname "$0")/../src/test/java/com/valhalla/e2e"

for file in *E2E.java; do
  tests=$(grep -cE '^[[:space:]]*@(Test|ParameterizedTest|RepeatedTest)' "$file" || true)
  echo "$((1 + tests)) ${file%.java}"
done | sort -k1,1nr -k2,2 | awk -v index_="$index" -v total="$total" '
  {
    lightest = 1
    for (i = 2; i <= total; i++) if (load[i] < load[lightest]) lightest = i
    load[lightest] += $1
    if (lightest == index_) list = list (list == "" ? "" : ",") $2
  }
  END {
    if (list == "") { print "e2e-shard.sh: shard " index_ " is empty" > "/dev/stderr"; exit 1 }
    print list
  }'
