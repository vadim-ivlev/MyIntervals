#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
test_dir=$(mktemp -d)
trap 'rm -rf "$test_dir"' EXIT
javac -encoding UTF-8 -d "$test_dir" app/src/main/java/ru/interval/timer/IntervalClock.java app/src/main/java/ru/interval/timer/IntervalCues.java tests/IntervalClockTest.java
java -cp "$test_dir" ru.interval.timer.IntervalClockTest
