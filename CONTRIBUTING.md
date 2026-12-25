# 参与贡献（BetterClock / 时钟）

**语言**：简体中文 | [English](CONTRIBUTING.en.md)

感谢你关注 BetterClock（应用显示名「时钟」）——一款支持 Miuix（默认）与 Material 3 Expressive 双设计体系的闹钟、计时器、秒表、世界时钟与积木规则应用。本项目由 **AI Agent 主导开发**（维护者负责需求方向与真机验收），所有提交同样须通过自动化架构校验、单元测试与翻译检查。由于时钟缺乏开放的系统 Provider，本项目自行管理数据存储。开始前建议先浏览 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)（基础架构）、[`docs/ROADMAP.md`](docs/ROADMAP.md)（里程碑记录）和 [`docs/PLAN.md`](docs/PLAN.md)（设计缘由与上游协议边界）。本文介绍具体的开发与提交流程。

## 核心架构规则

数据层之上的所有模块都只能通过 Repository 交互，仅接触领域类型和 Flow。**Room 实体、DAO 与 `@Query` 字符串绝不能泄漏到数据层之上。** 由于本项目自行管理存储，这条规则尤为关键：它保证了数据库结构始终只是内部实现细节，而不会演变成整个应用的事实领域模型。如果改动会将 Room 类型暴露给 ViewModel 或 UI，说明它放错了层级；详见 [`docs/PLAN.md`](docs/PLAN.md) §0。

## 环境要求

- JDK 17
- Android SDK：`compileSdk 37`、`build-tools 36.0.0`（Gradle Wrapper 会自动处理 AGP/Kotlin）
- 涉及闹钟引擎的改动**必须在真机上测试**。模拟器无法验证闹钟能否在 Doze 省电、重启或厂商后台限制下正常响铃，而这正是闹钟唯一重要的指标。

## 构建、测试与 Lint

```sh
./gradlew :app:assembleDebug        # 构建 Debug APK
./gradlew :app:testDebugUnitTest    # 运行 JVM 单元测试（JUnit5 + Truth + Turbine）
./gradlew lintDebug                 # 运行 Android Lint
```

提交 Pull Request 前请在本地跑通上述命令。发布流水线（`.github/workflows/release.yml`）会在构建前校验版本号并运行单元测试。

## 多语言（i18n）

本分支以简体中文为默认与回退语言：

- `app/src/main/res/values/`：简体中文默认基准（`strings.xml` 与覆盖 `floret-kit` 的 `floret_strings.xml`）
- `app/src/main/res/values-zh/`：简体中文镜像（避免 `[zh-CN, en-US]` 双语系统列表误命中英文）
- `app/src/main/res/values-en/`：英文翻译

修改文案时请同步维护三处资源，并在推送前运行：

```sh
python3 scripts/check_translations.py
```

该脚本会检查 XML 合法性、过期键、误翻 `translatable="false"`、占位符一致性以及 `values-zh/` 与 `values/` 的同步状态。

新增语言时还需在 `app/src/main/res/xml/locales_config.xml` 中添加一行 `<locale>`。该文件是应用内语言选择器与 Android 13+ 系统按应用语言设置的唯一配置源。

## 代码放置位置

| 层级 | 目录 | 原则 |
|---|---|---|
| 纯逻辑（模型、调度与响铃策略、格式化、自检规则） | `domain/` | 不导入 Android 类，必须可进行 JVM 单元测试。 |
| 存储 | `data/`（`db/`、`alarms/`、`timers/`、`stopwatch/`、`worldclocks/`、`prefs/`、`backup/`） | 唯一感知 Room 或 DataStore 存在的层；上层统一通过 Repository 接口访问。 |
| 引擎与 Android 接缝 | `alarm/`、`timer/`、`stopwatch/`、`ring/`、`interop/`、`widget/` | 引擎本体为纯 Kotlin；`AlarmManager`、Service 与 Receiver 位于其 `android/`、`receiver/`、`service/` 子包中。 |
| 界面 | `ui/<area>/` | 每个功能区配备一个 ViewModel 与不可变 `UiState`，界面使用 Compose 实现。 |

[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) §3 列出了全部包结构。

## 代码风格与约定

- **Kotlin**：4 空格缩进、LF 换行、文件末尾保留空行、无行尾空格，均由 `.editorconfig` 约束（yaml/toml/json/md 使用 2 空格）。请与周边代码风格保持一致。
- **Material 3 Expressive**：所有界面使用 `MaterialExpressiveTheme`、配色方案 Token（严禁硬编码颜色）及标准 M3 组件（如 `ListItem`）。
- 可测试逻辑尽量放在 `domain/` 层，将 Android API 隔离开在各引擎的 `android/` 子包后，以保持良好的 JVM 可测性。

## 测试

- 新增领域逻辑（调度、响铃策略、格式化、映射器）**必须**在 `app/src/test/` 下附带 JVM 单元测试。Repository 与引擎接缝构成 JVM 测试边界，优先使用 Fake 而非仪器测试。
- 仅在必须依赖真机环境的路径（Room 迁移、`AlarmManager`、前台服务）补充仪器测试。

## 提交与 PR

- 提交粒度保持聚焦、信息清晰（沿用现有仓库的约定式提交前缀，如 `feat(widgets): ...` / `fix(ringtones): ...`）。
- 任何用户可见的改动请更新 [`CHANGELOG.md`](CHANGELOG.md) 的 `[Unreleased]` 段落；各版本段落会直接用于生成发布说明（详见 [`docs/RELEASING.md`](docs/RELEASING.md)）。
- 如果改动调整了架构或完成了里程碑，请在同一 PR 中同步更新 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) / [`docs/ROADMAP.md`](docs/ROADMAP.md)。
- 普通 PR 中不要改动 `versionName` / `versionCode`。推送至 `main`（稳定版）或 `release/**`（测试版）的 `versionName` 变更会触发 `.github/workflows/release.yml` 自动发布流水线。

## 项目范围

v1 聚焦于把四个核心页面（闹钟、计时器、秒表、世界时钟）做扎实。桌面微件、快捷设置磁贴、屏幕保护程序与就寝模式均已按里程碑落地或规划；详见 [`docs/ROADMAP.md`](docs/ROADMAP.md)。

有两件事明确不在范围内：**自建云同步体系**（闹钟通过文档化的 JSON 文件导出，同步应交给专业同步工具）；**为换取功能而牺牲闹钟可靠性**（任何降低闹钟必响确定性的改动都不予采纳）。

## 开源协议

提交贡献即表示你同意你的贡献依据本项目的 [GNU General Public License v3.0](LICENSE) 协议授权。未修改的上游代码仍保持其原开源协议（详见 [`docs/PROVENANCE.md`](docs/PROVENANCE.md)）。
