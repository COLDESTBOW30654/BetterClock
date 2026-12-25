#!/usr/bin/env bash
# Single source of truth for reading and checking the committed versionName and
# versionCode in app/build.gradle.kts.
#
# Versioning scheme (same applicationId for stable and dev builds):
#   versionName             channel   prerelease
#   X.Y.Z                   stable    false
#   X.Y.Z-dev               dev       true
#   X.Y.Z-dev.N (N >= 1)    dev       true   (recommended for multiple test builds)
#
# versionCode is a globally strictly monotonic integer committed directly in
# app/build.gradle.kts (baseline: 1.0.0 -> 1000099; increment by +1 for every
# subsequent dev or stable release, never rolling back).
#
# Usage:
#   scripts/version_info.sh                         print key=value lines
#   scripts/version_info.sh <key>                   print a single value
#   scripts/version_info.sh --check                 validate format and >= 1000099
#   scripts/version_info.sh --check --previous-code <N>
#                                                   also require versionCode > N
set -euo pipefail
cd "$(dirname "$0")/.."   # repo root

GRADLE="app/build.gradle.kts"
MIN_BASELINE_CODE=1000099

NAME=$(grep -oP 'versionName\s*=\s*"\K[^"]+' "$GRADLE" || true)
CODE=$(grep -oP 'versionCode\s*=\s*\K[0-9]+' "$GRADLE" || true)
[ -n "$NAME" ] || { echo "No versionName in $GRADLE" >&2; exit 1; }
[ -n "$CODE" ] || { echo "No versionCode in $GRADLE" >&2; exit 1; }

if [[ ! "$NAME" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)(-dev(\.([0-9]+))?)?$ ]]; then
  echo "versionName '$NAME' must be X.Y.Z, X.Y.Z-dev, or X.Y.Z-dev.N" >&2
  exit 1
fi
MAJOR=$((10#${BASH_REMATCH[1]}))
MINOR=$((10#${BASH_REMATCH[2]}))
PATCH=$((10#${BASH_REMATCH[3]}))
DEV_PART=${BASH_REMATCH[4]:-}
DEV_NUM=${BASH_REMATCH[6]:-}
BASE="$MAJOR.$MINOR.$PATCH"

if [ -n "$DEV_PART" ]; then
  if [ -n "$DEV_NUM" ] && [ "$((10#$DEV_NUM))" -lt 1 ]; then
    echo "versionName '$NAME': dev iteration number must be >= 1" >&2
    exit 1
  fi
  CHANNEL=dev
  PRERELEASE=true
else
  CHANNEL=stable
  if [ "$MAJOR" -eq 0 ]; then
    PRERELEASE=true
  else
    PRERELEASE=false
  fi
fi

CODE_NUM=$((10#$CODE))

if [ "${1:-}" = "--check" ]; then
  PREV=""
  if [ "${2:-}" = "--previous-code" ]; then
    PREV="${3:-}"
    if ! [[ "$PREV" =~ ^[0-9]+$ ]]; then
      echo "Invalid --previous-code value '$PREV'" >&2
      exit 2
    fi
  fi
  if [ "$CODE_NUM" -lt "$MIN_BASELINE_CODE" ]; then
    echo "ERROR: versionCode ($CODE_NUM) is below the 1.0.0 baseline ($MIN_BASELINE_CODE)." >&2
    exit 1
  fi
  if [ -n "$PREV" ] && [ "$CODE_NUM" -le "$((10#$PREV))" ]; then
    echo "ERROR: versionCode ($CODE_NUM) must be strictly greater than previous released versionCode ($PREV)." >&2
    exit 1
  fi
  echo "OK: versionName $NAME -> versionCode $CODE_NUM ($CHANNEL, prerelease=$PRERELEASE)."
  exit 0
fi

case "${1:-}" in
  "")
    printf 'version=%s\nversion_code=%s\nbase_version=%s\nchannel=%s\nprerelease=%s\n' \
      "$NAME" "$CODE_NUM" "$BASE" "$CHANNEL" "$PRERELEASE"
    ;;
  version) echo "$NAME" ;;
  version_code) echo "$CODE_NUM" ;;
  base_version) echo "$BASE" ;;
  channel) echo "$CHANNEL" ;;
  prerelease) echo "$PRERELEASE" ;;
  *) echo "Unknown key '$1'" >&2; exit 2 ;;
esac
