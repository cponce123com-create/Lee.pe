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
if [[ "$MODE" == plugin ]]; then
  if [[ $(wc -l < calls) == 1 ]]; then
    echo 'could not resolve plugin artifact'
    exit 4
  fi
  [[ " $* " == *" --refresh-dependencies "* && " $* " == *" assembleDebugAndroidTest "* ]] || exit 5
  exit 0
fi
if [[ "$MODE" == compile ]]; then exit 3; fi
if [[ "$MODE" == recovered && $(wc -l < calls) == 2 ]]; then exit 0; fi
echo 'Received status code 429 from server'
exit 4
STUB
chmod +x gradlew
sleep() { :; }
export -f sleep
for MODE in recovered plugin compile exhausted; do
  export MODE
  : > calls
  status=0
  bash "$script" >/dev/null || status=$?
  case "$MODE" in
    recovered|plugin) [[ "$status:$(wc -l < calls)" == 0:2 ]] ;;
    compile) [[ "$status:$(wc -l < calls)" == 3:1 ]] ;;
    exhausted) [[ "$status:$(wc -l < calls)" == 4:3 ]] ;;
  esac
done
