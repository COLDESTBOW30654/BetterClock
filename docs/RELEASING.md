**语言**：简体中文 | [English](en/RELEASING.md)

# BetterClock — 发布指南

BetterClock（桌面显示名 **时钟** / **Clock**）通过 [GitHub Releases](https://github.com/COLDESTBOW30654/BetterClock/releases) 分发。当**递增后的 `versionName` 推送到 `main`（正式版）或 `release/**`（Beta 预发布）**时，[`.github/workflows/release.yml`](../.github/workflows/release.yml) 会自动完成构建；若已配置签名 Secret，则会签名 APK 并自动创建对应的 `vX.Y.Z`（或 `vX.Y.Z-beta.N`）标签与 GitHub Release。若未配置签名 Secret，工作流仍会构建未签名 APK 并作为 Workflow Artifact 上传，不会创建 Release。

在正式版发布之前，你可以从 `release/**` 分支发布 **Beta 版**（`X.Y.Z-beta.N`），标记为 GitHub 预发布（pre-release）。详见[发布 Beta 版](#发布-beta-版)。

当前已提交的版本为 `1.0.0`（`versionCode = 1000099`）。

---

## 单一真相源：已提交的版本号

一次发布由提交在 `app/build.gradle.kts` 中的 `versionName`/`versionCode` 定义，**而不是**由手动推送的标签定义：

- `versionName` = `MAJOR.MINOR.PATCH`（例如 `1.0.0`、`1.0.1`），Beta 版为 `MAJOR.MINOR.PATCH-beta.N`（例如 `1.0.1-beta.1`）
- `versionCode` 由 `scripts/version_info.sh` 根据 `versionName` 推导得出：

| `versionName` | `versionCode` | 示例 |
| --- | --- | --- |
| `X.Y.Z-beta.N`（N = 1–98） | `X*1000000 + Y*10000 + Z*100 + N` | `1.0.0-beta.2` → `1000002` |
| `X.Y.Z` | `X*1000000 + Y*10000 + Z*100 + 99` | `1.0.0` → `1000099` |

Beta 版的版本号数值位于对应正式版之下、所有此前版本之上，因此安装了 Beta 版的用户可以原地升级到下一个 Beta 版，再升级到正式版。`MINOR` 和 `PATCH` 各有 0–99 的取值空间。
运行 `scripts/version_info.sh` 可查看当前提交的版本会解析为什么值；运行 `scripts/version_info.sh --check` 可验证已提交的 `versionCode` 是否与推导值一致。

发布流水线会读取 `versionName`，将 `versionCode` 固定为推导值，执行单元测试与构建，并在已配置签名且允许发布时于该提交上创建标签 `v<versionName>`。标签是成功发布的**产物**，而非触发器，因此标签始终指向已完整发布的版本（若发布前失败则不会留下标签，重新运行工作流即可安全重试）。

---

## 发布正式版

1. **组装发布分支。** 创建 `release/vX.Y.Z`，并将本版本包含的特性/修复分支合并进去。以下所有操作都在该分支上完成，然后再合入 `main`。如果要先发布 Beta 版，请先从这里转到[发布 Beta 版](#发布-beta-版)，等准备发正式版时再回到第 2 步。
2. **更新 `CHANGELOG.md`（及 [`CHANGELOG.en.md`](../CHANGELOG.en.md)）。** 将 `## [Unreleased]` 下的条目移动到新建的 `## [X.Y.Z]` 标题下（采用 Keep a Changelog 格式）。`scripts/release_notes.sh` 会提取 `CHANGELOG.md` 中该标题与下一个 `## [` 之间的文本作为 GitHub Release 发布说明。标题**必须**与版本号完全一致。
3. **递增已提交的 `versionName`**（以及 `scripts/version_info.sh` 输出的 `versionCode`），位置在 `app/build.gradle.kts`。**正是这次版本号递增在合入 `main` 时触发发布。**
   同时按需编写本版本的**“更新内容”（What's New）**：路径为 `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`（例如 `en-US`、`zh-CN`，如 `1000099.txt`），每份保持为**不超过 500 个字符**的简短摘要。`scripts/sync_changelog_to_fastlane.sh` 会原样保留已提交的 `en-US` 文件，仅在该文件缺失时才会从 `CHANGELOG.md` 生成。
4. **在真机上验证发布构建。** 这是强制卡点：
   ```sh
   scripts/verify-release.sh
   ```
   该脚本会构建 `releaseTest` 变体（与 `release` 使用相同的 R8 配置，以调试密钥签名并带有 `.releasetest` 包名后缀，包名为 `io.github.coldestbow30654.betterclock.releasetest`，因此可与正式应用共存安装），并将其重置为首次启动状态。然后在设备上执行以下检查：
   - 从**干净 / 未授权状态**启动：会请求通知权限，且无崩溃；
   - 设置一个一分钟后的闹钟并锁屏：闹钟必须在锁屏上方响起并伴有声音和振动，且贪睡与关闭都能正常工作；
   - 在该闹钟启用状态下重启设备：闹钟必须存活并照常触发；
   - 启动一个计时器和秒表并将应用切至后台：两者都能继续走时，且可从通知栏控制；
   - 完整操作本版本的重点变更。

   脚本也会打印同样的检查清单。

   只有在真机上全部通过后才能继续。
5. **将 `release/vX.Y.Z` 合入 `main` 并推送。** 无需手动打标签。推送动作会触发 `.github/workflows/release.yml`，由它检测新版本、运行单元测试、构建并签名 APK，创建 `vX.Y.Z` 标签与 GitHub Release。

> `releaseTest` 构建类型仅用于第 4 步，绝不会被发布。流水线始终构建并签名真正的 `release` 变体。

---

## 发布 Beta 版

Beta 版是下一版本的测试构建，在 GitHub Releases 上以**预发布（pre-release）**形式发布。当使用正式签名密钥构建时，测试者可以直接覆盖安装在稳定版之上，后续也能原地升级到更新的 Beta 版及最终正式版。

1. **在 `release/vX.Y.Z` 分支上**合并完所有特性后，将 `versionName` 设为 `"X.Y.Z-beta.1"`，并设置匹配的 `versionCode`（`scripts/version_info.sh` 会打印该值；例如 `1.0.1-beta.1` → `1000101`）。`scripts/release_notes.sh` 会优先读取 `CHANGELOG.md` 的 `## [X.Y.Z-beta.N]` 章节，若不存在则回退到 `## [Unreleased]`。因此在发 Beta 期间请把条目留在 `## [Unreleased]` 下，等到发正式版时再挪到 `## [X.Y.Z]`。
2. **可选地通过 `scripts/verify-release.sh` 在真机上验证**，流程与正式版相同。
3. **将 `release/vX.Y.Z` 分支推送到 GitHub。** `.github/workflows/release.yml` 会检测到尚无标签的 Beta 版本，运行单元测试、构建 APK、生成 `.sha256`；若配置了签名 Secret，则创建 `vX.Y.Z-beta.N` 标签并发布附带 `BetterClock-v<version>.apk`、`.sha256` 和 R8 `mapping.txt` 的 GitHub **预发布**。
4. **下一轮迭代：** 递增到 `-beta.2`（及对应的 `versionCode`）并再次推送。
5. **转入正式版：** 将 `versionName` 设为 `"X.Y.Z"` 并更新对应的 `versionCode`（例如 `1.0.1` → `1000199`），然后从[发布正式版](#发布正式版)的第 2 步继续。

谁会收到 Beta 版：

- **GitHub Releases**：标记为 *Pre-release*。
- **Obtainium** 等订阅 GitHub Releases 的用户：仅当开启 *Include prereleases* 时才会收到；其余用户停留在稳定版。

防护机制：`.github/workflows/release.yml` 的 `detect` 任务会拒绝将 Beta 版本直接推送到 `main`，并在 `release/**` 分支上跳过非 Beta 版本。

---

## 流水线的工作内容

仓库使用单一的 GitHub Actions 工作流 [`.github/workflows/release.yml`](../.github/workflows/release.yml)，由 `detect` 和 `release` 两个任务组成：

- **`detect` 任务**（响应 `main` / `release/**` 推送及 `workflow_dispatch`）：调用 `scripts/version_info.sh` 解析版本与通道，并用 `git ls-remote --exit-code --tags origin` 检查 `refs/tags/v<version>` 是否已存在。
  - 推送到 `main`：仅允许 `stable` 通道；若对应标签不存在则构建并发布。
  - 推送到 `release/**`：仅允许 `beta` 通道；若对应标签不存在则构建并发布为预发布。
  - 已有标签的普通推送会直接跳过，不执行构建。
- **`release` 任务**（仅在 `should_build == 'true'` 时运行）：
  1. 使用 `submodules: recursive` 检出代码（拉取 `floret-kit` 子模块）；
  2. 配置 JDK 17（Temurin）与 Android SDK（`platform-tools`、`platforms;android-37.0`、`build-tools;36.0.0`）；
  3. 将 `app/build.gradle.kts` 中的 `versionCode` 固定为推导值，并运行 `./gradlew testDebugUnitTest`；
  4. 检查签名 Secret（`KEYSTORE_BASE64`、`KEY_ALIAS`、`KEY_PASSWORD`）；若全部配置则写入临时 keystore 与 `key.properties` 并执行 `./gradlew assembleRelease`，结束后无论成功与否都会清理临时密钥文件；
  5. 整理产物到 `dist/`（已签名时为 `BetterClock-v<version>.apk`，未签名时为 `BetterClock-v<version>-unsigned.apk`，并附带 `.sha256` 与 R8 `mapping.txt`（若存在）），同时调用 `scripts/release_notes.sh` 生成 `release-notes.md`；
  6. 上传 Workflow Artifact（名称为 `BetterClock-v<version>`）；
  7. 仅当已签名且 `should_publish == 'true'` 时，通过 `gh release create` 创建标签与 GitHub Release。

### 手动触发（`workflow_dispatch`）

在 GitHub Actions 页面手动运行 `release.yml` 时，会始终执行构建并上传 Workflow Artifact：

- 当勾选 `publish_release = true` 且 `v<version>` 标签尚不存在（且签名 Secret 已配置）时，会同时创建 GitHub Release；
- 若标签已存在，则仅构建并上传 Artifact，不会覆盖既有 Release。

### 本地校验脚本

在提交 PR 或发布前，可在本地运行以下辅助脚本：

- `scripts/version_info.sh --check`：检查 `versionCode` 与 `versionName` 的推导值是否一致；
- `scripts/check_reproducible_release.sh`：检查主仓库与 `floret-kit` 子模块的可复现构建约束；
- `scripts/check_translations.py`：检查 `values/`、`values-zh/`、`values-en/` 的字符串与复数一致性；
- `scripts/check_store_listing.py`：校验 `fastlane/metadata/android/` 的文案长度与图片规格限制。

---

## 密钥配置（GitHub → 仓库 Settings → Secrets and variables → Actions → Secrets）

| 密钥 | 必需性 | 用途 |
| --- | --- | --- |
| `KEYSTORE_BASE64` | 签名与发布所需 | Base64 编码的 JKS/keystore 签名文件。丢失意味着既有安装无法再原地更新。 |
| `KEY_ALIAS` | 签名与发布所需 | 签名密钥别名。 |
| `KEY_PASSWORD` | 签名与发布所需 | 签名密钥密码。 |
| `STORE_PASSWORD` | 可选 | Keystore 密码；未设置时默认回退为 `KEY_PASSWORD`。 |

如果上述三个必需签名 Secret 未全部配置，工作流会输出警告，改为构建未签名 release APK（`BetterClock-v<version>-unsigned.apk`）并仅作为 Workflow Artifact 上传，跳过创建 GitHub Release。`GITHUB_TOKEN` 由 GitHub Actions 自动注入（工作流已声明 `permissions: contents: write`），无需手动添加。

---

## 商店展示信息（单一来源）

应用标题、简短与完整描述、“更新内容”及图标等元数据均存放在 **`fastlane/metadata/android/<locale>/`**（当前包含 `en-US` 与 `zh-CN`）：

```
fastlane/metadata/android/
  en-US/                      默认英文回退与图标资源
    title.txt                 ≤ 30 chars
    short_description.txt     ≤ 80 chars
    full_description.txt      ≤ 4000 chars
    changelogs/<code>.txt     ≤ 500 chars
    images/
      icon.png                512×512, 32-bit PNG
  zh-CN/                      简体中文文案与更新日志
    title.txt
    short_description.txt
    full_description.txt
    changelogs/<code>.txt
```

`scripts/check_store_listing.py` 会按严格限制检查整棵目录树；添加 `--complete` 参数可进一步要求线上商店页所需的完整图片与当前版本更新日志。

## 崩溃反混淆

当 R8 混淆生成了 `app/build/outputs/mapping/release/mapping.txt` 时，发布流水线会将其作为 `mapping.txt` 附带在 Workflow Artifact（`BetterClock-v<version>`）与对应的 GitHub Release 中。若要对用户上报的堆栈跟踪进行反混淆，下载对应版本的 `mapping.txt` 并使用 `retrace` 工具处理即可。
