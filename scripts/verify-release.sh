#!/usr/bin/env bash
#
# Build the release-candidate APK and install it on a connected device for the
# mandatory pre-release on-device check (see docs/RELEASING.md).
#
# It builds the `releaseTest` variant: the same R8 shrinking + obfuscation and
# resource shrinking as the published `release` build, but debug-signed and
# with a `.releasetest` applicationId suffix so it installs alongside the
# production and debug apps. This is what surfaces release-only breakage (R8
# stripping) and first-run states (permission not yet granted) that the
# unminified debug build — or a device that already holds the permission —
# silently hides.
#
# Usage: scripts/verify-release.sh
set -euo pipefail

cd "$(dirname "$0")/.."

PKG="io.github.coldestbow30654.betterclock.releasetest"
APK="app/build/outputs/apk/releaseTest/app-releaseTest.apk"

echo "==> Building release-candidate APK (releaseTest, R8 minified)…"
./gradlew :app:assembleReleaseTest

echo "==> Installing $PKG …"
adb install -r "$APK"

echo "==> Resetting to a first-run state (revoking runtime permissions)…"
# Force the permission-not-granted state so the onboarding path is exercised
# every time — R8-only breakage and first-run crashes never show up in the
# unminified debug build, nor on a device that already holds the permission.
adb shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

echo
echo "Installed and reset. Now verify ON THE DEVICE before releasing:"
echo "  1. Launch from a clean state — no crash, notification permission is asked for."
echo "  2. Set an alarm a minute out. Lock the device. It must ring, over the lock"
echo "     screen, with sound and vibration, and snooze and dismiss must both work."
echo "  3. Reboot with that alarm still armed — it must survive and still fire."
echo "  4. Start a timer and a stopwatch, background the app, confirm both keep"
echo "     time and stay controllable from the notification shade."
echo "  5. Exercise the release's headline changes end to end."
echo
echo "Watch for crashes with:  adb logcat -b crash"
echo "Only merge the release branch to main once all of the above pass on a device"
echo "(the merge is what publishes the release — see docs/RELEASING.md)."
