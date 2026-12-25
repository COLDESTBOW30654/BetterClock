**语言**：简体中文 | [English](en/RELEASING.md)

# BetterClock — 发布指南

BetterClock（桌面显示名 **时钟** / **Clock**）通过 [GitHub Releases](https://github.com/COLDESTBOW30654/BetterClock/releases) 分发。

- **正式版**：当递增后的 `versionName`（`X.Y.Z`）与严格递增的 `versionCode` 推送到 **`main`** 分支时，[`.github/workflows/release.yml`](../.github/workflows/release.yml) 会自动校验、测试、构建并签名发布 `vX.Y.Z` GitHub Release。
- **测试版（可选）**：日常开发留在本地 `dev` 分支，**无需每次推送 `origin/dev`**。如需对外发布测试版（`X.Y.Z-dev.N`），可按需在 GitHub Actions 页面通过 `workflow_dispatch` 手动构建并勾选 `publish_release = true` 发布 Pre-release。

当前基线版本为 `1.0.0`（`versionCode = 1000099`）。

---

## 单一真相源：已提交的版本号

一次发布由提交在 `app/build.gradle.kts` 中的 `versionName` 与 `versionCode` 直接定义，**不再使用末尾 `99` 推导公式，也禁止提前手动打 Tag**：

| 频道 | `versionName` | GitHub Release 标记 | 示例 |
| --- | --- | --- | --- |
| 正式版（`main`） | `X.Y.Z` | 正式版（非 Pre-release） | `1.0.0` (`1000099`)、`1.1.0` (`1000102`) |
| 测试版（`dev`，手动发布） | `X.Y.Z-dev.N`（推荐）或 `X.Y.Z-dev` | Pre-release（预览版） | `1.1.0-dev.1` (`1000100`)、`1.1.0-dev.2` (`1000101`) |

- 正式版与测试版使用**同一包名** `io.github.coldestbow30654.betterclock`，Android 仅按 `versionCode` 判定能否原位覆盖升级。
- `versionCode` 从基线 `1000099` 起**全局严格单调递增（推荐每次 `+1`）**：无论正式版还是测试版，新版本都必须严格大于所有已发布 GitHub Releases 中的最大 `versionCode`（由每个 Release 附带的 `release-meta.json` 记录）。
- 若在 `dev` 已发布 `1.2.0-dev.1` 后需要从 `main` 紧急热修 `1.1.1`，则 `1.1.1` 须取更高的 `versionCode`（例如 `+1`），发布后立即将热修合回 `dev` 并递增发一版 `1.2.0-dev.2`，确保测试用户不丢失新特性。
- 本地校验：
  ```sh
  scripts/version_info.sh
  scripts/version_info.sh --check
  scripts/version_info.sh --check --previous-code <上一版本Code>
  ```

---

## 发布正式版

1. **在本地 `dev` 分支完成全部验证与发布准备。**
2. **更新 `CHANGELOG.md` 与 [`CHANGELOG.en.md`](../CHANGELOG.en.md)。** 将 `## [Unreleased]` 下的条目归档到 `## [X.Y.Z] - YYYY-MM-DD` 标题下（`scripts/release_notes.sh` 会提取该章节作为 Release 说明）。
3. **更新 `app/build.gradle.kts` 中的 `versionName` 与严格递增后的 `versionCode`**（如从 `1000101` 增至 `1000102`）。同时编写本版本的简短更新摘要（不超过 500 字符）：
   - `fastlane/metadata/android/zh-CN/changelogs/<versionCode>.txt`
   - `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`
4. **运行本地校验与 R8 真机检查：**
   ```sh
   bash scripts/version_info.sh --check
   python scripts/check_translations.py
   python scripts/check_store_listing.py
   bash scripts/check_reproducible_release.sh
   scripts/verify-release.sh
   ```
   `verify-release.sh` 会构建 R8 压缩版 `releaseTest`（包名后缀 `.releasetest`，可与正式版共存），在真机上确认首次启动授权、锁屏闹钟响铃、重启存活与核心改动均正常。
5. **合并至 `main` 并推送（确认签名 Secrets 已就绪）。** 无需手动打 Tag；`.github/workflows/release.yml` 会在发布成功后自动创建 `vX.Y.Z` Tag、上传已签名通用包与 4 个分架构 APK（`universal`、`arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64`，通过 `-PsplitAbis=true` 生成且共享同一单调递增 `versionCode`）、通用包 `.sha256`、`SHA256SUMS.txt`、`release-meta.json` 和 R8 `mapping.txt`，并在 Release 正文末尾直接附上完整文件大小与 SHA-256 校验表。

---

## 发布测试版（可选）

1. 在 `dev` 分支将 `versionName` 设为 `"X.Y.Z-dev.1"`，将 `versionCode` 在历史最大值基础上 `+1`。
2. 保持测试改动条目在 `CHANGELOG.md` 的 `## [Unreleased]` 下（`scripts/release_notes.sh` 会自动回退读取）。
3. 如需发布 GitHub Pre-release，在 GitHub Actions 页面对 `dev` 分支手动运行 `release.yml` 并勾选 `publish_release = true`。

---

## 流水线与密钥配置

工作流 [`.github/workflows/release.yml`](../.github/workflows/release.yml) 使用 **JDK 25（Temurin）** 与 Android SDK 37 / build-tools 36.0.0：

- **`detect`**：读取 `version_info.sh`，检查 `refs/tags/v<version>` 是否存在，并拉取历史 GitHub Releases 的 `release-meta.json` 计算最大 `versionCode` 进行严格递增拦截。
- **`release`**：检出子模块 -> 静态检查（`version_info.sh --check`、`check_translations.py`、`check_reproducible_release.sh`、正式版 `check_store_listing.py`）-> `:app:testDebugUnitTest` -> 校验签名 Secrets -> `:app:assembleRelease` -> 生成 `.sha256`、`release-meta.json`、`mapping.txt` 并上传 Artifact -> 仅在已签名且允许发布时创建 GitHub Release。

### GitHub Actions Secrets（仓库 `Settings -> Secrets and variables -> Actions -> Secrets`）

| 密钥 | 必需性 | 用途 |
| --- | --- | --- |
| `KEYSTORE_BASE64` | 签名与发布必需 | Base64 编码的 JKS/keystore 文件（无换行）。务必线下永久备份，丢失后无法原位覆盖升级。 |
| `KEY_ALIAS` | 签名与发布必需 | 签名密钥别名。 |
| `KEY_PASSWORD` | 签名与发布必需 | 签名密钥密码。 |
| `STORE_PASSWORD` | 可选 | Keystore 密码；未配置时默认回退 `KEY_PASSWORD`。 |

若未配齐必需签名 Secret，流水线仅上传未签名 APK Artifact，不会创建 GitHub Release 或 Tag。

## 崩溃反混淆

每次发布均将 `app/build/outputs/mapping/release/mapping.txt` 附带在 Workflow Artifact 与 GitHub Release 中；收到崩溃报告后下载对应版本的 `mapping.txt` 使用 `retrace` 反混淆即可。
