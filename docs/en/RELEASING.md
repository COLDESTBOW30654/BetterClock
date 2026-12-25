**Language**: [简体中文](../RELEASING.md) | English

# BetterClock — releasing

BetterClock (display name **Clock** / **时钟**) is distributed through
[GitHub Releases](https://github.com/COLDESTBOW30654/BetterClock/releases).

- **Stable releases**: pushing a bumped `versionName` (`X.Y.Z`) with a strictly
  increasing `versionCode` to **`main`** triggers
  [`.github/workflows/release.yml`](../../.github/workflows/release.yml) to
  validate, test, build, sign and publish the `vX.Y.Z` GitHub Release.
- **Dev pre-releases (optional)**: daily work stays on local `dev` without
  pushing `origin/dev` on every change. When a public test build is desired
  (`X.Y.Z-dev.N`), run `release.yml` manually via `workflow_dispatch` with
  `publish_release = true` to cut a GitHub pre-release.

Current baseline: `1.0.0` (`versionCode = 1000099`).

---

## Single source of truth: committed version

A release is defined directly by the `versionName` and `versionCode` committed
in `app/build.gradle.kts` — no derived `99` formula, and no manual pre-tagging:

| Channel | `versionName` | GitHub Release flag | Example |
| --- | --- | --- | --- |
| Stable (`main`) | `X.Y.Z` | Release (not pre-release) | `1.0.0` (`1000099`), `1.1.0` (`1000102`) |
| Dev (`dev`, manual dispatch) | `X.Y.Z-dev.N` (recommended) or `X.Y.Z-dev` | Pre-release | `1.1.0-dev.1` (`1000100`), `1.1.0-dev.2` (`1000101`) |

- Stable and dev builds share the same `applicationId`
  (`io.github.coldestbow30654.betterclock`); Android checks only `versionCode`
  for in-place upgrades.
- `versionCode` strictly increases **globally by `+1`** from the `1000099`
  baseline across both dev and stable releases. CI reads `release-meta.json`
  from previous GitHub Releases and fails if the new `versionCode` is not
  strictly higher.
- If a hotfix (e.g. `1.1.1`) must be cut from `main` after `dev` already shipped
  `1.2.0-dev.1`, give `1.1.1` the next highest `versionCode`, then merge the
  hotfix back into `dev` and bump to `1.2.0-dev.2` so testers keep new features.
- Local checks:
  ```sh
  scripts/version_info.sh
  scripts/version_info.sh --check
  scripts/version_info.sh --check --previous-code <prevCode>
  ```

---

## Cutting a stable release

1. **Finish verification on local `dev`.**
2. **Update `CHANGELOG.md` and [`CHANGELOG.en.md`](../../CHANGELOG.en.md).**
   Move entries under `## [Unreleased]` to `## [X.Y.Z] - YYYY-MM-DD`.
3. **Bump `versionName` and strictly increment `versionCode`** in
   `app/build.gradle.kts`. Add concise `<= 500`-char What's New notes:
   - `fastlane/metadata/android/zh-CN/changelogs/<versionCode>.txt`
   - `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`
4. **Run checks and the on-device R8 gate:**
   ```sh
   bash scripts/version_info.sh --check
   python scripts/check_translations.py
   python scripts/check_store_listing.py
   bash scripts/check_reproducible_release.sh
   scripts/verify-release.sh
   ```
5. **Merge into `main` and push** (once signing secrets are configured). No
   manual tag push is needed; `.github/workflows/release.yml` creates `vX.Y.Z`,
   attaches the signed universal and per-ABI APKs (`universal`, `arm64-v8a`,
   `armeabi-v7a`, `x86`, `x86_64`, built with `-PsplitAbis=true` and sharing the
   same monotonic `versionCode`), universal `.sha256`, `SHA256SUMS.txt`,
   `release-meta.json` and R8 `mapping.txt`, and appends the full SHA-256 table
   to the release notes.

---

## Cutting a dev pre-release (optional)

1. On `dev`, set `versionName = "X.Y.Z-dev.1"` and increment `versionCode` by
   `+1` above the highest previously released code.
2. Keep test notes under `## [Unreleased]` in `CHANGELOG.md` (used
   automatically by `scripts/release_notes.sh`).
3. Trigger `release.yml` via `workflow_dispatch` on `dev` with
   `publish_release = true` to publish a GitHub pre-release.

---

## Pipeline and secrets

[`.github/workflows/release.yml`](../../.github/workflows/release.yml) runs on
**JDK 25 (Temurin)** with Android SDK 37 / build-tools 36.0.0:

- **`detect`**: resolves `version_info.sh`, checks `refs/tags/v<version>`, and
  reads `release-meta.json` from existing GitHub Releases to enforce monotonic
  `versionCode`.
- **`release`**: recursive checkout -> static checks (`version_info.sh --check`,
  `check_translations.py`, `check_reproducible_release.sh`, and
  `check_store_listing.py` on stable) -> `:app:testDebugUnitTest` -> signing
  check -> `:app:assembleRelease` -> uploads `.apk`, `.sha256`,
  `release-meta.json`, and `mapping.txt` -> creates GitHub Release only when
  signed and publishing.

### GitHub Actions Secrets (`Settings -> Secrets and variables -> Actions -> Secrets`)

| Secret | Requirement | Purpose |
| --- | --- | --- |
| `KEYSTORE_BASE64` | Required for signing & release | Base64-encoded JKS/keystore (no line wraps). Back it up permanently. |
| `KEY_ALIAS` | Required for signing & release | Signing key alias. |
| `KEY_PASSWORD` | Required for signing & release | Signing key password. |
| `STORE_PASSWORD` | Optional | Keystore password (defaults to `KEY_PASSWORD`). |

Without all three required signing secrets, CI uploads only an unsigned APK
artifact and skips creating a tag or GitHub Release.

## Crash deobfuscation

Every release attaches `mapping.txt` to both the workflow artifact and GitHub
Release. Download the matching `mapping.txt` and run `retrace` against any
reported stack trace.
