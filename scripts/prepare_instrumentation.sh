#!/usr/bin/env bash
# Only retry transient download failures before launching the emulator.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
if (( $# == 0 )); then set -- assembleDebug assembleDebugAndroidTest; fi
for delay in 0 30 90; do
  sleep "$delay"
  if ./gradlew --no-daemon --stacktrace --max-workers=2 -Dorg.gradle.parallel=false \
      -Dorg.gradle.jvmargs=-Xmx4g "$@" 2>&1 | tee "$log"; then
    exit 0
  else
    status=${PIPESTATUS[0]}
    if (( status == 0 )); then exit 1; fi
  fi
  grep -Eq 'Received status code (429|502|503|504) from server|java.net.SocketTimeoutException|could not resolve plugin artifact' "$log" || exit "$status"
done
exit "$status"
