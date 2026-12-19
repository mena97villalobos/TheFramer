#!/bin/bash
# Decides what one CI run does, and prints it as key=value lines for $GITHUB_OUTPUT:
#   tier       gate (detekt and unit tests) or full (the gate, then everything else)
#   workflows  true when a file under .github changed, so the workflow audit runs
# Reads EVENT, BASE, HEAD_REF and INPUT_TIER from the environment (ci.yml sets them).
#   main, a manual run, a Renovate branch, or a pull request that changes the build: full.
#   Any other pull request: gate.
# When the changed files cannot be listed, it answers full and true.
# Try it locally: EVENT=pull_request BASE=origin/main HEAD_REF=my-branch .github/scripts/ci-plan.sh
set -euo pipefail

say() { printf 'tier=%s\nworkflows=%s\n' "$1" "$2"; exit 0; }

base="${BASE:-}"
case "${EVENT:-}" in
  workflow_dispatch) say "${INPUT_TIER:-full}" true ;;
  pull_request) tier=gate; range="$base...HEAD" ;;
  *) tier=full; range="$base..HEAD" ;;
esac

case "${HEAD_REF:-}" in renovate/*) tier=full ;; esac

case "$base" in ''|0000000000000000000000000000000000000000) say full true ;; esac
git cat-file -e "$base^{commit}" 2>/dev/null || say full true

workflows=false
while IFS= read -r f; do
  case "$f" in
    .github/*) workflows=true; tier=full ;;
    gradle/*|*.gradle.kts|gradle.properties|gradlew|gradlew.bat|renovate.json|deploy/*|Dockerfile|*/Dockerfile|scripts/check.sh)
      tier=full ;;
  esac
done < <(git diff --name-only "$range")

say "$tier" "$workflows"
