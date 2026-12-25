#!/usr/bin/env bash
# Print the GitHub release notes for VERSION: its `## [VERSION]` section of
# CHANGELOG.md. A dev pre-release (X.Y.Z-dev or X.Y.Z-dev.N) normally has no
# section of its own, so it falls back to `## [Unreleased]`.
#
#   scripts/release_notes.sh 1.0.0 > release-notes.md
set -euo pipefail
cd "$(dirname "$0")/.."   # repo root

VERSION=${1:?usage: release_notes.sh VERSION}

section() {
  awk -v ver="$1" '
    $0 ~ "^## \\[" ver "\\]" { flag = 1; next }
    /^## \[/ { flag = 0 }
    flag' CHANGELOG.md | sed -e '/./,$!d'
}

NOTES=$(section "$VERSION")
if [[ "$VERSION" == *-dev || "$VERSION" == *-dev.* ]]; then
  [ -n "$NOTES" ] || NOTES=$(section Unreleased)
  printf '%s\n\n' "**测试版（${VERSION%%-*}，GitHub Pre-release）**：与正式版同包名，可在正式版与后续测试版/正式版之间按单调递增的 \`versionCode\` 原位升级。仅当更新工具或应用内更新检查开启「测试版 / 包含预发布」时会收到提示。"
fi
if [ -n "$NOTES" ]; then
  printf '%s\n' "$NOTES"
else
  echo "_No changelog entry for ${VERSION} — see CHANGELOG.md._"
fi
