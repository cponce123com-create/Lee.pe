#!/usr/bin/env bash
# Retry transient Gradle downloads for Android and static checks.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
if (( $# == 0 )); then set -- assembleDebug assembleDebugAndroidTest; fi
resolution=()
throttled=false
for delay in 0 cache 30 90 180; do
  mode=()
  if [[ $delay == cache ]]; then
    # A restored Gradle cache may be sufficient even after a remote metadata failure.
    if [[ $throttled != true ]]; then continue; fi
    mode=(--offline)
  elif (( delay > 0 )); then
    # Spread requests from the emulator matrix and quality checks.
    sleep "$((delay + RANDOM % 31))"
    mode=("${resolution[@]}")
  fi
  if ./gradlew --no-daemon --stacktrace --max-workers="${GRADLE_CI_WORKERS:-2}" -Dorg.gradle.parallel=false \
      -Dorg.gradle.jvmargs=-Xmx4g "${mode[@]}" "$@" 2>&1 | tee "$log"; then
    # Keep repository identity stable for later Gradle steps in this job.
    if [[ " ${mode[*]} " == *" -PleeKotlinMirror=true "* && -n ${GITHUB_ENV:-} ]]; then
      echo 'ORG_GRADLE_PROJECT_leeKotlinMirror=true' >> "$GITHUB_ENV"
    fi
    exit 0
  else
    status=${PIPESTATUS[0]}
    if (( status == 0 )); then exit 1; fi
  fi
  if [[ $delay == cache ]]; then
    # Only a cache miss should fall back to online resolution.
    grep -Eqi 'no cached .*available|not available for offline mode|could not resolve plugin artifact' "$log" || exit "$status"
    continue
  fi
  if grep -q 'Received status code 429 from server' "$log"; then
    throttled=true
    if grep -Eq 'repo[.]maven[.]apache[.]org/maven2/org/jetbrains/kotlin/kotlin-build-tools-(impl|compat)/.*Received status code 429' "$log"; then
      resolution=(-PleeKotlinMirror=true)
    fi
  # Gradle can reuse negative plugin metadata between processes.
  elif grep -q 'could not resolve plugin artifact' "$log"; then
    resolution=(--refresh-dependencies)
  fi
  grep -Eq 'Received status code (429|502|503|504) from server|java.net.SocketTimeoutException|could not resolve plugin artifact' "$log" || exit "$status"
done
exit "$status"
