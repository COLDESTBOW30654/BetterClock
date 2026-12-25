**语言**：简体中文 | [English](en/PLAN.md)

# BetterClock — 实现计划

> 本文记录设计决策及其依据（即“为什么这样做”）。除非在此处明确推翻，否则各项决策保持锁定。有关动态进度视图，请参阅 [`ROADMAP.md`](ROADMAP.md)；有关代码当前的实际结构，请参阅 [`ARCHITECTURE.md`](ARCHITECTURE.md)（从 M2 起编写）。

一款面向 Android 的 Material 3 Expressive **时钟**应用（项目名 **BetterClock**，桌面显示名 **时钟** / **Clock**）：包含闹钟、计时器、秒表和世界时钟。由 **白鹿原嚒**（[`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)）维护。

标识符：`applicationId = io.github.coldestbow30654.betterclock`（内部 Kotlin `namespace` 保持 `de.jeanlucmakiola.clockula`），项目名称 **BetterClock**，应用显示名称 **时钟**（英文环境 **Clock**），许可证 GPL-3.0，`minSdk 29` / `targetSdk 36` / `compileSdk 37`。

---

## 0. 核心主张——以及需要坦诚说明的例外

理想的设计目标是：*在开放后端之上构建精致的 M3-Expressive 前端，不重复造轮子去做存储或同步*。

**BetterClock 无法做到这一点，假装可以反而是在撒谎。** 时钟应用背后并不存在开放的 Provider。闹钟、计时器和计次记录都是应用本身的数据，因此 BetterClock **从设计上就自带存储**，而不是退而求其次的做法。

因此，我们对开放标准的承诺是*转移落点*，而非放弃。BetterClock 在三个具体地方兑现这一承诺：

1. **平台闹钟契约。** BetterClock 完整实现 `android.provider.AlarmClock`（§6），因此语音助手、自动化应用以及其他任何使用标准 Intent 词汇的应用都可以驱动它。该契约*本身就是* Android 上时钟类应用的开放接口。做好这个契约的良好公民，正是核心主张在这里的应用。
2. **IANA tzdata。** 世界时钟使用 IANA 时区 ID，而不是自建城市表（§5）。
3. **随时带走你的数据。** 通过 SAF 提供有文档记录、带版本号的 JSON 备份格式（§7）。无法带走的数据，并不真正属于你。

### 保持诚实的那条铁律

BetterClock 自己管理存储，但**数据层之上的任何代码都不知道 Room 的存在**。应用只与 `AlarmRepository` / `TimerRepository` / `WorldClockRepository` / `StopwatchRepository` 交互；只有 DAO 和每个聚合根对应的一个数据源直接接触 Room 实体。领域模型是纯 Kotlin 对象。**绝不允许 Room 实体或 `@Query` 字符串泄露到数据层之上。** 正是这种分层纪律，确保未来可以在不改动 UI 的情况下替换整个存储方案。

---

## 1. 已锁定的决策

| # | 决策 | 原因 |
|---|---|---|
| 1 | **v1 包含四个核心界面**：闹钟、计时器、秒表、世界时钟。 | 完整的原生时钟功能集。少于这些，在它试图替代的系统时钟面前就会显得像个玩具。 |
| 2 | **主屏幕微件（下次闹钟、运行中的计时器、时钟）纳入 v1，在 M10 实现。** 初期设计不纳入快捷设置磁贴、屏保或就寝模式。 | 微件是把实时胶囊（live pill）的承诺（“运行中的计时器绝不会消失在视野里”）延伸到应用之外成本最低的方式，而且 M10 本身已经触及微件读取的每一份状态。另外三项在初始 v1 计划中被排除，以控制范围；后续扩展与现状以 `ROADMAP.md` 与 `ARCHITECTURE.md` 为准。 |
| 3 | **完整支持 `AlarmClock` Intent 契约**，并通过 `setAlarmClock` 发布下一次闹钟。 | §6。这就是核心主张。 |
| 4 | **Room + DataStore + JSON 导出。** | 重复规则、单次闹钟覆盖项和计次历史需要真正的 schema。偏好设置继续放在 DataStore。备份采用开放且有文档记录的格式。 |
| 5 | **极致的闹钟可靠性**，包括自检诊断页面。 | §4。不响的闹钟等于死掉的应用。这是全部的价值主张，而不是锦上添花。 |
| 6 | **种子色 `#6B7A5C`**（柔和鼠尾草绿）。 | §8。 |
| 7 | **四个标签页 + 一个实时胶囊。** | §9。符合原生时钟习惯的导航；实时胶囊则补齐原生时钟最糟糕的缺陷。 |
| 8 | **以 GitHub 为规范源。** | §10。仓库、Issue、PR、标签与 Release 均托管于 `github.com/COLDESTBOW30654/BetterClock`。 |
| 9 | **使用 `floret-kit` 子模块**，并将 `core-prefs` + `core-di` 等通用逻辑抽离到共享模块中。 | §3。通过复合构建复用 UI 组件与基础能力。 |

---

## 2. 工程基础结构

项目采用如下分层与基础设施组合：

| 领域 | 方案与约定 |
|---|---|
| Gradle 配置、version catalog、`settings.gradle.kts`、可复现构建规则 | Android Gradle 工程，集成 Room + KSP + Hilt |
| 自动化发布流水线 | `.github/workflows/release.yml`（§10） |
| 商店元数据与协作模板 | `fastlane/metadata/android/`、`.github/ISSUE_TEMPLATE/`、`.github/PULL_REQUEST_TEMPLATE.md` |
| 崩溃报告与语言切换 | `core-crash` 接入、`core-locale` + `locales_config.xml` |
| 主题结构 | 基于 `FloretExpressiveTheme` 的 `ui/theme/Color.kt` + `Theme.kt`，种子色 `#6B7A5C` |
| 设置页组合 | 基于 `GroupedSurface` / `GroupedRow` / `OptionPicker` 构建时钟领域设置 |
| 通过 SAF 导出 | `data/export`、`DocumentFile`，导出格式为 JSON |
| 测试技术栈 | JUnit 5 + Truth + Turbine |

**刻意保留在应用本地的部分：** 闹钟与提醒*调度器*。调度器不应抽离到通用库中，因为精确闹钟、全屏 Intent、响铃前台服务以及夏令时正确的重复计算都强依赖时钟应用自身的业务语义。

---

## 3. floret-kit

`floret-kit` 作为 git 子模块 + Gradle 复合构建引入：`includeBuild("floret-kit")`，`implementation("de.jeanlucmakiola.floret:<module>")`，本地使用被 `.gitignore` 忽略的 `floret-kit/local.properties`，CI 中使用 `ANDROID_HOME`。

**核心基础模块：** `identity`（主题工厂 + 动效 + 预测性返回）、`components`（`GroupedSurface`/`GroupedRow`、`CollapsingScaffold`、`OptionPicker`、`OptionCard`、`DialogControls`、`AboutCard`、`LanguagePickerRow`、`pastelize`）、`core-locale`、`core-crash`、`core-time`。

**抽离的通用模块：** `core-prefs`（`ThemeMode`、`dynamicColor`、带类型的 DataStore 包装器、`toEnum()`）以及 `core-di`（`@IoDispatcher` + 提供者），以及后续按需接入的 `core-backup`、`core-android`、`glance`、`ring`。

**刻意推迟：** `core-notification`。BetterClock 的通知需求（全屏 Intent、响铃服务、媒体会话级别的音频焦点）远重于普通应用，强行抽象通用通知 API 只会产生有漏洞的抽象，因此在应用内部独立维护。

---

## 4. 闹钟引擎——核心难点

这个应用里的其他部分都只是读数展示，这里才是真正的工程难点。

### 调度

- 闹钟存储的是**本地时刻（时分）+ 重复星期集合**，绝不存储绝对时间戳。每次调度时，都会根据设备当前时区重新*解析*下一次触发时间。
- 在以下时机重新解析：触发、贪睡、编辑、启用/禁用、`BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED` 和 `MY_PACKAGE_REPLACED`。夏令时（DST）切换通过这种重新解析来处理，而不是对存储的毫秒值做加减。春季拨快（spring-forward）那一晚的 02:30 闹钟具有明确且经过测试的行为。
- 使用 `AlarmManager.setAlarmClock()` 调度，而不是 `setExactAndAllowWhileIdle`。`setAlarmClock` 是系统唯一视为用户可见闹钟的接口：它不受 Doze 限制，并会写入 `getNextAlarmClock()`，从而驱动状态栏闹钟图标和锁屏提示行。权限采用 `USE_EXACT_ALARM`（面向以闹钟为核心功能的应用在安装时即授予），并保留 `SCHEDULE_EXACT_ALARM` 作为回退路径。
- 同一时刻只向 `AlarmManager` 注册**唯一一个最近**的闹钟；触发后重新解析并注册下一个。一次性注册所有闹钟会招致时间漂移和配额问题。

### 响铃

`AlarmManager` → `BroadcastReceiver` → 前台服务（负责音频与振动，并突破接收器 10 秒执行窗口的限制）→ 全屏 Intent 通知（其内容 Intent 指向响铃 Activity）。

- Android 14+ 上的全屏 Intent 需要 `USE_FULL_SCREEN_INTENT`；检查 `canUseFullScreenIntent()`，若被拒绝则深链跳转到授权页面。全屏 Intent（FSI）被拒时必须降级为仍然会响铃的高优先级悬浮通知，绝不能变成静音。
- 支持渐强音量、每个闹钟独立铃声（使用系统 `RingtoneManager` URI，以便用户已有铃声可直接生效）、振动模式，以及带 `USAGE_ALARM` 的 `AudioAttributes`，确保勿扰模式（DND）的闹钟豁免生效。
- 支持可配置间隔与次数上限的贪睡、关闭闹钟，以及可选的关闭挑战（数学题 / 长按），但绝不能把用户困住而无法关闭闹钟。
- 响铃 Activity 在锁屏上方显示（`setShowWhenLocked`、`setTurnScreenOn`），并且只在响铃期间持有唤醒锁（wake lock）。
- 响铃中的闹钟在进程被杀以及响铃中途重启设备后仍能恢复。

### 可诊断性（自检页面）

提供一个“**为什么我的闹钟可能不会响？**”页面，报告设备的真实状态而非泛泛的建议：精确闹钟权限、通知权限、全屏 Intent 权限、电池优化豁免、**勿扰模式当前是否拦截了闹钟**（通过 `NotificationManager.getCurrentInterruptionFilter()` 读取；自检页面绝不会自行修改勿扰设置，只如实报告用户当前的配置。时钟唯一触碰勿扰模式的地方是可选的就寝模式，需要用户手动授予 `ACCESS_NOTIFICATION_POLICY`，并且始终放行闹钟；详见 `ARCHITECTURE.md` §18）、OEM 是否将应用置于激进的后台杀进程策略下，以及系统视角下的下一次触发时间（`getNextAlarmClock()`）与 BetterClock 自行计算值的对比。只要条件允许，每一行都深链到对应的精确设置页。此页面是 v1 的正式功能，不是售后补丁。

---

## 5. 数据模型

使用 Room，导出 schema 并纳入版本控制，迁移测试从 v1 开始覆盖。

- **`alarms`**：id、时、分、标签、启用状态、重复星期掩码、铃声 URI、是否振动、贪睡分钟数、贪睡次数上限、音量渐强秒数、关闭挑战、`skipNextOccurrence`、时间戳。
- **`timers`**：id、标签、时长、状态（idle/running/paused/expired）、用于解析的 elapsed-realtime 锚点、铃声、排序。多计时器并发是一等公民。
- **`world_clocks`**：id、IANA 时区 ID、可选自定义标签、排序。
- **`stopwatch_laps`**：id、序号、分段耗时（split）、累计耗时（cumulative）。秒表的运行状态保存在 DataStore（单条记录）中，计次记录保存在 Room 中以便在进程被杀后存活。

运行中的计时器和秒表锚定在 **`SystemClock.elapsedRealtime()`** 上，绝不使用墙上时钟：用户修改系统时间不得扭曲正在运行的计时器。闹钟恰恰相反：本质上就是墙上时钟。这种区分是时钟应用中最容易出错的地方，两种情况都会做双向测试。

世界时钟使用 IANA 时区 ID，显示名称和城市标签通过 ICU（`android.icu`）解析，以便随应用语言自动本地化，不内置容易过时的城市数据库。

---

## 6. 系统互操作——`AlarmClock` 契约

BetterClock 完整处理以下 Intent：

| Intent | 行为 |
|---|---|
| `ACTION_SET_ALARM` | `EXTRA_HOUR`、`EXTRA_MINUTES`、`EXTRA_MESSAGE`、`EXTRA_DAYS`、`EXTRA_RINGTONE`、`EXTRA_VIBRATE`、`EXTRA_SKIP_UI`。仅当 extras 完整指定了闹钟时才遵循 `SKIP_UI`。 |
| `ACTION_SET_TIMER` | `EXTRA_LENGTH`、`EXTRA_MESSAGE`、`EXTRA_SKIP_UI`。 |
| `ACTION_SHOW_ALARMS` / `ACTION_SHOW_TIMERS` | 深链跳转到对应标签页。 |
| `ACTION_DISMISS_ALARM` / `ACTION_SNOOZE_ALARM` | 作用于正在响铃或下一次触发的闹钟，并支持文档定义的搜索模式 extras。 |

同时通过 `setAlarmClock` 参与 `getNextAlarmClock()`，使系统状态栏和锁屏像原生时钟一样显示本应用的下一次闹钟。

**每个 extra 都是来自其他应用的不可信输入。** 小时、分钟、星期集合、时长和 URI 在到达仓库层之前，都会在 Intent 边界处经过校验与钳制；格式异常的 Intent 会打开预填好参数的编辑界面，而不是直接写入任何数据。`SKIP_UI` 绝不意味着“跳过校验”。

---

## 7. 备份格式

文件名为 `betterclock-backup-v1.json`，通过 SAF（`DocumentFile`）写入用户选定的目录。顶层结构为：
`{ "format": "betterclock-backup", "version": 1, "exportedAt": …, "alarms": […], "timers": […], "worldClocks": […], "settings": {…} }`。该 schema **在仓库内有完整文档**（[`docs/BACKUP.md`](BACKUP.md)）并带版本号；导入时对未知字段宽容（在任意层级均忽略），对已知字段严格（只要有畸形的已知字段即拒绝整个文件，避免导入半成品）。铃声 URI 原样导出，当目标设备无法解析时采用有文档记录的回退策略。

导入是**整体状态替换**，而非合并：在用户确认之前会明确展示这一点。闹钟和计时器记录只携带配置数据；响铃状态（`alarm_states`、计时器的运行锚点）绝不导出，也不会被导入触碰，导入后的计时器一律处于 `IDLE` 状态。记录字段名镜像 Room 列命名词汇（§5），使代码 schema、导出的 Room schema 和备份文件使用完全一致的用词。

---

## 8. 品牌识别

种子色为 **`#6B7A5C`**，一种柔和的鼠尾草绿 / 橄榄绿。

主题结构基于 `floret-kit` 中 `identity` 模块的 `FloretExpressiveTheme`，默认开启动态取色，以种子色生成的配色方案作为回退，并在 `ui/theme/Color.kt` 中放置手工微调的浅色 / 深色 `ColorScheme`。

设计原则（不可妥协）：
- **Expressive ≠ 又大又粗。** 精致感来自形状、色彩、留白和动效，绝不靠放大字号或加粗字重。
- 内容承载于**表面（surface）之上**，而不是裸露地直接放在背景上。
- `MaterialShapes` / `androidx.graphics.shapes` 的形变只用于真正属于时钟的界面（模拟表盘、响铃界面、计时器进度），不随处滥用。

时钟应用在大多数时候就是一串硕大的数字。这组读数正是设计的灵魂所在，必须最先把它做好。

---

## 9. 导航

在 M3 导航栏中放置四个标签页（闹钟、计时器、秒表、世界时钟）；只要有计时器或秒表正在运行，导航栏上方就会悬浮一个**实时胶囊（live pill）**：显示当前读数以及暂停和停止操作，在任意标签页都能触及。

这是唯一一处刻意偏离原生模型的改动，原因在于原生时钟最糟糕的缺陷就是：除非你停留在计时器标签页，否则根本看不到正在运行的计时器。

自适应布局：按照 M3 自适应设计指南，在宽屏布局下切换为导航栏轨（navigation rail）。

### 主屏幕微件（M10）

提供 Jetpack Glance 应用微件，每个微件都是对现有状态的只读镜像（微件自身不持有数据）：**下一次闹钟**（日期、时间、标签）、**计时器**（与实时胶囊相同的目标计时器及选择逻辑，带暂停/继续/重置），以及**时钟**（本地时间，大尺寸时扩展显示世界时钟）。点击微件会通过 `AlarmClock` 契约（§6）已在使用的同一组 `MainActivity` Intent 打开对应标签页。微件只是那扇门的另一个调用方，而非第二个入口。刷新为事件驱动（`updatePeriodMillis = 0`）：微件在所镜像的状态发生变化时更新，而不是靠定时器轮询。

---

## 10. 仓库与流水线

**以 GitHub 为规范源**：源码、Issue、PR、标签与 Release 均托管于 [`https://github.com/COLDESTBOW30654/BetterClock`](https://github.com/COLDESTBOW30654/BetterClock)。

自动化与协作配置：

- `.github/workflows/release.yml`：构建与发布工作流。
  - 推送递增后的稳定版 `versionName`（`X.Y.Z`）到 `main`：检测新标签、运行单元测试、固定 `versionCode`、构建 release APK 并生成 SHA-256 校验和与发布说明（`scripts/release_notes.sh`）；配置了签名 Secret 时创建 `vX.Y.Z` 标签与 GitHub Release（附带 `BetterClock-v<version>.apk`、`.sha256` 与 R8 `mapping.txt`），未配置签名 Secret 时上传未签名 APK 作为 Workflow Artifact。
  - 推送 Beta 版 `versionName`（`X.Y.Z-beta.N`）到 `release/**`：构建并发布为 GitHub 预发布（pre-release）。
  - `workflow_dispatch`：手动触发构建，可选 `publish_release` 在标签不存在时发布 Release。
- `.github/ISSUE_TEMPLATE/`、`.github/PULL_REQUEST_TEMPLATE.md`：Issue 与 PR 协作模板。
- `fastlane/metadata/android/`：商店文案与图标元数据（由 `scripts/check_store_listing.py` 校验）。

可复现构建规则属于关键约束：**任何地方都不得出现 foojay toolchain resolver**（连注释里也不行），release 构建启用 `vcsInfo { include = false }`，checkout 使用 `submodules: recursive`，并通过 `scripts/check_reproducible_release.sh` 检查主仓库与 `floret-kit` 子模块的 Gradle 脚本。

---

## 11. ClockMaster——如何使用以及许可证边界

[PranshulGG/ClockMaster](https://github.com/PranshulGG/ClockMaster) 是一款已归档、停止维护的 **Apache-2.0** Material Expressive 时钟应用。对于闹钟应用中那些重新摸索起来十分繁琐的部分，它是很有价值的参考。

BetterClock 整体依据 **GPL-3.0** 协议分发（原始上游 MIT 许可证与声明保留在 `licenses/MIT.txt` 中）。对于 Apache-2.0 代码：

- **默认立场：只读不抄。** 理解它的调度方式和服务接线是自由的；基于这种理解自己重新编写实现，保持代码实现清晰可控。
- **在确实需要借鉴代码的地方**（现实中只会是棘手的调度或服务生命周期边界情况），该文件会保留其 Apache-2.0 文件头与署名说明，登记在 [`docs/PROVENANCE.md`](PROVENANCE.md) 中，并将 Apache 许可证全文放在 `licenses/Apache-2.0.txt` 下。
- 每一项此类决定都必须**有意识地作出并记录在案**，绝不允许不知不觉地滑向复制粘贴。

**值得研究的部分：** `helpers/alarmHelper.kt`（调度）、`receiver/alarmReceiver.kt`、`services/alarmService.kt` + `TimerAlarmService.kt`（响铃/前台生命周期）、`helpers/alarmSoundPicker.kt`（`RingtoneManager` 接入细节）、时区 DAO/仓库，以及用来核对 §5 的 Room 实体结构。

**刻意不采纳的部分：**
- 它的**常驻前台服务**（`AlarmAlwaysForegroundService`）。为了提高闹钟可靠性而常驻一个服务是以耗电为代价的权宜之计；`setAlarmClock` 才是系统支持的机制，不需要这么做。
- 它的**番茄钟（Pomodoro）**功能，不在项目范围内。
- 它的**设置项 / 磁贴组件词汇**（`ui/components/tiles/*`、`SettingTile`）。`floret-kit` 的 `GroupedRow` / `OptionCard` / `OptionPicker` 是我们的等价组件，能保持应用内界面一致性。
- **MaterialKolor + 取色器依赖**。主题系统由 `floret-kit` 的 `identity` 模块统一负责。
- 它的**无 Hilt 手动 ViewModel 结构**以及 `minSdk 24`。

在交互细节方面（贪睡行为、响铃界面、计时器呈现方式、秒表对计次记录的处理），**参考对象是 Google Clock**，而不是 ClockMaster。

---

## 12. 测试方针

采用 JUnit 5 + Truth + Turbine。以下单元测试覆盖率不可妥协：

- 跨越夏令时春季拨快（spring-forward）与秋季拨回（fall-back）的下一次触发时间解析、所有重复星期组合、`skipNextOccurrence`，以及贪睡与下一次触发的交互。
- 在模拟用户修改系统时间的情况下，计时器与秒表的 elapsed-realtime 行为对比墙上时钟行为。
- `AlarmClock` 边界处的 Intent extra 校验，包括恶意输入。
- 备份往返测试：导出 → 导入 → 状态完全一致，以及对未知字段的前向兼容处理。
- 从 v1 起的所有 Room 迁移测试。
