#!/usr/bin/env bash
set -euo pipefail
sha=$(git rev-parse HEAD)
for workflow in android-build.yml quality.yml; do
  result=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/$workflow/runs?event=push&branch=main&head_sha=$sha&per_page=1" \
    --jq '.workflow_runs[0] | [.head_sha, .status, .conclusion] | join(" ")')
  if [[ "$result" != "$sha completed success" ]]; then
    echo "::error::Se requiere $workflow satisfactorio en main para $sha"
    exit 1
  fi
done
