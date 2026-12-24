#!/bin/bash
# Fast deterministic gate: restore the pristine compact world before every run.
# The test world degrades during runs (chunk-ticket churn at hash-scattered
# positions) — a fresh restore makes every gate ~40s. After adding new tests,
# run once WITHOUT restore (worldgen grind, ~30min), then re-backup:
#   cd build/run/gameTest && tar czf ~/gametest-world-compact.tar.gz world
cd "$(dirname "$0")"
export JAVA_HOME=$HOME/tools/jdk-25.0.5.1+2
if [ "$1" != "--no-restore" ] && [ -f ~/gametest-world-compact.tar.gz ]; then
    # rm -rf can flake with "Directory not empty" on overlayfs/IO-heavy hosts —
    # retry the clean+extract cycle rather than failing the whole gate
    for attempt in 1 2 3; do
        (cd build/run/gameTest && rm -rf world && tar xzf ~/gametest-world-compact.tar.gz) && break
        [ "$attempt" = 3 ] && exit 1
        sleep 2
    done
fi
exec ./gradlew build "$@"
