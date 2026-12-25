#!/usr/bin/env bash
# Ensure the current version's "What's New" exists at
# fastlane/metadata/android/en-US/changelogs/<code>.txt.
#
# A committed file wins and is never rewritten (hand-written summary <= 500
# chars). When missing on a stable release, generate it from CHANGELOG.md.
set -euo pipefail
cd "$(dirname "$0")/.."   # repo root

VERSION=$(bash scripts/version_info.sh version)
VERSION_CODE=$(bash scripts/version_info.sh version_code)

if [ "$(bash scripts/version_info.sh channel)" = dev ]; then
  echo "Dev pre-release $VERSION: skipping store What's New generation."
  exit 0
fi

MAX_CHARS=${MAX_CHARS:-500}

CL_DIR="fastlane/metadata/android/en-US/changelogs"
mkdir -p "$CL_DIR"
OUT="$CL_DIR/${VERSION_CODE}.txt"

if [ -s "$OUT" ]; then
  ACTION="Kept"
else
  ACTION="Generated"
  awk -v ver="$VERSION" '
    $0 ~ "^## \\[" ver "\\]" { flag = 1; next }
    /^## \[/ { flag = 0 }
    flag' CHANGELOG.md > "$OUT"
  sed -i -e '/./,$!d' "$OUT"
  [ -s "$OUT" ] || echo "See CHANGELOG.md for $VERSION." > "$OUT"
fi

CHARS=$(python3 -c 'import sys; print(len(open(sys.argv[1], encoding="utf-8").read().strip()))' "$OUT")
echo "$ACTION $OUT (version $VERSION, code $VERSION_CODE, ${CHARS} chars)"

if [ "$CHARS" -gt "$MAX_CHARS" ]; then
  cat >&2 <<MSG
ERROR: $OUT is $CHARS characters, over the $MAX_CHARS-character limit.
Replace it with a hand-written summary under $MAX_CHARS characters and commit it.
MSG
  exit 1
fi
