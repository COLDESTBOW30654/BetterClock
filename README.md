<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="时钟应用图标">

<h1>时钟（BetterClock）</h1>

<p><strong>语言</strong>：简体中文 | <a href="README.en.md">English</a></p>

<p><strong>基于 Material 3 Expressive 打造的 Android 时钟应用。</strong><br>
集闹钟、计时器、秒表与世界时钟于一体。无需账号，核心功能离线可用，联网仅用于更新检查。</p>

<p>
<img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
<img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
<img src="https://img.shields.io/badge/Material%203-Expressive-4285F4" alt="Material 3 Expressive">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-green" alt="GPL-3.0 协议"></a>
</p>

</div>

**BetterClock**（桌面显示名：**时钟** / **Clock**）由 **白鹿原嚒**（[`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)）维护，默认语言为简体中文，同时提供完整英文支持。

## 功能特性

### 闹钟

- 支持重复周期、稍后提醒、自定义铃声与单个闹钟独立设置
- 按系统真正的闹钟机制调度：豁免 Doze 省电限制，并在锁屏与状态栏显示
- 每当时区变化时自动按当前时区重新解析，夏令时与跨时区旅行不会导致时间偏移
- 内置自检界面，直接读取设备真实设置状态。若存在可能导致闹钟不响的设置，会明确指出并直达对应设置页

### 计时器、秒表与世界时钟

- 支持同时运行多个计时器，并可在通知栏直接控制
- 支持计次的秒表
- 世界时钟使用 Android 内置的 IANA 时区数据库，支持中文子串搜索
- 正在运行的计时器或秒表会在每个标签页保持可见

### 微件与快捷设置磁贴

- 提供六款桌面微件：下一个闹钟、计时器、数字时钟、模拟时钟、秒表、快速计时器
- 每个微件均可独立选择主题，或跟随壁纸动态取色
- 提供「下一个闹钟」与「快速计时器」快捷设置磁贴

### 与其他应用协同

- 完整实现 Android 标准的 `AlarmClock` Intent，语音助手与自动化应用可像调用系统时钟一样设置闹钟和计时器（深链 scheme 为 `betterclock://`）
- 闹钟、计时器、世界时钟与设置可导出为 `betterclock-backup-v1.json`（格式详见 [`docs/BACKUP.md`](docs/BACKUP.md)）并支持导入恢复

### 设计与隐私

- 全局采用 Material 3 Expressive 设计，支持 Android 12+ 动态取色、浅色/深色/纯黑主题以及表现力动效与形状
- 默认采用简约时钟图标，并在「设置 → 外观」中保留花形图标切换
- 支持应用内独立语言设置：默认简体中文（`values/` 与 `values-zh/`）与英文（`values-en/`），可在「设置 → 语言」中随时切换
- 核心功能（闹钟、计时器、秒表、世界时钟、备份与法律页面）全程本地离线运行
- 无遥测、无分析统计、无广告；网络请求仅限定用于检查更新与获取 GitHub Releases 更新日志（不上传个人数据）

## 从源码构建

```sh
git clone --recurse-submodules https://github.com/COLDESTBOW30654/BetterClock.git
cd BetterClock
./gradlew assembleDebug
```

`floret-kit` 是作为 Gradle 复合构建从源码编译的子模块，因此克隆时必须带上 `--recurse-submodules`。该构建需要自行定位 Android SDK：请设置 `ANDROID_HOME` 环境变量，或在（已 gitignore 的）`floret-kit/local.properties` 中写入 `sdk.dir=…`。测试与 lint 说明见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 发布与下载

推送稳定版（`X.Y.Z`）到 `main` 分支或测试版（`X.Y.Z-beta.N`）到 `release/**` 分支会触发 [`.github/workflows/release.yml`](.github/workflows/release.yml) 自动构建并发布到 GitHub Releases（若未配置签名 Secret，则会上传未签名 APK 作为 Workflow Artifact）。

## 文档

- [贡献指南](CONTRIBUTING.md)：开发工作流、构建方式与架构审查规则
- [设计方案](docs/PLAN.md)：规格说明与设计背后的考量
- [路线图](docs/ROADMAP.md)：已完成功能与后续计划
- [架构文档](docs/ARCHITECTURE.md)：代码分层与实现细节
- [备份格式](docs/BACKUP.md)：JSON 导出格式说明
- [发布手册](docs/RELEASING.md)：发布流程说明
- [隐私政策](docs/PRIVACY.md)：隐私说明原文
- [来源清单](docs/PROVENANCE.md)：上游与第三方资产及协议清单

## 参与贡献

欢迎在本仓库的 [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues) 提交 Bug 报告、想法与补丁。编写代码前请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 多语言（i18n）

本项目以简体中文为默认与回退语言：

- `app/src/main/res/values/`：简体中文（默认回退）
- `app/src/main/res/values-zh/`：简体中文（避免 `[zh-CN, en-US]` 双语系统列表误命中英文）
- `app/src/main/res/values-en/`：英文（English）

新增或修改文案后请运行 `python3 scripts/check_translations.py` 校验一致性。

## 隐私

本应用不包含任何分析统计、追踪、广告、崩溃上报 SDK 或第三方追踪服务，所有闹钟、计时器和世界时钟始终保存在本机应用私有存储中。

网络请求范围严格限定于用户主动发起或明确启用的节假日与调休静态 JSON 同步（默认 `NateScarlet/holiday-cn` 或自定义 HTTPS 源）与版本更新检查（仅传输常规 HTTP 请求信息，不附带任何闹钟、计时器、标签或设备画像数据）；可选运行时权限 `READ_CALENDAR` 仅在手动勾选系统日历导入假期快照时申请，快照仅存于本机设备保护数据库中。崩溃报告仍仅保存于本机，除非你手动复制到 GitHub Issues 提交。

完整说明见 [`docs/PRIVACY.md`](docs/PRIVACY.md)。

## 开源协议

本项目（及整体派生作品）依据 [GNU General Public License v3.0 (GPLv3)](LICENSE) 协议分发。

本项目派生自 Jean-Luc Makiola 开发的 Clockula（原项目采用 MIT 协议，完整文本与版权声明保留于 [`licenses/MIT.txt`](licenses/MIT.txt)）。第三方资源与子模块协议详见 [`docs/PROVENANCE.md`](docs/PROVENANCE.md)。
