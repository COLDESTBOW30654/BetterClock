**Language**: [简体中文](../RELEASING.md) | English

# BetterClock — releasing

BetterClock (display name **Clock** / **时钟**) is distributed through
[GitHub Releases](https://github.com/COLDESTBOW30654/BetterClock/releases). When a
**bumped `versionName` is pushed to `main` (stable) or `release/**` (beta
pre-release)**, [`.github/workflows/release.yml`](../../.github/workflows/release.yml)
builds the release APK and SHA-256 checksum automatically; when signing secrets
are configured, it signs the APK and creates the matching `vX.Y.Z` (or
`vX.Y.Z-beta.N`) tag and GitHub Release. Without signing secrets, it still
builds an unsigned release APK and uploads it as a workflow artifact without
creating a release.

Before a stable release you can ship **betas** (`X.Y.Z-beta.N`) from a
`release/**` branch as GitHub pre-releases. See [Cutting a beta](#cutting-a-beta).

The currently committed version is `1.0.0` (`versionCode = 1000099`).

---

## The source of truth: the committed version

A release is defined by the `versionName`/`versionCode` committed in
`app/build.gradle.kts`, **not** by a hand-pushed tag:

- `versionName` = `MAJOR.MINOR.PATCH` (e.g. `1.0.0`, `1.0.1`), or
  `MAJOR.MINOR.PATCH-beta.N` for a beta (e.g. `1.0.1-beta.1`)
- `versionCode` is derived from it by `scripts/version_info.sh`:

| `versionName` | `versionCode` | Example |
| --- | --- | --- |
| `X.Y.Z-beta.N` (N = 1–98) | `X*1000000 + Y*10000 + Z*100 + N` | `1.0.0-beta.2` → `1000002` |
| `X.Y.Z` | `X*1000000 + Y*10000 + Z*100 + 99` | `1.0.0` → `1000099` |

A beta's code sits below its own stable release and above everything before
it, so a beta install updates in place to the next beta and then to the stable
version. `MINOR` and `PATCH` each have room for 0–99.
Run `scripts/version_info.sh` to see what the committed version resolves to, and
`scripts/version_info.sh --check` to verify that the committed `versionCode`
matches the derived value.

The release pipeline reads `versionName`, pins `versionCode` to the derived
value, runs unit tests, builds, and—when signed and publishing—creates the tag
`v<versionName>` at that commit. The tag is an **output** of a successful
release, not its trigger, so a tag always marks a fully-shipped version (and a
failure before publish leaves no tag, so re-running the workflow safely
retries).

---

## Cutting a release

1. **Assemble the release branch.** Create `release/vX.Y.Z` and merge the
   feature/fix branches for this release into it. Everything below happens on
   that branch, before it reaches `main`. To ship betas first, follow
   [Cutting a beta](#cutting-a-beta) from here and come back to step 2 when
   going stable.
2. **Update `CHANGELOG.md` (and [`CHANGELOG.en.md`](../../CHANGELOG.en.md)).**
   Move the `## [Unreleased]` items under a new `## [X.Y.Z]` heading (Keep a
   Changelog format). `scripts/release_notes.sh` extracts the text between that
   heading and the next `## [` in `CHANGELOG.md` as the GitHub Release notes.
   The heading **must** match the version exactly.
3. **Bump the committed `versionName`** (and `versionCode`, printed by
   `scripts/version_info.sh`) in `app/build.gradle.kts`. **This bump is what
   triggers the release** when the branch merges to `main`.
   Update this version's **"What's New"** entries under
   `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` (e.g.
   `en-US` and `zh-CN`, such as `1000099.txt`), each a short summary **under 500
   characters**. `scripts/sync_changelog_to_fastlane.sh` keeps a committed
   `en-US` file as it is and only generates one from `CHANGELOG.md` when it is
   missing.
4. **Verify the release build on a real device.** This is the mandatory gate:
   ```sh
   scripts/verify-release.sh
   ```
   It builds the `releaseTest` variant (same R8 config as `release`, debug-signed
   with a `.releasetest` suffix so `io.github.coldestbow30654.betterclock.releasetest`
   installs alongside the real app) and resets it to a first-run state. Then, on
   the device:
   - launch from a **clean / permission-not-granted** state: notification
     permission is asked for, no crash;
   - set an alarm a minute out and lock the device: it must ring over the lock
     screen with sound and vibration, and snooze and dismiss must both work;
   - reboot with that alarm armed: it must survive and still fire;
   - start a timer and the stopwatch, background the app: both keep time and
     stay controllable from the notification shade;
   - exercise this release's headline changes.

   The script prints the same list.

   Only proceed once all of that passes on-device.
5. **Merge and push `release/vX.Y.Z` to `main`.** There is no manual tagging.
   The push triggers `.github/workflows/release.yml`, which detects the new
   version, runs unit tests, builds, signs, and creates the `vX.Y.Z` tag and
   GitHub Release.

> The `releaseTest` build type exists only for step 4 and is never published.
> The pipeline always builds and signs the real `release` variant.

---

## Cutting a beta

A beta is a test build of the next version, published as a **pre-release on
GitHub Releases**. When signed with the release app key, testers can install it
over their stable install and update in place to later betas and to the stable
release.

1. **On `release/vX.Y.Z`**, with the features merged in, set
   `versionName = "X.Y.Z-beta.1"` and the matching `versionCode`
   (`scripts/version_info.sh` prints it; e.g. `1.0.1-beta.1` → `1000101`).
   `scripts/release_notes.sh` reads a `## [X.Y.Z-beta.N]` section of
   `CHANGELOG.md` if present, otherwise falling back to `## [Unreleased]`. Keep
   entries under `## [Unreleased]` while betas are going out and move them to
   `## [X.Y.Z]` when going stable.
2. **Optionally verify it on a device** with `scripts/verify-release.sh`, as for
   a stable release.
3. **Push the `release/vX.Y.Z` branch to GitHub.**
   `.github/workflows/release.yml` detects a beta version without a tag, runs
   unit tests, builds the APK, generates `.sha256`, and—when signing secrets are
   configured—creates the `vX.Y.Z-beta.N` tag and a GitHub **pre-release**
   attaching `BetterClock-v<version>.apk`, `.sha256`, and R8 `mapping.txt`.
4. **Next round:** bump to `-beta.2` (and its `versionCode`) and push again.
5. **Going stable:** set `versionName = "X.Y.Z"` and its `versionCode` (e.g.
   `1.0.1` → `1000199`), then continue from step 2 of
   [Cutting a release](#cutting-a-release).

Who gets a beta:

- **GitHub Releases**: flagged as a *Pre-release*.
- **Obtainium** and similar GitHub Release trackers: only with *Include
  prereleases* switched on; everyone else stays on stable.

Guards: the `detect` job in `.github/workflows/release.yml` refuses a beta
version pushed to `main` and skips non-beta versions pushed to `release/**`.

---

## What the pipeline does

The repository uses a single GitHub Actions workflow,
[`.github/workflows/release.yml`](../../.github/workflows/release.yml), split into
`detect` and `release` jobs:

- **`detect` job** (on push to `main` / `release/**`, and `workflow_dispatch`):
  reads version and channel from `scripts/version_info.sh` and checks
  `refs/tags/v<version>` via `git ls-remote --exit-code --tags origin`.
  - Push to `main`: accepts `stable` only; builds and publishes if the tag does
    not exist yet.
  - Push to `release/**`: accepts `beta` only; builds and publishes as a
    pre-release if the tag does not exist yet.
  - Ordinary pushes whose version tag already exists are skipped.
- **`release` job** (runs when `should_build == 'true'`):
  1. Checks out with `submodules: recursive` (fetching `floret-kit`);
  2. Installs JDK 17 (Temurin) and Android SDK packages (`platform-tools`,
     `platforms;android-37.0`, `build-tools;36.0.0`);
  3. Pins `versionCode` in `app/build.gradle.kts` to the derived value and runs
     `./gradlew testDebugUnitTest`;
  4. Checks signing secrets (`KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`);
     writes a temporary keystore and `key.properties` if all three are present,
     runs `./gradlew assembleRelease`, and removes the temporary keystore files
     under `if: always()`;
  5. Stages assets in `dist/` (`BetterClock-v<version>.apk` when signed or
     `BetterClock-v<version>-unsigned.apk` when unsigned, plus `.sha256` and R8
     `mapping.txt` if produced) and generates `release-notes.md` via
     `scripts/release_notes.sh`;
  6. Uploads the `BetterClock-v<version>` workflow artifact;
  7. Runs `gh release create` only when signed and `should_publish == 'true'`.

### Manual trigger (`workflow_dispatch`)

Running `release.yml` manually from the GitHub Actions tab always builds and
uploads the workflow artifact:

- With `publish_release = true`, it also creates the GitHub Release if
  `v<version>` does not exist yet (and signing secrets are configured);
- If the tag already exists, it builds and uploads the artifact only without
  overwriting the existing release.

### Local verification scripts

Helper scripts available locally for PRs and release checks:

- `scripts/version_info.sh --check`: verifies committed `versionCode` matches
  `versionName`;
- `scripts/check_reproducible_release.sh`: checks reproducibility invariants
  across the root project and `floret-kit`;
- `scripts/check_translations.py`: checks string and plural parity across
  `values/`, `values-zh/`, and `values-en/`;
- `scripts/check_store_listing.py`: validates text lengths and image rules under
  `fastlane/metadata/android/`.

---

## Secrets (GitHub → repo Settings → Secrets and variables → Actions → Secrets)

| Secret | Requirement | Purpose |
| --- | --- | --- |
| `KEYSTORE_BASE64` | Required for signing & release | Base64-encoded JKS/keystore file. Losing it means existing installs cannot be updated in place. |
| `KEY_ALIAS` | Required for signing & release | Signing key alias. |
| `KEY_PASSWORD` | Required for signing & release | Signing key password. |
| `STORE_PASSWORD` | Optional | Keystore password; defaults to `KEY_PASSWORD` when unset. |

If the three required signing secrets are not all configured, the workflow logs
a warning, builds an unsigned release APK
(`BetterClock-v<version>-unsigned.apk`), uploads it as a workflow artifact only,
and skips creating a GitHub Release. `GITHUB_TOKEN` is supplied automatically
by GitHub Actions (the job declares `permissions: contents: write`).

---

## Store listings (single source of truth)

App titles, short and full descriptions, "What's New" notes, and icons live
under **`fastlane/metadata/android/<locale>/`** (currently `en-US` and `zh-CN`):

```
fastlane/metadata/android/
  en-US/                      default English fallback and icon assets
    title.txt                 ≤ 30 chars
    short_description.txt     ≤ 80 chars
    full_description.txt      ≤ 4000 chars
    changelogs/<code>.txt     ≤ 500 chars
    images/
      icon.png                512×512, 32-bit PNG
  zh-CN/                      Simplified Chinese copy and changelogs
    title.txt
    short_description.txt
    full_description.txt
    changelogs/<code>.txt
```

`scripts/check_store_listing.py` checks the tree against store limits; add
`--complete` to also require the full graphics set and current version's
changelog.

## Crash deobfuscation

When R8 produces `app/build/outputs/mapping/release/mapping.txt`, the pipeline
attaches it as `mapping.txt` to both the workflow artifact
(`BetterClock-v<version>`) and the GitHub Release. To deobfuscate a user stack
trace, download `mapping.txt` for that version and run it through `retrace`.
