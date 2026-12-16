#!/usr/bin/env bash
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export GITHUB_REPOSITORY=sample/test
export EXPECTED=$(git rev-parse HEAD)
gh() {
  [[ "$2" == *"event=push&branch=main&head_sha=$EXPECTED&"* ]] || return 2
  if [[ "$2" == *quality.yml* ]]; then echo "$QUALITY"; else echo "$EXPECTED completed success"; fi
}
export -f gh
QUALITY="$EXPECTED completed success" bash scripts/check_release_ci.sh
for value in "" "other completed success" "$EXPECTED completed failure" "$EXPECTED in_progress "; do
  if QUALITY="$value" bash scripts/check_release_ci.sh >/dev/null; then exit 1; fi
done
script="$PWD/scripts/prepare_instrumentation.sh"
cd "$tmp"
cat >gradlew <<'STUB'
#!/usr/bin/env bash
echo attempt >> calls
if [[ " $* " == *" --offline "* ]]; then
  [[ $(wc -l < calls) == 2 && " $* " != *" --refresh-dependencies "* ]] || exit 8
  if [[ "$MODE" == cached ]]; then exit 0; fi
  if [[ "$MODE" == offline_compile ]]; then exit 7; fi
  echo 'No cached version of kotlin available for offline mode.'
  exit 6
fi
if [[ "$MODE" == plugin ]]; then
  if [[ $(wc -l < calls) == 1 ]]; then
    echo 'could not resolve plugin artifact'
    exit 4
  fi
  [[ " $* " == *" --refresh-dependencies "* && " $* " == *" assembleDebugAndroidTest "* ]] || exit 5
  exit 0
fi
if [[ "$MODE" == compile ]]; then exit 3; fi
if [[ "$MODE" == mirror ]]; then
  if [[ $(wc -l < calls) == 1 ]]; then
    echo 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-build-tools-impl/2.4.21/test.pom Received status code 429 from server'
    exit 4
  fi
  [[ " $* " == *" -PleeKotlinMirror=true "* ]] || exit 9
  exit 0
fi
if [[ "$MODE" == recovered && $(wc -l < calls) == 3 ]]; then
  [[ " $* " != *" -PleeKotlinMirror=true "* ]] || exit 10
  exit 0
fi
echo 'Received status code 429 from server'
exit 4
STUB
chmod +x gradlew
sleep() { :; }
export -f sleep
for MODE in mirror recovered cached offline_compile plugin compile exhausted; do
  export MODE
  : > calls
  status=0
  : > test-env
  GITHUB_ENV="$PWD/test-env" bash "$script" >/dev/null || status=$?
  if [[ $MODE == mirror ]]; then
    grep -qx 'ORG_GRADLE_PROJECT_leeKotlinMirror=true' test-env
  else
    [[ ! -s test-env ]]
  fi
  case "$MODE" in
    mirror|recovered) [[ "$status:$(wc -l < calls)" == 0:3 ]] ;;
    offline_compile) [[ "$status:$(wc -l < calls)" == 7:2 ]] ;;
    cached|plugin) [[ "$status:$(wc -l < calls)" == 0:2 ]] ;;
    compile) [[ "$status:$(wc -l < calls)" == 3:1 ]] ;;
    exhausted) [[ "$status:$(wc -l < calls)" == 4:5 ]] ;;
  esac
done
