#!/bin/bash
# Fast deterministic gate: restore the pristine compact world before every run.
# The test world degrades during runs (chunk-ticket churn at hash-scattered
# positions) — a fresh restore makes every gate ~40s. After adding new tests,
# run once WITHOUT restore (worldgen grind, ~30min), then re-backup:
#   cd build/run/gameTest && tar czf ~/gametest-world-compact.tar.gz world
cd "$(dirname "$0")"
python3 tools/guitex/check_carriers.py || exit $?
python3 tools/main_compat_audit.py || exit $?

resolve_jdk25() {
    if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
        if "$JAVA_HOME/bin/java" -version 2>&1 | grep -qE '"25(\.|")'; then
            return 0
        fi
    fi
    for candidate in /usr/lib/jvm/java-25-openjdk-amd64 /usr/lib/jvm/java-25-* "$HOME"/tools/jdk-25*; do
        if [ -x "$candidate/bin/java" ] && [ -x "$candidate/bin/javac" ]; then
            export JAVA_HOME="$candidate"
            return 0
        fi
    done
    return 0
}
resolve_jdk25

NO_RESTORE=0
if [ "${1:-}" = "--no-restore" ]; then
    NO_RESTORE=1
    shift
fi

if [ "$NO_RESTORE" = 0 ] && [ -f ~/gametest-world-compact.tar.gz ]; then
    mkdir -p build/run/gameTest
    # rm -rf can flake with "Directory not empty" on overlayfs/IO-heavy hosts —
    # retry the clean+extract cycle rather than failing the whole gate
    for attempt in 1 2 3; do
        (cd build/run/gameTest && rm -rf world && tar xzf ~/gametest-world-compact.tar.gz) && break
        [ "$attempt" = 3 ] && exit 1
        sleep 2
    done
fi
# kill zombie gametest JVMs from previous killed/finished gates — they hold the
# world open and dual-write region files, which corrupts positions and turns the
# lighting churn into a never-finishing grind (burned 30min 2026-12-24)
for pid in $(ps aux | grep '[f]abric-api.gametest' | awk '{print $2}'); do
    kill -9 "$pid" 2>/dev/null
done

exec ./gradlew build "$@"
