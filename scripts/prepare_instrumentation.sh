#!/usr/bin/env bash
# Retry transient Gradle downloads for Android and static checks.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
if (( $# == 0 )); then set -- assembleDebug assembleDebugAndroidTest; fi
resolution=()
for delay in 0 30 90; do
  sleep "$delay"
  if ./gradlew --no-daemon --stacktrace --max-workers="${GRADLE_CI_WORKERS:-2}" -Dorg.gradle.parallel=false \
      -Dorg.gradle.jvmargs=-Xmx4g "${resolution[@]}" "$@" 2>&1 | tee "$log"; then
    exit 0
  else
    status=${PIPESTATUS[0]}
    if (( status == 0 )); then exit 1; fi
  fi
  # Gradle can reuse negative plugin metadata between processes.
  if grep -q 'could not resolve plugin artifact' "$log"; then
    resolution=(--refresh-dependencies)
  fi
  grep -Eq 'Received status code (429|502|503|504) from server|java.net.SocketTimeoutException|could not resolve plugin artifact' "$log" || exit "$status"
done
exit "$status"
