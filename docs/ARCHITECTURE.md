**语言**：简体中文 | [English](en/ARCHITECTURE.md)

# 时钟（BetterClock）— 架构

> 说明：本文档主体描述继承自上游 [`makiolaj/clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula/) 的 M9 核心分层与闹钟引擎基线。当前 BetterClock 数据库已升至 **v6**（新增节假日快照、规则模板、`use_global_rules` 与 `disabled_by_global_rule`）、备份已升至 **v4**（详见 [`BACKUP.md`](BACKUP.md)）、屏保已移除，并新增 Miuix（默认）/ 液态玻璃、`domain/holiday`、`domain/calendar`、`domain/repeat`、`data/holidays`、`data/repeat` 与 `ui/blocks` 等模块，完整功能概述见 [`../README.md`](../README.md) 与 [`../CHANGELOG.md`](../CHANGELOG.md)。

本文档描述 BetterClock 基础层在 M9 完成后的构建方式。对于尚未实现的内容，文档会明确说明并标出负责构建它的里程碑，而不会把计划当成现有代码来描述。`PLAN.md` 解释“为什么”，本文档记录基线架构细节。

---

## 1. 核心理念

**BetterClock 拥有自己的存储，并为这份自主权付出一条硬接缝的代价。**

它的姊妹应用读取系统 Provider（Calendula 读取日历，Agendula 读取任务），因此数据天生是开放的。时钟背后并没有开放的系统 Provider（见 `PLAN.md` §0），所以 BetterClock 维护自己的 SQLite 数据库。坦率地说，这里的“开放数据”必须靠主动*赢得*而非天生继承：通过提交到仓库、可供审阅的 schema；通过用户真正能带走的 JSON 导出（M10）；以及通过一条足够严格的边界，让存储引擎始终只是实现细节，而不会演变成整个应用的形状。

维持这份诚实的纪律只有一条规则：**只有 `data/` 知道 Room 的存在**。它之上的一切只与四个仓储接口和纯 Kotlin 模型打交道。如果有人越界穿透，`ArchitectureRulesTest` 会让构建失败。

---

## 2. 分层

```
   ┌─────────────────────────────────────────────────────────┐
   │  UI — Compose (M4+)                                     │
   │  当前仅含: MainActivity + ui/theme                       │
   └───────────────────────────┬─────────────────────────────┘
                               │ 纯 Kotlin 模型、Flow
   ┌───────────────────────────┴─────────────────────────────┐
   │  domain/ — Alarm, Timer, WorldClock, Stopwatch,         │
   │  ClockDefaults, WallClock, ElapsedRealtimeClock         │
   │  无 android.*、无 androidx.*、无 Room                    │
   └───────────────────────────┬─────────────────────────────┘
                               │
   ┌───────────────────────────┴─────────────────────────────┐
   │  data/…/…Repository — 四个接口                           │
   │  AlarmRepository · TimerRepository ·                    │
   │  WorldClockRepository · StopwatchRepository             │
   └──────────────┬──────────────────────────┬───────────────┘
                  │ 实体                      │ 类型化偏好
   ┌──────────────┴─────────────┐  ┌─────────┴───────────────┐
   │  DAO + 映射器 (Room)        │  │  PrefStore (DataStore)  │
   │  ClockulaDatabase v4       │  │  clockula_prefs         │
   └──────────────┬─────────────┘  └─────────┬───────────────┘
                  │                          │
              SQLite                  preferences_pb
```

有一条接缝位于各仓储**旁边**而非下方：`data/zones/` 的 `ZoneNames` 和 `ZoneDirectory`（M8）。它们读取的是*平台*（通过 `ZoneProvider.available()` 读取设备的 tzdata，通过 `android.icu` 读取 ICU 本地化名称），而不是存储，因此没有实体、没有 DAO、也没有迁移。它们放在 `data/` 里的原因与 `data/ringtones/` 相同：其背后是一个应用其余部分不应直接点名的 Android API。

接缝就是那组仓储接口。在它之上不存在 `AlarmEntity`、不存在 `@Query`、不存在 `androidx.room` 导入，也不存在对 `ClockulaDatabase` 的引用。`ArchitectureRulesTest` 会在整个 main 源码集中用 grep 搜索这些精确名称，并在 `domain/` 内搜索 `import android.` / `import androidx.`，一旦违规就列出路径并让构建失败。grep 虽然比编译器粗糙，但它就是运行在门禁里的那把尺子。

数据层新增的所有内容都刻意**不使用 `internal`**。Room 的 KSP 处理器会针对 DAO 类型生成 Java 代码，而 Kotlin 会对 `internal` 成员名进行名称修饰（mangling）；BetterClock 是单 Gradle 模块，`internal` 不会带来任何架构测试之外的封装收益，反而会引入一类构建失败。

---

## 3. 模块与包

包含一个应用模块 `:app`，以及以 git 子模块形式接入的 floret-kit，通过 Gradle 复合构建（`includeBuild("floret-kit")`）引入，消费坐标为 `de.jeanlucmakiola.floret:<module>`。M3 没有新增 Gradle 模块，也没有改动任何 kit 模块：kit 的路线图要求调度器保留在应用本地。

| 包 | 内容 |
|---|---|
| `domain/` | `Alarm.kt`、`Timer.kt`、`WorldClock.kt`、`Stopwatch.kt`、`ClockDefaults.kt`、`Ringtone.kt`（静音和内置铃声哨兵）、`RepeatSummary.kt`、`AlarmDefaults.kt`。纯 Kotlin，无 Android 依赖 |
| `domain/alarm/` | 闹钟引擎的纯逻辑部分：触发实例（occurrences）、解析器、响铃状态、展示与调度策略、关闭挑战门控、`VolumeButtonPolicy`（#18），以及用于“闹钟将在……后响起”提示条的 `AlarmSetCountdown`（#19）。*共享*的响铃词汇已在 M6 移至 `domain/ring/` |
| `domain/ring/` | 两条响铃路径共享的内容：`AudioSourcePolicy`/`RingtoneSourceKind`、`RingFallbackPolicy`、`MediaRingPolicy`、`SilenceAfter`。渐强曲线（`VolumeRamp`）和振动波形（`VibrationPattern`）位于 floret-kit 的 `ring` 模块中 |
| `domain/stopwatch/` | 秒表路径的纯逻辑部分：`StopwatchReadings`（胶囊、通知栏与标签页共享的唯一读数）、`LapStats`（最快与最慢）、`StopwatchLaps`（计次上限）、`StopwatchNotificationPolicy` |
| `domain/timer/` | 计时器路径的纯逻辑部分：`TimerReadings`（应用内唯一的计时器优先级规则）、`TimerExpiry`（扫描与单槽位目标值）、`TimerRingPolicy`、`TimerNotificationPolicy`、`TimerPresets`、`TimerDurationEntry`、`TimerSettings`、`TimerRing` |
| `domain/time/` | `WallClock`、`ElapsedRealtimeClock`、`ZoneProvider`（`current()` 以及自 M8 起的 `available()`，即设备 tzdata）、`BootId`、`Ticker`，以及供屏保使用的 `ClockChanges`（收集期间监听时间、时区或 12/24 小时制变化）、`HourFormat` 与 `MinuteBoundary` |
| `domain/worldclock/` | 世界时钟的纯逻辑部分（M8）：`ZoneCatalog`（`ZoneEntry`、可选 ID 过滤、城市名回退、排序）、`ZoneSearch`（字符折叠与词前缀匹配）、`ZoneComparison`（时差与跨日计算、`OffsetLabel`/`DayLabel`、`ZoneOffsetFormat`）、`WorldClocks`（`MAX`、移动计算）+ `HomeZone` + `LocalClock`（设备时区何时显示临时行）、`AnalogFace`（指针与刻度角度）+ `DayNight`（昼夜比例） |
| `domain/interop/` | `android.provider.AlarmClock` 边界的纯逻辑部分（M9）：`AlarmClockContract`（作为字面量的平台词汇；`src/main` 中唯一允许包含这些字面量的文件）、`IntentExtras`（诚实建模的 Bundle）、`InteropLimits`、`InteropText`（标签与铃声清洗器）、`InteropDeepLinks`、`AlarmClockRequest`/`AlarmSpec`/`AlarmSearch`/`InteropOutcome`、`AlarmClockRequests`（校验器）和 `AlarmMatching`（搜索命中的闹钟集合） |
| `domain/text/` | `TextFolding`（M9）：NFD 分解、剥离组合记号、按 `Locale.ROOT` 转小写、`containsFolded`。全局唯一一份，由时区搜索和标签搜索共享 |
| `domain/live/` | `LivePillSelector` 及其状态：作为纯函数决定实时状态胶囊当前展示哪个运行中对象 |
| `domain/format/` | `ClockFormat`（`M:SS` / `H:MM:SS`，倒计时向上取整、正计时向下截断）、`NextFire`（`NextFireLabel` + `NextFireFormat`，以数据结构表示闹钟行上的“in 9h 12m”），以及 `StopwatchFormat`（精确到百分之一秒的读数，拆分为主字段与两位小数以便缩小绘制小数部分） |
| `domain/backup/` | `BackupContent`（M10）：位于 `data/backup` JSON 编解码器与仓储/引擎之间的纯 Kotlin 模型；与传输 DTO 解耦，方式同数据层与 Room 解耦 |
| `domain/selfcheck/` | `SelfCheck`（M10）：“为什么我的闹钟可能不会响？”规则表：针对 `DeviceState` 快照的纯函数，每条规则产出带状态及可选深链 `SelfCheckFix` 的 `CheckResult` |
| `domain/bedtime/` | 就寝时间表的纯逻辑部分（issue #1）：`BedtimeSettings`/`BedtimeEffects`/`BedtimeLimits` 和 `BedtimeSchedule`（每晚解析出的时间窗口、当前激活窗口、到期提醒、下一个事件）。见 §18 |
| `domain/theme/` | `DesignStyle`（`MIUIX` 默认 / `MD3`） |
| `domain/widget/` | 三个微件的 presenter（M10）：`NextAlarmWidgetModel`/`TimerWidgetModel`/`ClockWidgetModel`：只负责选择与格式化，因此微件内容无需 Glance 即可做单元测试 |
| `domain/tile/` | `QuickTimerTileModel`/`QuickTimerTilePresenter`（#26）：快捷计时器“快捷设置”磁贴的展示内容与点击行为，复用快捷计时器微件自身的选择逻辑。下一闹钟磁贴无需独立 presenter，直接读取 `NextAlarmWidgetModel` |
| `data/db/` | `ClockulaDatabase`（`@Database` v4，`exportSchema = true`）与 `Migrations` |
| `data/alarms/` | 闹钟与响铃状态的实体、DAO、映射器与仓储 |
| `data/timers/` | `TimerEntity`、`TimerDao`、`TimerMapper`、`TimerRepository(+Impl)`、`TimerRingStateStore`（响铃会话的唯一 DataStore 记录）、`QuickTileStateStore`（记录快捷计时器磁贴启动了哪个计时器，#26） |
| `data/worldclocks/` | `WorldClockEntity`、`WorldClockDao`、`WorldClockMapper`、`WorldClockRepository(+Impl)`，自 M2 起未改；M8 才真正调用其全部能力 |
| `data/zones/` | ICU 接缝（M8）：`ZoneNames`、`IcuZoneNames`（应用内唯一引用 `android.icu` 的文件），以及 `ZoneDirectory`（按 locale 为键的目录缓存和按 DST 阶段为键的显示名缓存） |
| `data/stopwatch/` | `LapEntity`、`LapDao`（M7 新增一个 `COUNT(*)`）、`LapMapper`、`StopwatchStateStore`、`StopwatchRepository(+Impl)` |
| `data/prefs/` | `SettingsPrefs`、`ClockPrefs`、`StopwatchPrefs`、`TimerPrefs`、`UiPrefs`、`BedtimePrefs`（issue #1） |
| `data/ringtones/` | 两条铃声接缝：`RingtoneCatalog`（内置及设备闹钟铃声、标题、可播放性、SAF 授权持久化）和 `RingtonePreviewer`，以及它们的 `System*` 实现；外加 `MediaLibrary`/`SystemMediaLibrary`，用于选择器浏览其他应用的 `MediaBrowserService` 媒体库 |
| `data/time/` | `SystemWallClock`、`SystemElapsedRealtimeClock`、`SystemZoneProvider`、`AndroidBootIdProvider`、`RealTicker`、`AndroidClockChanges`（仅在被收集时注册的 `TIME_SET`/`TIMEZONE_CHANGED` 接收器）、`AndroidHourFormat` |
| `data/di/` | `DataModule`、`DatabaseModule`、`RepositoryModule`、`TimeModule`、`RingtoneModule`、`ZoneModule`（M8；仅一条 `@Binds`：`ZoneNames → IcuZoneNames`）、`BackupModule`（M10） |
| `data/backup/` | 备份的数据层部分（M10）：`BackupDto`/`BackupCodec`（纯 JSON 传输格式，由 floret `core-backup` 的 `BackupFormat` 信封规则校验，`ignoreUnknownKeys`，对已知字段严格校验）、`BackupDao`（覆盖闹钟/计时器/世界时钟的单事务 `@Transaction` 全量替换；不改变 schema 或版本）、`BackupRepository(+Impl)`（复用现有的 `AlarmMapper`/`TimerMapper`/`WorldClockMapper`，绝不复制第二份） |
| `alarm/` | `AlarmEngine` 及其对话的四条接缝（`AlarmScheduler`、`AlarmCapabilities`、`RingCoordinator`、`AlarmNotifier`），外加 `AlarmIntents` |
| `alarm/android/` | 上述接缝的 Android 实现：AlarmManager、能力查询、服务句柄、贪睡与即将响起通知 |
| `alarm/receiver/` | `AlarmFireReceiver`、`AlarmActionReceiver`、`SystemEventReceiver` |
| `alarm/ring/` | 闹钟响铃前台服务及其通知。其音频播放器已在 M6 迁至 `ring/` 与计时器响铃共享；振动器现来自 floret-kit 的 `ring` 模块 |
| `alarm/di/` | `AlarmModule`：四条接缝的 `@Binds` |
| `ring/` | `RingAudioPlayer`（位于 floret-kit `TonePlayer` 之上的响铃音源选择与媒体应用响铃逻辑）、`ForegroundRingScreen`、媒体应用响铃实现。`MediaPlayer` 封装、`RingVibrator`、`RingWakeLock` 和 `startRingForeground` 来自 floret-kit 的 `ring` 模块，与 Calendula 的全屏提醒共享。构建规则会拦截第二条 `MediaPlayer` 路径 |
| `timer/` | `TimerEngine` 及其对话的三条接缝（`TimerScheduler`、`TimerServiceHandle`、`AlarmRingStatus` + `AlarmStateRingStatus`）、`TimerIntents`，以及 `QuickTileTimer`（#26，经由引擎驱动、不含 Android 类型的快捷计时器磁贴模型与点击逻辑） |
| `timer/android/` | 上述接缝的 Android 实现：唯一的单调运行时间 AlarmManager 槽位、服务句柄 |
| `timer/receiver/` | `TimerExpiryReceiver`（槽位触发）、`TimerActionReceiver`（通知按钮） |
| `timer/service/` | `TimerService`（倒计时与响铃共用的单个前台服务）与 `TimerNotifications` |
| `timer/di/` | `TimerModule`：三条接缝的 `@Binds` |
| `stopwatch/` | `StopwatchEngine` 及其对话的唯一接缝 `StopwatchServiceHandle`，外加 `StopwatchIntents` |
| `stopwatch/android/` | `ServiceStopwatchHandle`，该接缝的 Android 实现 |
| `stopwatch/receiver/` | `StopwatchActionReceiver`（通知按钮；无 extras，因为秒表只有一个） |
| `stopwatch/service/` | `StopwatchService`（`specialUse` 类型前台服务）与 `StopwatchNotifications` |
| `stopwatch/di/` | `StopwatchModule`：唯一接缝的 `@Binds` |
| `interop/` | `AlarmClock` 边界的 Android 部分（M9）：`AlarmClockActivity`（唯一导出的、受权限保护的、无窗口入口）、`IntentExtrasReader`（`Bundle` → `IntentExtras`）、`AlarmClockHandler`（编排器；永不包含 `android.*` 导入）、`InteropIntents`（发往 `MainActivity` 的内部传输）与 `InteropLaunch` |
| `bedtime/` | `BedtimeEngine`（issue #1）及其三条接缝：`BedtimeScheduler`、`BedtimeMode`、`BedtimeNotifier`，外加 `BedtimeIntents`。`bedtime/android/` 存放实现（唯一的挂钟时间槽位、勿扰规则、提醒通知），`bedtime/receiver/` 存放 `BedtimeReceiver`，`bedtime/di/` 存放 `BedtimeModule`。见 §18 |
| `system/` | `RebootRepair`，基于启动 ID 的重启修复门控 |
| `backup/` | `BackupEngine`（M10，编排器：替换前关闭响铃中的闹钟并删除运行中的计时器，替换后调用 `AlarmEngine.reschedule()`/`TimerEngine.resync()`），以及 SAF 接缝 `BackupFiles`（Android 实现位于 `backup/android/`） |
| `widget/` | 三对 `GlanceAppWidget`/`GlanceAppWidgetReceiver`（M10）以及 `WidgetSync`（从 `ClockulaApp.onCreate` 启动的事件驱动收集器，在所镜像状态发生变化时重绘全部三个微件，并自 #26 起重绘两个快捷设置磁贴）。`widget/di/` 存放 Glance 所需的 `@EntryPoint`，因为 `GlanceAppWidgetReceiver` 并非由 `@AndroidEntryPoint` 构造 |
| `tile/` | 两个快捷设置磁贴（#26）：`NextAlarmTileService` 与 `QuickTimerTileService`（仅负责渲染和转发点击），以及 `TileKit`（打开应用——锁屏时先解锁，API 34+ 走 `PendingIntent` 重载——以及请求重绘）。两者都是*活跃*磁贴，仅在 `WidgetSync`（镜像状态变化时）或 `SystemEventReceiver`（时间或时区变化时）请求系统重绘时更新，不会在每次下拉面板时重绘 |
| `ui/tile/` | `TilePreferencesActivity`（#26），长按磁贴时打开：复用快捷计时器微件自己的选择器配置快捷计时器磁贴时长 |
| `ui/theme/`、`ui/crash/` | M0/M1 的主题与崩溃报告界面 |
| `ui/shell/` | 导航策略（`ShellNavigation`）、自适应外壳、实时状态胶囊及其数据源/ViewModel、通知权限申请。`EmptyTabScreen` 已移除：其 KDoc 注明它只存在到 M5–M8 各自替换掉对应标签页为止，世界时钟是它的最后一个调用方 |
| `ui/common/` | `rememberLocalTimeFormatter`（应用内基于 `java.time.LocalTime` 的唯一 12/24 小时制格式化器，`rememberAlarmTimeFormatter` 委托给它，M8 D17），以及自 M6 起供两个编辑器共用的铃声选择器（`RingtonePickerState`、`RingtonePickerScreen`） |
| `ui/alarms/` | 真正的闹钟标签页（M5）：路由、列表纯行构建器与数据源、两个 ViewModel、列表、编辑器、M3 时间选择器宿主、重复星期选择器和覆写选择器（铃声选择器已在 M6 移至 `ui/common/`），以及 M9 的 `DismissChooser`/`DismissAlarmDialog`（“你要关闭哪一个闹钟？”对话框）；还有 `AlarmSetAnnouncer`/`AlarmSetChipBand`，两个 ViewModel 在用户操作后弹出的“闹钟将在……”floret `SnackChip`（#19） |
| `ui/timers/` | 真正的计时器标签页（M6）：路由、纯行构建器与数据源、两个 ViewModel、列表、行、设置面板与数字键盘、编辑器 |
| `ui/stopwatch/` | 真正的秒表标签页（M7）：纯行构建器（`StopwatchRows`）与数据源、ViewModel、读数面板及控制按钮、计次表及其表头、`StopwatchDefaults` |
| `ui/worldclock/` | 真正的世界时钟标签页（M8）：纯行构建器（`WorldClockRows`、`ZonePickerRows`）及其状态、`WorldClockSource`、ViewModel、标签页、指针表盘、行与时区选择器、`WorldClockDefaults` |
| `ui/ring/` | `AlarmRingActivity`、其 ViewModel、`RingScreen` 及关闭挑战控件 |
| `ui/settings/` | 设置中心（第 5 个底部标签页）：`SettingsScreen`/`SettingsViewModel`（Miuix 模式参考 HyperIsland 布局；包含外观与 `DesignStyle`/液态玻璃、闹钟/计时器/时钟默认项、自检、备份、检查更新预留入口、以及纯本地 `LegalDocumentScreen` 更新日志/开源协议/隐私政策） |
| `ui/bedtime/` | `BedtimeScreen`/`BedtimeViewModel`（issue #1），从设置中心、就寝提醒和系统设置中的模式页进入的嵌套页面，绝不作为标签页 |
| `ui/widget/` | 三个微件的 `@Composable` Glance 内容（M10），也是本里程碑在标签页之外唯一新增的 Compose 代码；`GlanceAppWidget`/`GlanceAppWidgetReceiver` 类本身位于 `widget/`，因为它们是清单组件而非 UI。`ui/widget/config/` 存放每个微件的配置 Activity；每个微件都有一个，至少用于配置单实例配色（`domain/widget/WidgetColors.kt`：跟随系统/浅色/深色，以及 API 31+ 上开关壁纸取色）。Glance 内容通过 `WidgetTheme` 接收这些配色；纯 `RemoteViews` 表盘、读数与计时器则通过 `WidgetPalette.kt`，它在强制昼/夜模式下解析 `widget_*` 调色板（应用自身色调为 `widget_app_*`），并向视图设置具体颜色或昼/夜色对。模拟和数字时钟仅在 API 31+ 重新着色，因为低于该版本无法通过 `RemoteViews` 修改 `AnalogClock` 指针和 shape 背景着色 |

---

## 4. 数据模型

`ClockulaDatabase` 当前为**版本 4**，含五张表。每个列都是基本类型：`Long`、`Int`、`String` 或 `Boolean`。**没有任何 Room `TypeConverter`**。枚举以 `Enum.name` 存于 `TEXT` 列，时间点与时长以毫秒存储，本地日期以 epoch day 存储，重复集合以 `INTEGER` 位掩码存储。这样一来，全部实体↔领域转换都落在映射器内部——它们是纯 JVM 对象，单元测试可以直接喂给它一行损坏的数据。若改用转换器，同样的转换会被搬进生成代码，未知枚举名会*在游标读取期间*抛出异常，结果是整个列表崩溃而非单行降级。

列名统一通过 `@ColumnInfo` 设为 snake_case，使 SQL、导出的 schema JSON 与 M10 的 JSON 备份在 diff 中使用同一套词汇。

### `alarms`

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | INTEGER pk | 自增 |
| `hour`、`minute` | INTEGER | 读回时经由 `TimeOfDay.clamped` 限幅 |
| `label` | TEXT | |
| `enabled` | INTEGER | 已建索引；`enabled()` 按它过滤 |
| `repeat_days` | INTEGER | 7 位掩码，见下文 |
| `skip_next_occurrence` | INTEGER | |
| `ringtone_uri`、`vibrate`、`snooze_minutes`、`snooze_limit`、`volume_ramp_seconds`、`dismiss_challenge` | 可空 | **覆写项**；`NULL` = 继承 `ClockDefaults`。对于 `ringtone_uri`：`NULL` = 继承，`betterclock://silent` = 刻意静音（§13），`betterclock://tone/timer_expired` = 打包在 APK 内的铃声（由 `BundledTones` 解析，绝不直接 `Uri.parse`），`betterclock://media?…` = 其他应用的曲目（§13），其余则为 content URI |
| `delete_after_use` | INTEGER | v3（M9）：由 `AlarmClock` 契约创建的临时闹钟。周期结束时直接删除而非禁用（§17） |
| `scheduled_date` | INTEGER? | v4：单次闹钟的指定日期，存为 `LocalDate.toEpochDay()`。使用本地日期而非时间点，因此不绑定任何时区（§11“日期与暂停”） |
| `pause_start`、`pause_end` | INTEGER? | v4：重复闹钟的暂停区间，两端均为含边界的 epoch day。仅存其一时视为无暂停 |
| `created_at`、`updated_at` | INTEGER | 挂钟时间 epoch 毫秒 |

逐闹钟设置是可空的*覆写项*，绝非默认值的具体副本。如果存储具体值，以后修改默认设置时，更改就会静默地无法传播到用户从未自定义过的闹钟上，这与“默认”的含义恰恰相反。`Alarm.resolveSettings(defaults)` 是把两者折叠在一起的纯函数，全程使用 `?:`：为 `vibrate` 存储的 `false` 是一项明确选择，而不是缺失值。

`AlarmDao` 是 **`abstract class`** 而非接口，以便承载 `@Transaction open suspend fun updateWithin(id, transform)`：将读取、变换与写回合并为一个原子单元，与 `TimerDao.updateWithin` 保持镜像。`AlarmRepository.edit(id, transform)` 是它的领域层接口：从挂钟时间盖上 `updated_at` 并强制保留 id，因此变换函数可以修改字段但绝不能移动行。编辑器排他地通过它写入，因为当单次闹钟的周期结束时，引擎可能会在已打开的编辑器下方调用 `setEnabled(id, false)`，如果基于过期读取做整行写入，就会把刚响完的闹钟重新启用。**M5 未改动 schema**：没有加列、没有升版本、没有写迁移；把 DAO 改为抽象类不改变任何 SQL。

### `alarm_states`

易失的响铃状态，每个闹钟一行，在 **v2**（M3）新增。

| 列 | 类型 | 说明 |
|---|---|---|
| `alarm_id` | INTEGER pk | 同时是指向 `alarms(id)` 的 `FOREIGN KEY … ON DELETE CASCADE` |
| `snoozed_until` | INTEGER? | 贪睡到期的绝对时间点 |
| `snooze_count` | INTEGER | 当前响铃周期内已贪睡的次数 |
| `ringing_since` | INTEGER? | 仅在闹钟正在响铃时非空 |
| `handled_occurrence` | INTEGER? | 最近一次响铃周期对应的触发实例 |
| `skipped_occurrence` | INTEGER? | `skip_next_occurrence` 当前锁定的触发实例 |

将其独立成表而非在 `alarms` 上多加五列有三个原因：易失响铃状态不应出现在 M10 的闹钟 JSON 备份中；删除闹钟时必须一并带走其响铃状态（因此使用级联删除）；以及让闹钟映射器的测试继续专注于闹钟本身。

**缺少行不是错误。** `AlarmStateRepository.state(id)` 会返回 `AlarmRingState.initial(id)`（所有时间点为空，计数为 0），在真正有内容可写之前不会写入任何行。因此 `upcoming()` 可以在不创建任何行的前提下解析所有闹钟。

### 保障重新解析诚实性的两条规则

闹钟的下一次触发时间从不落库；它在每次触发、开机、`TIME_SET`、时区变化和编辑时，根据本地时间与当前时区重新解析（`PLAN.md` §4）。由此会产生两种失效模式，每种模式各有一条精确的规则。它们是应用里最不显而易见的不变量，也是未来读者最容易“简化”掉的两条。

**触发宽限窗口。** 候选时间严格生成于 `now - AlarmRing.FIRE_GRACE`（2 分钟）之后。因 Doze、开机缓慢或 `TIME_SET` 微调而延迟的触发仍然算数，07:01 开机的设备仍会响起 07:00 的闹钟；但错过数小时的闹钟*不会*在几小时后补响。

**`handled_occurrence` 水位线。** 在闹钟触发的瞬间写入。一个候选时间**当且仅当** `candidate <= handledOccurrence` **且** `candidate <= now` 时会被抑制。后半句是承重墙：没有它，用户只要把时钟调快、让闹钟响一次、再调回来，之后的每一个未来触发都会被永久抑制。有了它，只有过去或当下的候选时间才会被抑制。水位线可以静默一次重复触发，但绝不会静默未来的触发。

一列解决三个 Bug：“不要让同一次触发响两遍”、“把 `TIME_SET` 往回拨不得让已关闭的闹钟重响”、“已贪睡闹钟的原本触发点必须保持安静”，其实是同一条规则。

### 跳过水位线

`alarms.skip_next_occurrence` 是面向用户的布尔标志；`alarm_states.skipped_occurrence` 是跳过所锁定的具体时间点。仅靠布尔标志不可用：对每日 07:00 的闹钟在周一 06:00 解析，能正确得到周二；但到了 08:00、被跳过的触发已过去后再解析一次，朴素的“丢掉第一个候选”会给出周三，跳过就多吃掉了第二次闹钟。引入水位线后：

- 标志已置位、无水位线 ⇒ 将其锁定到首个合格候选，并触发下一个候选；
- 水位线仍在未来 ⇒ 触发其后的首个候选；不写入任何东西；
- 水位线已到或早于当前 ⇒ 视为已消耗：清除标志与水位线，把被跳过的触发记录为已处理，同时*仍然*返回其后的首个候选，这样无论在本轮还是下一轮，被跳过的触发都无法通过宽限窗口漏响（#16）。

当存在待处理贪睡时会推迟锁定；而置位了跳过标志的**非重复**闹钟会被*禁用*而非跳过：单次闹钟只有一个触发点，跳过它就等于提前关闭它。

### `timers`

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | INTEGER pk | |
| `label` | TEXT | |
| `duration_millis` | INTEGER | 配置的时长；`addTime` 绝不改动它 |
| `state` | TEXT | `IDLE`/`RUNNING`/`PAUSED`/`EXPIRED`；未知值降级为 `IDLE` |
| `remaining_millis` | INTEGER | 非 `RUNNING` 状态下的权威值 |
| `started_at_elapsed_realtime_millis` | INTEGER? | 仅 `RUNNING` |
| `ends_at_elapsed_realtime_millis` | INTEGER? | 仅 `RUNNING`；**权威值** |
| `ends_at_wall_clock_millis` | INTEGER? | 仅 `RUNNING`；**仅作重启后回退** |
| `ringtone_uri` | TEXT? | `NULL` = 继承 `ClockDefaults.timerRingtoneUri`；其余取值与闹钟的 `ringtone_uri` 相同 |
| `sort_order` | INTEGER | 已建索引 |
| `delete_after_use` | INTEGER | v3（M9）：由契约创建的临时计时器。关闭时直接删除而非回到 IDLE（§17） |
| `created_at`、`updated_at` | INTEGER | 挂钟时间 epoch 毫秒 |

**M6 对这张表一列未改。** 无迁移、无版本升级：数据库仍保持 v2。计时器标签页唯一需要新增的持久化事实是*当前响铃会话何时开始发声*，而那是一条**单独记录**，`docs/PLAN.md` §5 将其归入 DataStore 而非 Room。它不作为 `timers` 列的原因与本节前述三点相同：易失响铃状态不应出现在 M10 的计时器 JSON 备份中，不应在计时器删除后残留，且计时器映射器的测试应继续专注于计时器本身。它也不建 `timer_states` 表，因为同一时刻最多只有一个计时器在响铃，所以它是 `TimerRingStateStore` 背后的 `timer_ring_sounding_since_millis`（§6）。

### `world_clocks`

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | INTEGER pk | |
| `zone_id` | TEXT | **唯一索引**；IANA 时区 ID |
| `label` | TEXT? | `NULL` = 显示 ICU 解析出的城市名（M8） |
| `sort_order` | INTEGER | 已建索引 |

`zone_id` 唯一使 `WorldClockRepository.add` 具备幂等性：它会先 trim ID，用 `IllegalArgumentException` 拒绝空白或非 IANA ID，并在该时区已存在时返回*已有*行的 ID。查找、读取排序号和插入在同一个事务（`WorldClockDao.addIfAbsent`）内完成，因此其他写入方无法中途插行（或删掉胜出的行），返回的 ID 始终对应真实存在的行，而不是插入失败的 `-1` 哨兵。合法性指的是属于 `java.time.ZoneId.getAvailableZoneIds()`，因此 `UTC` 被接受而 `+02:00` 这类固定偏移被拒绝。这些是 IANA 时区 ID，不是自建城市表（`PLAN.md` §5）。设备后续 tzdata 删除的时区会被**保留**而非清空；`WorldClock.isKnownZone` 会报告该状态，UI 可以将其标为异常。静默丢弃用户的行会更糟。

**M8 对此也未改动任何 schema。** M2 恰好建好了世界时钟所需的全部表面，因此真正启用这张表的里程碑没有加列、没有升版本、没有迁移，`WorldClockEntity`、`WorldClockDao`、`WorldClockMapper` 和 `WorldClockRepository(+Impl)` 完全未改。M8 做的是给 `label`、`sort_order` 和唯一的 `zone_id` 这三项带来**首个调用方**：有用户 `label` 时显示它，否则显示 ICU 城市名；`sort_order` 承载手动排序（拖拽和无障碍操作均调用了 `reorder`）；`zone_id` 的唯一性让选择器可以让已添加时区保持可点击状态。M2 注释承诺过的读取路径也已落实现实：被 tzdata 移除的时区会被保留，但绘制时没有时间、没有时差、也没有星期/日期（§16）。

### `stopwatch_laps`

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | INTEGER pk | 不暴露给领域层 |
| `lap_index` | INTEGER | **唯一索引**；从 1 开始，作为计次的身份标识 |
| `split_millis`、`cumulative_millis` | INTEGER | |

`LapDao.appendLap` 是 `@Transaction`：读取上一条计次、推导序号和分段时间并插入，因此两次并发计次不可能在唯一索引上撞车。

**M7 对此未改动任何 schema。** 这张表早已拥有该标签页所需的全部列，因此秒表里程碑没有加列、没有升版本、没有迁移；`LapDao` 仅新增一个 `@Query("SELECT COUNT(*) …")`，供引擎的计次上限检查使用，避免每次追加计次都实例化 999 行。数据库保持在 **version 2**。

### 重复掩码

第 `n` 位代表 ISO 星期 `n + 1`：**周一为 bit 0，周日为 bit 6**，因此直接通过 `1 shl (day.value - 1)` 与 `java.time.DayOfWeek.value` 互转，无需查表。`RepeatDays` 的构造函数是私有的，每个入口都会清洗输入，因此损坏的存储掩码（高位脏比特、负数）最多只会*收窄*到七个有效位。

平台的 `AlarmClock.EXTRA_DAYS` 契约使用 `java.util.Calendar` 常量（周日 = 1 … 周六 = 7）。**这层转换只发生在 Intent 边界，绝不进入存储**。M9 把它放进一个私有函数 `AlarmClockRequests.dayOfWeek`，后者把 `Set<DayOfWeek>` 交给 `RepeatDays.of`，从而杜绝手工拼接 7 位掩码。

### 宽容读取

每个映射器的读取都选择降级而非抛异常：越界的小时会限幅，未知枚举名通过 `core-prefs` 的 `toEnum` 回退，空白字符串读回为 `null`，负毫秒钳位至零。缺失的 `dismiss_challenge` 保持 `null`（未设置的覆写项）；*存在但未知*的值降级为 `NONE`。

### schema 即契约

导出的 JSON 位于 `app/schemas/de.jeanlucmakiola.clockula.data.db.ClockulaDatabase/`，每个版本一个文件，全部提交到仓库；该目录同时也配置为 `androidTest` 的 asset 目录，以便 `MigrationTestHelper` 在真机上打开 v1 数据库。如果缺少某个版本，`SchemaExportTest` 会让 JVM 测试失败，防止旧版本被意外重新生成抹掉。这里**没有 `fallbackToDestructiveMigration`**：`PLAN.md` §12 要求从 v1 起具备经过测试的迁移，而破坏性回退会悄无声息地吃掉用户的闹钟。

`Migrations.ALL` 是交给数据库构建器的唯一列表，也是测试断言的列表。`MIGRATION_1_2` 是一条 `CREATE TABLE alarm_states`，从导出的 schema 的 `createSql` 原样复制；仪器测试会在真正的 v1 数据库上执行它，并对照 `2.json` *验证*结果。失败的迁移会吃掉用户的闹钟，所以它必须被证明，而不是靠肉眼看。

**v2 → v3（M9）。** `MIGRATION_2_3` 是两条 `ALTER TABLE … ADD COLUMN delete_after_use INTEGER NOT NULL DEFAULT 0`，分别作用于 `alarms` 和 `timers`。增加此列是因为 `AlarmClock` 契约两次指出 `SKIP_UI` 闹钟或计时器“应在关闭后移除”；没有它，每天早上对语音助手说话的用户会攒下一堆失效的 06:30 行（§17）。两个实体列都声明了 `defaultValue = "0"`。这是承重细节：没有它，导出的 schema 就不会记录默认值，`runMigrationsAndValidate` 将它与*带*默认值的已迁移表对比时会失败，排查起来非常折磨人。因此 M9 之前写入的每一行都会读作原本的永久闹钟或计时器。

**v3 → v4（#21）。** `MIGRATION_3_4` 为 `alarms` 新增三个可空 `INTEGER` 列：`scheduled_date`、`pause_start` 和 `pause_end`，按实体声明不带默认值，因此 v4 之前的每个闹钟都读作未指定日期且未暂停。日期仅存于单次闹钟，暂停仅存于重复闹钟；`AlarmMapper` 会将另一种组合，或超出 `AlarmDates`（2000-01-01 至 9999-12-31）范围的 epoch day，读作不存在而非抛异常。

---

## 5. 两个时钟

`PLAN.md` §5 将挂钟时间（wall clock）与单调运行时间（elapsed realtime）的区分称为“时钟应用中最容易出错的地方”。动任何与时间相关的代码之前，请先读完本节。

```kotlin
interface WallClock            { fun now(): Instant }
interface ElapsedRealtimeClock { fun elapsedRealtime(): Duration }
```

两者**处处通过注入使用，绝不静态调用**。这是能从双向测试该区分的唯一原因。它们的 Android 实现位于 `data/time/` 中，是两个各只有一行的类（`System.currentTimeMillis()` 与 `SystemClock.elapsedRealtime()`）。此处任何新增 API 都必须在参数列表中指明它接收哪一个时钟；禁止裸 `now()`。

| 使用挂钟时间 | 使用单调运行时间 |
|---|---|
| 闹钟（它们是日历事实） | 运行中计时器的倒计时 |
| 每行的 `created_at` / `updated_at` | 秒表 |
| 运行中计时器的重启后回退值，且仅此一处 | |

### 运行中计时器的三个锚点

`started_at_elapsed_realtime_millis` 是最近一次启动/恢复时的单调时间点；`ends_at_elapsed_realtime_millis` 是其到期时刻，为**权威值**；`ends_at_wall_clock_millis` 是挂钟时间上的同一时刻，**仅作回退**。

`Timer.snapshotAt(elapsedRealtime, wallClock)` **完全以单调方式**判定锚点是否过期，完全不碰挂钟时间：

> `elapsedRealtime() < startedAtElapsedRealtime` ⇒ 这一定是一次新的启动（boot），因为 `elapsedRealtime()` 在同一次启动内永不回退。

因此，用户修改系统时钟不会让锚点看起来像过期了，也不能把运行中的计时器拨快或拨慢。只有在上述单调测试判定为“不同启动”时，才会读取挂钟时间值，且仅用于回答“大约还剩多少”，同时置位 `TimerSnapshot.anchorIsStale = true` 供 UI 提示。没有它，一次重启就会搁浅所有运行中的计时器。

**已知且已接受的盲区：** 单调测试只有在*新*启动的运行时长仍低于旧的 `startedAtElapsedRealtime` 时才能捕获重启。一旦设备运行时间超过该值，同一比较会回答“同一次启动”，该行会按已失效的重启前锚点解析，被读作**存活且未过期**，而 `endsAtWallClock` 永远不会被查询。

这个窗口比“本来应到期之后”打开得更早。开机两分钟后启动的计时器，在*下一次*开机大约两分钟后就会重返该盲区：一个在运行时长 2 分钟时启动、设备 10 分钟后重启的 30 分钟计时器，从新启动第 2 分钟起会被读作存活且未过期，并从一个毫无意义的数字开始倒计时。因此：**远在到期之前，过期锚点就可能被读作存活。** 这里接受了该代价，因为另一种方案（参考挂钟时间来判定过期）会让用户调整系统时间即可扭曲运行中的计时器，而 `PLAN.md` §5 明确禁止这种行为。

要妥善封住这个漏洞需要持久化的启动标识符，**M3 新增了它**。`RebootRepair` 在每次启动之初运行（由 `SystemEventReceiver` 的 `BOOT_COMPLETED` 触发，并在 `ClockulaApp.onCreate` 中再次运行，以免错过系统未送达的广播），在新运行时长追上任何已存锚点之前，用 `endsAtWallClock` 重写每一个运行中的计时器。已过挂钟结束时间的计时器变为 `EXPIRED`；没有挂钟回退值的计时器则暂停在已攒下的剩余时间处。

门控靠的是启动 ID，而非内存标志：`BootId` 来自 `Settings.Global.BOOT_COUNT`（API 24+，无需权限）；当两个 ID 都含有计数时，计数相同即代表同一次启动。如果任一方没有计数（某些设备拒绝提供 `BOOT_COUNT`），则回退到比较 `wallClock.now() - elapsedRealtime()`——即设备开机时刻——误差容忍在一分钟以内。这个回退是**尽力而为且文档有载的**：推算出的开机时刻会在 NTP 校时下漂移，这正是容差所吸收的。它只花了九行代码，就能让无法读取 `BOOT_COUNT` 的设备退化为“大致准确”，而不是“永不察觉重启”。该 ID 作为单个 DataStore 字符串 `last_boot_id` 存储，解码是严格的：任何格式错误都读作“无已知的上次启动”，即“执行修复”。

重启修复的镜像是**时钟变更**。重启会杀掉单调锚点而留下 `endsAtWallClock`；`ACTION_TIME_CHANGED`/`ACTION_TIMEZONE_CHANGED` 则恰恰相反：单调锚点依然有效，而挂钟锚点瞬间成了谎言。该值正是倒计时通知的计时器基准与重启回退值，若它过期，运行中计时器的通知就会显示*已完成*，且变更后一旦重启就会在错误分钟响起。因此 `TimerEngine.onSystemTimeOrZoneChanged` 调用 `reanchorWallClocks`，根据**单调**锚点给出的剩余时间重新推导每个 RUNNING 行的 `endsAtWallClock`；值未变动时不写入，锚点已过期的行则留给 `repairAfterReboot`。不进行任何重新调度：到期槽位是 `ELAPSED_REALTIME_WAKEUP`，时钟变更挪不动它。

每次计时器写入都是**单个事务**内的读-改-写（`TimerDao.updateWithin`）：读出该行、应用领域规则、写回结果，期间不允许其他写入方插入。因此，响铃服务将计时器标记为过期与用户给它加一分钟，不可能互相吞掉对方的编辑。

`addTime`（“+1 分钟”）是覆盖全部四种状态的统一规则，新增时长始终**从点击时刻起算，绝不从已过去的锚点起算**：

| 变更前 | 变更后 |
|---|---|
| `RUNNING` | 保持运行；在一次读取两个时钟的基础上，按 `snapshot.remaining + extra` 重设两个结束锚点 |
| `PAUSED` | 保持暂停，`remaining + extra`。暂停是用户的刻意行为 |
| `EXPIRED` | **转为 `RUNNING` 且恰好剩余 `extra`**，在同一个事务内写入全部三个锚点 |
| `IDLE` | 无操作。来自过期通知按钮的点击静默空转 |

任何分支都不会改动 `duration_millis`，因此 `reset` 仍会把计时器恢复为用户配置的时长——这正是 `timers` 行本身即预设的原因。

M6 重写了 `EXPIRED` 分支——M2 原本让它“暂停而非运行：用户仍需按开始”。给刚响完的计时器点“+1 分钟”是计时器应用里最常见的手势，再多点一次开始纯粹是添堵。在同一事务内恢复运行也是避免向实时状态胶囊和列表行发出中间 `PAUSED` 帧的唯一方法。其推理只是 M2 自身原则的泛化：*用户要的是比零多 `extra`，而不是比已过去的锚点多 `extra`。*

缺失任一单调锚点的 `RUNNING` 行按损坏处理，而非按重启过期处理：读回最后攒下的数值并标记过期。绝不抛异常，因为列表读取里抛异常就是界面崩溃。

### 秒表刻意没有回退值

`StopwatchRun` **完全不携带任何挂钟时间字段**，`StopwatchPrefs` 也不存储任何挂钟时间值（有测试直接断言落盘字节）。横跨重启的秒表丢失了无人能重构的信息，而且不像计时器那样有任何需要响铃的东西。因此过期运行会解析为**暂停在已累计时间处**，丢弃丢失的那一段，并置 `anchorIsStale = true`。丢弃才是诚实的回答；猜测则会把谎言精确到小数点后两位展示出来。

`StopwatchRun.snapshotAt` 使用与计时器相同的单调测试判定过期，也曾拥有同样的盲区：一旦新启动的运行时长超过已存的 `startedAtElapsedRealtime`，重启就会被忽略，运行会把自己报告为**存活且未过期**的 `accumulated + (elapsedRealtime - startedAtElapsedRealtime)`，把根本没跑过的时间也算进去。

**M3 封住了这个漏洞。** 同一个修复计时器的启动门控也会调用 `StopwatchRepository.pauseAfterReboot()`：`RUNNING` 运行会按其已攒下的 `accumulated` 精确写回为 `PAUSED`，丢弃启动锚点且不杜撰任何替代值。已暂停或空闲的运行完全不写。这只是复用闹钟引擎本就需要的基础设施再加三行代码；再把明知是伪造的累计读数摆在屏幕上多留两个里程碑是站不住脚的。**M3 负责秒表的重启修复；M7 负责其展示。**

**M7 完成了闭环。** `RebootRepair`、`pauseAfterReboot` 与 `snapshotAt` 均未改动；M7 新增的是用户随后看到的东西，且集中在纯函数 `StopwatchReadings.of`（§15）这一处决定。它承载的规则是：**模式取自快照，而非存储行**：锚点未能幸存的 `RUNNING` 记录会读作在已攒值处 `PAUSED`，因此过期运行在全部三个表面上会同时显示“继续 · 重置”，而不是“暂停”按钮和仍在跳动的计时器。

有一项诚实的后果在此记录而非掩盖。在后来被修复丢弃的时间段内记录的计次仍保留自己的累计值，它可能超过该次运行已攒下的 `accumulated`：例如秒表跑了四十秒、计次两次后遭遇重启，此时 `accumulated = 0` 而 `lastLapCumulative = 40s`。因此读数除了以零为下界外，还会**以最后一次计次的累计值为下界**：显示一个比同一轮自己印出的计次还小的读数是没人会信的，而计次是真实测量值。绝不会为了算术整齐而删除计次，进行中那行的分段时间也出于同样原因钳位在零。点击重置可一次性清空全部。

该下界**既会被展示，也会被入账**。恢复此类运行会写入 `accumulated = max(accumulated, lastLapCumulative)`，暂停与计次入账的也是同一个取下界后的读数而非原始快照。若不这样做，记录就会从低于自身最后计次的值开始跳动：标签页会在丢弃段长度那么久的时间里卡死在下界值上，而通知栏的计时器（基于下界值推导一次后自由运行）却继续往前走，下一次计次就会录得*低于*前一次的累计值，把所有读数往回拽。`pauseAfterReboot` 本身依然未动；入账发生在重新流出的路径上，即 `StopwatchRepositoryImpl.start`、`pause` 和 `lap`。

出于同样原因，引擎的动词按**读数的**模式而非存储行的模式守卫，以便与呈现给用户的控件保持一致：在重启与修复之间，一条仍写着 `RUNNING` 的记录在各处都读作 `PAUSED`，其“继续”按钮会执行恢复（像修复本应做的那样先入账），而不是撞上静默的“已在运行”空操作；而“计次”会被拒绝，以免记下低于上一条的值。

**M8 引入了一个挂钟时间表面。** 世界时钟是关于别处的日历事实，因此它读取 `WallClock.now()` 而非 `ElapsedRealtimeClock`，与上表中的闹钟同列。**时间点与设备时区都会在每次 tick 时重新读取**，来源是注入的 `WallClock` 与 `ZoneProvider`。自 #23 起，除非开启显示秒数，否则 tick 间隔为一分钟，因此 `TIME_SET` 与 `TIMEZONE_CHANGED` 也会通过 `ClockChanges`（标签页收集期间注册的接收器，见 §16“节奏”）重启 tick；`SystemEventReceiver` 仍无需新增分支。任何调用点都绝不从 `ZoneId.systemDefault()` 获取时区；一条构建规则（§8）会在 `domain/` 或 `ui/` 下发现它时直接报错。

---

## 6. 偏好设置

单个 DataStore 文件 `clockula_prefs`，由 floret-kit 的类型化 `PrefStore` 托管。共有以下切片：

| 切片 | 键 | 归属 |
|---|---|---|
| 外观（M1） | `theme_mode`、`dynamic_color` | `core-prefs` 中的 `AppearancePrefs`，家族共享键名 |
| 时钟默认项（M2） | `default_snooze_minutes`、`default_snooze_limit`、`default_vibrate`、`default_volume_ramp_seconds`、`default_alarm_ringtone_uri`、`default_timer_ringtone_uri`、`default_timer_vibrate`、`default_timer_volume_ramp_seconds`（#22）、`default_dismiss_challenge`、`home_zone_id`、`volume_buttons_while_ringing`（#18；应用级，无逐闹钟覆写）、`automatic_local_clock`（#24） | `ClockPrefs`，暴露为 `SettingsPrefs.defaults: Flow<ClockDefaults>` |
| 每周起始日（#30） | `week_start` | `ClockPrefs`：`AUTO`（缺失读作相同）跟随系统 locale，某个 `DayOfWeek` 名称则固定该日；暴露为 `SettingsPrefs.weekStart`，由 `MainActivity` 以 `LocalWeekStart` 提供给所有界面，并纳入备份 |
| 计时器输入方式（#31） | `timer_input` | `ClockPrefs`，独立暴露为 `SettingsPrefs.timerInput`，而非时钟默认项，原因同世界时钟显示设置 |
| 世界时钟显示（#23、#29） | `world_clock_show_seconds`、`world_clock_compact_home` | `ClockPrefs`，独立暴露为 `SettingsPrefs.worldClockSeconds` 与 `SettingsPrefs.compactHomeClock`，而非时钟默认项，以免拨动它们触发闹钟和计时器观察的 Flow 重发 |
| 秒表运行记录（M2） | `stopwatch_state`、`stopwatch_started_elapsed_millis`、`stopwatch_accumulated_millis`、`stopwatch_last_lap_cumulative_millis`（M7 是最后一项的首个调用方，用于计算进行中计次的分段时间） | `StopwatchPrefs`，位于 `StopwatchStateStore` 之后 |
| 系统事实（M3） | `last_boot_id` | `SystemPrefs`，位于 `BootStateStore` 之后，是重启门控的持久化半边 |
| 计时器（M6） | `timer_presets`、`timer_ring_sounding_since_millis` | `TimerPrefs`：预设暴露为 `SettingsPrefs.timerPresets`，响铃会话锚点位于 `TimerRingStateStore` 之后 |
| 就寝（issue #1） | `bedtime_enabled`、`bedtime_start_minutes`、`bedtime_wake_minutes`、`bedtime_days`、`bedtime_reminder_minutes`、`bedtime_effect_grayscale`、`bedtime_effect_dim_wallpaper`、`bedtime_effect_dark_theme`、`bedtime_effect_hide_aod`、`bedtime_applied_active`、`bedtime_rule_stale`、`bedtime_state_owed` | `BedtimePrefs`，暴露为 `SettingsPrefs.bedtime: Flow<BedtimeSettings>`，仅由 `BedtimeEngine` 作为整条记录写入。时间限幅在一天内，提醒限幅在 0–120 分钟，星期经 `RepeatDays.fromMask` 清洗。**不**存储系统规则 ID（§18） |
| 界面风格与液态玻璃 | `design_style`、`liquid_glass` | `ClockPrefs`，暴露为 `SettingsPrefs.designStyle` 与 `SettingsPrefs.liquidGlass`，纳入备份（`MIUIX` 默认 / `MD3`，液态玻璃默认关闭且仅在 API 33+ 生效） |
| 快捷计时器磁贴（#26） | `quick_tile_duration_millis`、`quick_tile_timer_id` | `TimerPrefs`：时长（纳入备份的设置项）暴露为 `SettingsPrefs.quickTileDuration`；磁贴启动的临时计时器 ID（易失，不备份）位于 `QuickTileStateStore` 之后 |

秒表的*运行状态*是单条记录，因此放在 DataStore 而非一张单行表（`PLAN.md` §5）；它的*计次*是列表，因此放在 Room。同时它作为*整条记录*读写：`StopwatchPrefs.read`/`write` 在一次快照和一次 `PrefStore.edit` 事务内映射全部四个键，`StopwatchStateStore.run` 映射该快照而非组合四个单键 Flow。状态和它的锚点只有合在一起才有意义，这样任何读取方、乃至写到一半被杀死的进程，都不会见到没有启动锚点的 `RUNNING`。

**读取与写入时同样限幅。** 每个有界值都经过 `Pref.map`，在双向施加相同的限幅：贪睡 1–60 分钟、贪睡次数上限 0–10、渐强时长 0–60 秒。因此手改文件或从未来版本恢复的数据，都不可能生成用户原本选不出的值。未知枚举名降级为默认值；设备 tzdata 不再认识的 `home_zone_id` 读回为缺失；空白字符串读回为 `null`。

`home_zone_id` 在键新增两个里程碑后的 **M8 迎来了首个读取方和首个写入方**。读取方是 `HomeZone.resolve(stored, deviceZone)`，以一个纯函数表达整个主时区规则（设备仍认识已存时区时用它，否则用设备自身时区）；写入方是世界时钟标签页的顶栏操作，也可清除它使主时区重新跟随设备。不做任何预置数据：全新安装没有已存主时区、也没有世界时钟行，主表盘直接显示设备时区（§16）。

`timer_presets` 是针对*列表*的同一纪律：一个以逗号拼接的毫秒字符串，双向经 `TimerPresets.sanitise` 清洗——丢弃非数字条目，超出 1 秒…24 小时的条目**直接丢弃而非限幅**（限幅会把一个预设静默变成另一个，甚至制造重复），去重、升序排列、上限十二个。键**缺失**表示使用内置集合（1、2、3、5、10、15、30 分钟、1 小时）；显式为**空**值表示用户删光了所有预设，且会被尊重。增删经由 `PrefStore.update`，因此两次并发编辑不会互相吞掉。

`timer_ring_sounding_since_millis` 刻意使用挂钟时间：“这东西已经响多久了”是一个重启不能重置的问题，这正是 `alarm_states.ringing_since` 也用挂钟时间的原因。§5 的单调运行时间规则管辖的是*倒计时*，不是响铃时长。Null（键缺失）表示无会话，且引擎只在值变动时才写入。

`SettingsPrefs.defaults` 与 `StopwatchStateStore.run` 各自作为属性构建**一次**，而不是每次访问时重建，并且带有 distinct-until-changed。否则以 Flow 实例为键的收集器（如 `collectAsStateWithLifecycle`）会在每次重组时拆掉并重启 DataStore 收集。两者都由各自的单键 Flow 组合而成，因此写入无关偏好不会触发它们重发。

损坏的 `preferences_pb` 会被替换为空偏好，而不是在每次启动时抛出 `CorruptionException`。这些值在首帧之前驱动主题，另一种做法的结果是只有“清除数据”才能修好应用。

---

## 7. 依赖注入

全程使用 Hilt 和 `SingletonComponent`。包含九个应用模块（实际列表中为十个）外加 kit 的模块：

| 模块 | 提供内容 |
|---|---|
| `DataModule` | `DataStore<Preferences>`（显式构建使其作用域运行在 kit 的 `@IoDispatcher` 上，并挂载损坏处理器）与 `PrefStore` |
| `DatabaseModule` | `ClockulaDatabase`（`@Singleton`，通过 `.addMigrations(*Migrations.ALL)` 构建）与五个 DAO |
| `RepositoryModule` | 五个仓储接口的 `@Binds` |
| `TimeModule` | `WallClock`、`ElapsedRealtimeClock`、`ZoneProvider` 与 `BootIdProvider` 的 `@Binds` |
| `AlarmModule` | 闹钟引擎四条接缝的 `@Binds`：`AlarmScheduler`、`AlarmCapabilities`、`RingCoordinator`、`AlarmNotifier` |
| `RingtoneModule` | 两条铃声接缝 `RingtoneCatalog`、`RingtonePreviewer` 及 `MediaLibrary` 的 `@Binds` |
| `ZoneModule` | 一条 ICU 接缝的 `@Binds`：`ZoneNames → IcuZoneNames`（M8）。`ZoneDirectory` 无需绑定；它是带 `@Inject` 的 `@Singleton` 类 |
| `StopwatchModule` | 秒表引擎唯一接缝的 `@Binds`：`StopwatchServiceHandle`（前台服务）。它没有调度器，因为秒表没有任何截止时刻 |
| `TimerModule` | 计时器引擎三条接缝的 `@Binds`：`TimerScheduler`（唯一的单调运行时间槽位）、`TimerServiceHandle`（前台服务）、`AlarmRingStatus`（只读：“是否有闹钟正在响铃”） |
| `BedtimeModule` | 就寝引擎三条接缝的 `@Binds`（issue #1）：`BedtimeScheduler`、`BedtimeMode`、`BedtimeNotifier` |

来自 floret-kit：`core-di` 的 `CoroutinesModule` 提供 `@IoDispatcher` 和供各接收器启动协程的进程级生命周期 `@ApplicationScope`；`core-prefs` 提供 `PrefStore`、`Pref` 及外观偏好键。

`BroadcastReceiver.onReceive` 是抽象方法，Kotlin 子类无法调用 `super.onReceive(...)`，而那里恰恰是 Hilt 执行注入的位置。因此全部五个接收器都继承同一个具体的空实现基类 `HiltBroadcastReceiver`；Hilt 插件会把每个接收器的父类改写为其生成的 `Hilt_…` 类，于是 `super` 调用就会落在执行注入的那个类上。

各仓储**不接收 `CoroutineDispatcher`**。Room 本身会把 suspend 查询分发到自己的执行器，并在非主线程运行 Flow 查询，因此给 DAO 调用套一层 `withContext(io)` 纯属仪式感。DataStore 部分也已运行在 `@IoDispatcher` 上，在 `DataModule` 中一次性配置好。

`SystemRingtoneCatalog` 是第一个有文档记录的例外：它接收 `@IoDispatcher`，因为原生的 `ContentResolver` 查询不会自行切换线程，否则会阻塞调用方所在线程。`RingtoneManager` 的游标以及 `SystemRingtonePreviewer` 中的 `MediaPlayer.prepare` 同理。

`ZoneDirectory`（M8）是**第二个**例外，原因相同：构建时区目录约需对 ~450 个 ID 各做三次 ICU 调用，ICU 不会自行切线程，而构建发生在选择器首次打开时。它还按 locale tag 做缓存（AppCompat 的应用级语言可能在运行中的 Activity 下切换），并由一个 `Mutex` 保护，使两个同时打开选择器的收集器只构建一次。

---

## 8. 测试

JVM 优先。门禁中运行 1 139 个单元测试；40 个仪器测试参与门禁编译但仅在真机运行。（注：下文 M9 段记录的最新数量为 JVM 1 436 个、仪器测试 47 个。）**不使用 Robolectric**，也无引入计划：一切原本需要 shadow 的东西都在注入接缝之后，或者是位于 `domain/alarm/`、`domain/ring/` 或 `domain/timer/` 内的纯函数。

UI 到来时，这种姿态必须被重新*赢得*，而不仅是沿袭。外壳的全部决策面都被推离了 composable、放进了纯 Kotlin：`ShellNavigation`（点击标签页对返回栈做什么、以及返回键去向何处）、`LivePillSelector`（多个运行中对象里胶囊展示哪一个）、`ClockFormat`（读数）以及 `ChallengeGate` + `MathProblems`（关闭前的门槛，以及它永远能打开的承诺）。留在 composable 里的只剩围绕这些值的 `Text(...)`。需要主线程调度器的两个 ViewModel 则通过一个二十行的 JUnit 5 `MainDispatcherExtension` 获取它。

真正需要硬件的部分被写成九个新增仪器测试并诚实标注：锁屏上带 `FLAG_KEEP_SCREEN_ON` 真实弹出的窗口、真实的系统返回键、真实的 Activity 重建，以及按 TalkBack 方式发起的无障碍点击完成长按挑战。

- **基于 `MutableStateFlow` 的假实现。** 五个假 DAO 由 `MutableStateFlow<List<Entity>>` 支撑，因此写入会像 Room 一样向观察的 Flow 重发。三个抽象 DAO 是被*继承*而非重新实现，所以被测试的正是它们真实的 `@Transaction` 方法体（`reorder`、`appendLap`、`updateWithin`、`addIfAbsent`）。这些假实现还镜像了 SQLite 强制的约束：重复 `zone_id` 插入返回 `-1`，重复 `lap_index` 抛异常，为不存在的闹钟写响铃状态触发外键失败，显式指定 ID 会像 SQLite 那样推进自增行 ID 分配器。
- **引擎接缝的六个假实现。** `FakeAlarmScheduler` 把每个 AlarmManager 槽位保存为它当前持有的值，因此测试断言的是系统此刻会显示什么，而非调用日志；`FakeRingCoordinator` *按顺序*记录 start/stop，因为顺序就是抢占接管契约；其余四个是 `FakeAlarmNotifier`、`FakeAlarmCapabilities`、`FakeZoneProvider`（测试可在已调度闹钟下方改变时区）和 `FakeBootIdProvider`。
- **临时文件上的真实 DataStore。** 偏好设置与秒表测试会在 JUnit 5 `@TempDir` 下写入真实的 `preferences_pb`，让“运行记录在进程死亡后幸存”成为真正的断言而非假实现内存：测试会在同一个文件上构造第二个仓储。
- **注入的假时钟。** `FakeWallClock` 可手动拨动（包括像用户那样往回拨）；`FakeElapsedRealtimeClock` 提供显式的 `reboot()`。招牌测试会启动一个计时器、将挂钟时间正反各跳三小时，并同时断言剩余时间纹丝不动以及存储行逐字节未变。
- **纯函数承担最难的部分。** DST、解析器优先级、音量渐强以及“绝不静音”策略全部都是无协作者的 `object`，因此本里程碑风险最高的行为用手工构造的输入反复断言了上百遍，包括全部 128 种重复掩码以及四个转换棘手的时区。
- **仅仪器测试能覆盖的部分**是假实现无法证明的那一半：生成的 SQL、唯一索引、真实的 `@Transaction` 行为、外键级联、对照导出 schema 验证的 v1 → v2、v2 → v3 与 v3 → v4 迁移，以及数据库按当前版本正常打开。
- **`ArchitectureRulesTest`** 在 main 源码集中用 grep 检查 `data/` 之上的 Room 泄漏，以及 `domain/`、`alarm/AlarmEngine.kt` 和 `system/` 内的 Android 导入。它是 §2 边界的机械化落实，把引擎的可测性变成了构建门禁的事实，而非依赖习惯。

**M5 为整套表单保持了这一姿态**——这通常是界面开始求助于 Robolectric 的地方。一次点击所决定的一切都被推离了 composable：`AlarmListRows`（列表显示什么、按什么顺序、哪一行是“下一个”）、`NextFireFormat`（“in 9h 12m”）、`RepeatDaysSummary`/`RepeatDaysOrder`（“Weekdays”以及哪一列星期排第一）、`AlarmDefaults`（新闹钟的时间，经夏令时前跳夜解析）、`AlarmOverrides`（继承或自定义）、`RingtonePicker`（显示哪些行、哪一行被选中）、`AudioSourcePolicy`（回退顺序，含静音）和 `AlarmRoutes`（路由字符串）。每次写入、每次重调度、每次试听都是两个 ViewModel 上的方法；测试基于假 DAO 与假接缝搭建**真正的** `AlarmEngine` 来构造 ViewModel，这套装配现在由 `testing/AlarmEngineHarness.kt` 从 `AlarmRingViewModelTest` 中抽离出来。留在 composable 里的只剩 `Text(...)`、`Switch(...)` 与 `stringResource`。

三条 `ArchitectureRulesTest` 规则把这一点机械化锁定：任何 `*ViewModel.kt`、`*UiState.kt` 或 `*Source.kt` 都不得导入 `androidx.compose.`；同一批文件不得导入 `android.`；`ui/` 下的任何文件都不得点名 `AlarmResolver` 或 `AlarmOccurrences`——界面只消费引擎的解析结果，不再自行重推时间算术。这三条规则在 M4 的文件上也事后成立，因此它们锁住的是既有纪律而非空想。

留给真机的是七个新增仪器测试：列表行开关确实能切换且行确实变暗、FAB 创建闹钟并跳转至其编辑器、M3 时间选择器写入手输时间、切换星期能更新重复摘要、取消系统文档选择不会改变任何东西、返回键回到仍处于选中状态的闹钟标签页，以及删除确认移除该行。**它们尚未运行**：构建该里程碑的机器没有连接真机，因此门禁只编译它们，本段如实说明。

**M6 为第二个界面和一个前台服务保持了这一姿态**——这是项目通常妥协的另一处。每个决策都离开了 composable 和服务：`TimerReadings`（应用内唯一的计时器优先级，从 M4 的胶囊中抽出，使胶囊、通知与响铃不可能产生分歧）、`TimerExpiry`（哪些到期了，以及单槽位应装什么）、`TimerRingPolicy`（完整的音频仲裁）、`TimerNotificationPolicy`（主体、数量、两个操作、仅提醒一次规则）、`TimerPresets`、`TimerDurationEntry`（将小键盘建模为数字字符串上的状态机）和 `TimerListRows`。`TimerService` **不含任何策略，也没有任何状态**（除了一个 `alreadyAlerted` 标志）：它向 `TimerEngine.serviceState(...)` 询问并执行答案，甚至连两个 `delay` 时长都由引擎返回，因此时序可以在 JVM 测试中断言。

按 M3 的形态新增三个假实现补齐接缝：`FakeTimerScheduler` 把到期槽位**保存为它当前持有的值**，`FakeTimerServiceHandle` *按顺序*记录启停转换，`FakeAlarmRingStatus` 是 `MutableStateFlow` 背后的可设布尔值，因此仲裁测试直接塞给引擎一个 `true`，无需构建闹钟状态。`testing/TimerEngineHarness.kt` 是另一座引擎对应的 `AlarmEngineHarness`：在**真正的** `TimerRepositoryImpl`、假 DAO、三条假接缝、真正的 `RebootRepair` 和 `@TempDir` 下的真实 DataStore 上组装**真正的** `TimerEngine`，并套一层计数 `DataStore` 包装器，使“会话锚点在三次读取间只持久化**一次**”无需穿透存储即可断言。

另有三条 `ArchitectureRulesTest` 规则：`timer/TimerEngine.kt` 加入无 Android 清单；`ui/` 下的任何文件不得*使用* `TimerScheduler`、`TimerService`、`TimerRingPolicy` 或 `AlarmManager`（闹钟规则的镜像：界面不调度任何东西、不决定任何响铃）；以及 `MediaPlayer` 只能出现在 `ring/` 和 `data/ringtones/` 下，把“复用 M3 的音频路径”变成机械约束：不让构建失败就无法加入第三条音频路径。

留给真机的是另外四个仪器测试：数字键盘与底部抽屉确实能正常组合并写入、输入数字在真实 Activity 重建后仍存活（唯一能证明 `rememberSaveable` 的测试）、暂停某一行不影响另一行继续运行，以及从计时器编辑器按真实返回键后落在仍处于选中状态的计时器标签页。**它们尚未运行**，原因与 M5 相同：构建该里程碑的机器没有连接真机。

**M8 为第四个界面保持了这一姿态**，而它是最容易动摇的一期，因为 ICU 和 `Canvas` 看起来都离不开真机。其实不需要。ICU 回答的一切都在 `ZoneNames` 背后，在单元测试里被假实现替代。表盘*绘制*的一切都是基于 `AnalogFace` 的角度与 `DayNight` 的比例进行的 `DrawScope` 调用——两个无协作者的纯对象，无需像素即可在一天中的每一分钟断言几何形状。列表与选择器*决定*的一切同样是纯函数：`WorldClockRows`、`ZonePickerRows`、`ZoneSearch`、`ZoneComparisons`、`ZoneCatalog` 和 `WorldClocks`。标签页*写入*的一切都是 `WorldClockViewModel` 的方法，基于 `FakeWorldClockDao` 与 `@TempDir` 下真实 DataStore 上的真实 `SettingsPrefs`，针对**真正的** `WorldClockRepositoryImpl` 测试。

新增一个假实现与一个测试装配。`FakeZoneNames` 可逐方法设定返回值、按方法计数（使“目录只构建一次”和“每个 DST 阶段只问一次显示名”可断言），并带有一个让所有调用抛异常的 `failEverything` 标志（使“目录绝不传播 ICU 异常”可断言）。`WorldClockHarness` 是无引擎标签页版的 `StopwatchEngineHarness`。

另有三条 `ArchitectureRulesTest` 规则：`android.icu` 只能出现在 `data/zones/` 下，让 ICU 接缝保持为一个文件；`MaterialShapes` 和 `androidx.graphics.shapes` 只能出现在 `ui/worldclock/` 下，把 `PLAN.md` §8 的“不要到处乱洒”机械化（响铃屏和计时器进度同样获准使用，因此放宽白名单会成为刻意编辑而非悄悄漂移）；以及 `domain/` 或 `ui/` 下的任何文件代码里都不得使用 `ZoneId.systemDefault()` 或 `TimeZone.getDefault()`——时区是来自 `ZoneProvider` 的参数。这三条在 M0–M7 的文件上同样事后成立。

另外四个仪器测试：主表盘确实能正常组合且其语义确实到达 TalkBack、选择器的真实 `Dialog` 与真实输入法确实能添加城市，以及**移除**与**上移**无障碍操作确实能像 TalkBack 驱动的那样工作。**它们尚未运行**：构建该里程碑的机器没有连接真机。

**M9 为一条边界保持了这一姿态**——这是项目最后容易妥协的地方，因为“它是个 `Intent`”听起来很像需要真机。其实不需要。入口被拆成两部分：一切*做决定*的逻辑都是 `domain/interop/` 下的纯 Kotlin（负责全部范围、类型与哨兵规则的 `AlarmClockRequests`，负责搜索命中哪些闹钟的 `AlarmMatching`，以及 `IntentExtras`、`InteropText`、`InteropDeepLinks`），而 Android 半边是不带策略的两个文件：一个把 `Bundle` 转成 `Map<String, Any?>`，一个把结果转成 `Intent`。`AlarmClockHandler` 是编排器，与三座引擎一样不含任何 `android.*` 导入，因此整套契约都能在纯 JUnit 测试中用手工输入断言，包括所有 extra 同时恶意畸形的 Intent。

新增一个测试装配，而且它刻意**不是**现有装配的组合。`AlarmEngineHarness`、`TimerEngineHarness`、`StopwatchEngineHarness` 和 `WorldClockHarness` 各自在测试的 `@TempDir` 下用*同名*文件构建 DataStore，而 DataStore 拒绝在同一活文件上创建第二个实例，因此组合两个会抛异常。`InteropHarness` 构建**一个** `PrefStore`、一个 `SettingsPrefs`、各假 DAO、各假接缝、**真正的** `AlarmEngine`、**真正的** `TimerEngine` 以及它们之上的真实仓储，并暴露由此构建的 handler。`FakeAlarmDao` 还新增了供装配接到 `alarm_states` 的 `onDeleted` 钩子，因为假实现无法从它没有的 schema 推断出 `ON DELETE CASCADE`，而 M9 是首个在引擎内部删除闹钟的里程碑。

另有四条 `ArchitectureRulesTest` 规则：`interop/AlarmClockHandler.kt` 加入无 Android 清单；平台的 `AlarmClock` 字面量只允许出现在 `domain/interop/AlarmClockContract.kt` 中，防止第二个文件硬编码 `"android.intent.action.SET_ALARM"` 后产生漂移；`alarm/android/AndroidAlarmScheduler.kt` 的代码中不得点名 `AlarmRingActivity`，锁定 show-intent 修复（§11）；以及 `ui/` 下的任何文件不得使用 `AlarmClockHandler`、`AlarmClockRequests` 或 `IntentExtras`——界面不解析任何来自其他应用的 Intent。

以及一个新的 **`ManifestRulesTest`**，像 `ArchitectureRulesTest` 读取源码那样把 `app/src/main/AndroidManifest.xml` 当文件读取：精确断言导出组件数量为两个、权限加在入口上而**不是** `MainActivity` 上、全部七个 action 都在、两个 intent-filter 都在（一个不带 `<data>`，一个带 `betterclock` scheme）、入口的 recents/history/affinity 属性、每个接收器仍未导出，以及请求的权限集合未变。清单错误不会让编译器失败，因此这里正是本里程碑可能静默出错的地方，该测试让它在此提前失败。

另外五个仪器测试：我们的字面量确实等于平台自身的 `android.provider.AlarmClock` 常量（只有真机才能做的比对）、全部七个 action 确实都解析到入口、带 deeplink 的 `DISMISS_ALARM` 确实匹配第二个 filter、选择对话框确实能组合且点击确实关闭闹钟、入口确实在不显示窗口的情况下抵达 `DESTROYED`，外加 v2 → v3 的两个迁移用例。**它们尚未运行**：构建该里程碑的机器没有连接真机。

技术栈：JUnit 5 + Truth + Turbine + `kotlinx-coroutines-test`，启用 `useJUnitPlatform()` 和 `isReturnDefaultValues = true`。JVM 测试套件共 **1 436 个测试**；47 个仪器测试在门禁中编译。

---

## 9. 构建与工具链

AGP 9.2.1 · KSP 2.3.9 · Hilt 2.59.2 · Room 2.8.3 · DataStore 1.2.1，全部固定在 `gradle/libs.versions.toml` 中。`compileSdk 37`，`targetSdk 36`，**`minSdk 29`**，Java/Kotlin 目标版本 17。

Room 的 schema 导出通过 `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` 开启，且同一目录被添加为 `androidTest` 的 assets 源目录。它在 `compileDebugKotlin` 期间写入，因此读取它的测试之前必须先运行 `assembleDebug`。

可复现构建规则由 `scripts/check_reproducible_release.sh` 检查：release 构建设置 `vcsInfo { include = false }`，从 APK 和 bundle 中剔除 `dependenciesInfo`，以及**任何地方都不允许出现 foojay toolchain resolver**——无论是本仓库、floret-kit 还是注释中。

floret-kit 是以复合构建消费的 git 子模块；本地需要一份被 gitignore 的 `floret-kit/local.properties` 指向 SDK，CI 中使用 `ANDROID_HOME`。

时间类型：领域层使用 `kotlin.time.Instant`、`kotlin.time.Duration`、`java.time.DayOfWeek` 和 `java.time.ZoneId`。`java.time` 在 `minSdk 29` 上原生可用，无需 desugaring。classpath 中保留 `kotlinx-datetime` 供 M3 的 DST 工作使用；DST 算术本身由 `java.time` 完成，封装在同一个函数里（§11）。

M8 新增了**一个**依赖坐标：`androidx.graphics:graphics-shapes`，固定为 `1.0.1`，即此前已通过 `androidx.compose.material3` 传递解析到的版本。`MaterialShapes` 位于 material3，但 `Morph` 和 `RoundedPolygon` 属于 `androidx.graphics.shapes`，世界时钟表盘直接导入了该包。直接导入未声明的传递依赖正是 依赖升级炸掉构建的常见原因。固定到已解析的版本意味着本里程碑的依赖图没有移动。

### 清单（Manifest）

BetterClock 的权限集合就是闹钟引擎所需的集合，不多不少。每一项声明都是因为若缺少它，某条具体路径会在 07:00 静默失败。

| 权限 | 原因 |
|---|---|
| `USE_EXACT_ALARM` | API 33 起安装时授予核心功能为闹钟的应用；无弹窗、不可撤销 |
| `SCHEDULE_EXACT_ALARM` `android:maxSdkVersion="32"` | 覆盖 API 31–32（在该范围默认预授予）。上限设为 32 以免与上一条重叠；这是官方文档推荐模式，也让商店页说明更干净。31 以下精确闹钟完全无需权限 |
| `RECEIVE_BOOT_COMPLETED` | AlarmManager 不跨重启保留任何东西 |
| `USE_FULL_SCREEN_INTENT` | 在锁屏之上显示响铃界面 |
| `POST_NOTIFICATIONS` | 响铃、贪睡与即将响起闹钟的通知 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SYSTEM_EXEMPTED` | 两个响铃服务：闹钟的服务，以及（自 M6 起）计时器的服务 |
| `WAKE_LOCK` | 在响铃期间保持 CPU 唤醒 |
| `VIBRATE` | 闹钟与计时器都会振动，且在无音频源可打开时仅靠振动提醒 |
| `ACCESS_NOTIFICATION_POLICY` | issue #1 的可选就寝模式。安装时授予，但单独声明不做任何事：它只让 BetterClock 出现在“特殊应用权限 › 勿扰”列表中，需用户手动授权。授权后 BetterClock 会添加一条自己的勿扰规则，该规则始终放行闹钟（§18） |
| `SYSTEM_ALERT_WINDOW` | 可选的“在其他应用上层显示响铃界面”。需用户在设置打开的系统页面手动授予。它仅用作 Android 的后台启动 Activity 豁免，使响铃界面能在当前使用中的应用之上打开，而不是退化为浮动通知。BetterClock 不绘制任何悬浮窗 |

**M6 完全没有新增权限。** M6 最初交付的计时器没有独立响铃界面，理由是用户几分钟前刚设好它且就在房间里。Issue #15 推翻了这一点：在锁屏手机上结束的计时器曾在黑屏背后响铃。现在，到期发声的计时器会像闹钟一样通过全屏 Intent 在锁屏上打开 `TimerRingActivity`；并且在全屏 Intent 只会显示为浮动通知的场合，两个响铃服务都会直接打开自己的界面：在 BetterClock 内始终直接打开，在其他应用之上则在开启上述可选设置时直接打开（`DirectLaunchPolicy`）。其余部分由既有的前台服务、唤醒锁、振动与通知权限覆盖。

两条可撤销权限都无法让闹钟静音。拒绝 `POST_NOTIFICATIONS` 只会让用户看不到通知，因为音频归前台服务所有。拒绝 `USE_FULL_SCREEN_INTENT` 会退化为同一 HIGH 重要性渠道上的 `PRIORITY_MAX`、`CATEGORY_ALARM` 浮动通知，仍会照常响铃。M3 声明它们；M4 请求它们；M10 的自检页面解释它们。

两个响铃服务的 `android:foregroundServiceType` 都是 **`systemExempted`**，这正是 Android 官方 `fgs-types-required` 文档点名的场景：持有 `SCHEDULE_EXACT_ALARM` 或 `USE_EXACT_ALARM` 并使用前台服务在后台延续闹钟的应用。它不是 `mediaPlayback`，因为闹钟不是用户的媒体会话，否则还得向应用商店提交媒体用途说明；更绝不是 `shortService`，后者上限仅约三分钟，而响铃窗口有十分钟。

全部五个接收器均为 `android:exported="false"`：受保护的系统广播本来就会投递给未导出接收器（`androidx.work` 也是这样声明其 `RescheduleReceiver` 的），应用自己创建的 `PendingIntent` 同样无论是否导出都会投递，因此没有其他应用能伪造触发。
已处理 `ACTION_LOCKED_BOOT_COMPLETED`（#37）：闹钟路径——`SystemEventReceiver`、`AlarmFireReceiver`、`AlarmActionReceiver`、`AlarmRingService` 与 `AlarmRingActivity`（且仅限它们）——标记为 `directBootAware`，数据库、DataStore 与即将响起通知记录存放于设备保护存储（`DeviceStorage`），因此闹钟在重启后、首次解锁前就能响铃。首次解锁前仅闹钟引擎运行：计时器和秒表服务、就寝模式及微件均非 direct-boot aware，会在 `BOOT_COMPLETED` / `ACTION_USER_UNLOCKED` 时追上进度；`BOOT_COMPLETED` 还会为它们补播锁屏期间到达的时钟变更。凭据加密副本只可能是当前唯一有效的存储（#37 之前的安装、恢复旧备份、或迁移失败），因此每次解锁后启动时，`DeviceStorage.prepare` 会在任何组件打开存储前把此类副本迁入设备保护存储并替换之。迁移失败的存储在该进程内仍保持凭据加密，下次启动重试；在所有存储完成迁移前，首次解锁前的启动会等待解锁。媒体存储上的铃声在首次解锁前可能不可读；此时回退链（§11）照常以强制振动收尾。

**M8 没有新增任何权限或清单条目。** ICU、`java.time` 和 Compose 绘图均不需要它们：世界时钟不调度、不唤醒、不响铃，也不发通知。

**M9 同样没有新增 `<uses-permission>`。** 它唯一新增的权限字符串是**新 Activity 上的** `android:permission`：这是要求*调用方*持有的权限，而非 BetterClock 申请的权限。`com.android.alarm.permission.SET_ALARM` 正是 `AlarmClock` 文档要求实现方检验的权限；其保护级别为 `normal`，任何声明它的应用在安装时即获授，对合法调用方零成本，同时挡住从未声明闹钟意图的应用发起的顺手 `startActivity`。

契约的 filter 挂在 `interop/AlarmClockActivity` 而非 `MainActivity` 上，因为 Activity 的 `android:permission` 会检查**每一个**调用方，包括桌面启动器（Launcher）：放到 `MainActivity` 上要么放弃该权限，要么让应用根本无法从桌面打开。桌面入口由指向 `MainActivity` 的两个图标 `<activity-alias>`（默认启用的 `PlainIconAlias`/`ic_launcher_plain` 与可选切换的 `BloomIconAlias`/`ic_launcher`）承载 `MAIN`/`LAUNCHER`；`MainActivity` 本身不挂契约 filter。

这个入口声明了**两个** `<intent-filter>` 块，因为只写一个时匹配会静默出错：不带 `<data>` 元素的 filter 只匹配 data 为 null 的 Intent，声明了 scheme 的 filter 只匹配*带有* data 的 Intent。`DISMISS_ALARM` 和 `DISMISS_TIMER` 两种方式都可能到达，因此 filter A 承载全部七个 action 且无 data 元素，filter B 承载那两个 action 并加上 `<data android:scheme="betterclock"/>`。刻意**不**声明 `android.intent.category.VOICE`：它用来宣告支持 `VoiceInteractor` 后续交互流，而 v1 并未实现（§10）。该 Activity 设置 `excludeFromRecents`、`noHistory`、`taskAffinity=""`，主题为 `Theme.Clockula.Invisible`（半透明、无标题）。它没有内容视图，经过时不会闪烁任何画面。

组件清单：`MainActivity`、导出且受权限保护的 `interop.AlarmClockActivity`、非导出的 `CrashReportActivity` 与 `AlarmRingActivity`、三个前台服务（`AlarmRingService`、M6 的 `TimerService`、M7 的 `StopwatchService`）、五个非微件接收器（`AlarmFireReceiver`、`AlarmActionReceiver`、`SystemEventReceiver`、`TimerExpiryReceiver`、`TimerActionReceiver`）、AppCompat 的语言元数据持有服务，以及自 M10 起的三个 `GlanceAppWidgetReceiver`（`NextAlarmWidgetReceiver`、`TimerWidgetReceiver`、`ClockWidgetReceiver`）。`ManifestRulesTest` 精确锁定导出集合：上述两个加上三个微件接收器，每个微件接收器**仅**含平台要求的 `APPWIDGET_UPDATE` filter 且无权限，因为 `APPWIDGET_UPDATE` 是平台投递的广播，其他应用无法通过点名 action 来触发。M10 未新增 `<uses-permission>`。

注：原屏保组件（`ClockulaDreamService`、`ScreenSaverSettingsActivity`、`ScreenSaverActivity`）已在 BetterClock 中移除。

---

## 10. 尚未构建的内容

| 缺失项 | 里程碑 |
|---|---|
| 手动调整闹钟顺序。列表按一天中的时间排序（§13），`alarms` 没有 `sort_order` 列；为时间顺序已经解决的问题改动 schema 不划算 | v1 不计划 |
| 逐闹钟的自动静音时长。M5 里其余逐闹钟设置都做成了覆写选择器；“自动静音时长”（#17）仅为应用级设置，因为做覆写需要新增 `alarms` 列、迁移和编辑行，而几乎没人会逐个闹钟设置该值 | 不计划 |
| 语音交互后续流：`Activity.isVoiceInteraction`、`VoiceInteractor.CompleteVoiceRequest`（发布刚创建闹钟的 deeplink）和 `PickOptionRequest`（语音消歧）。因此未声明 `android.intent.category.VOICE`：宣告支持它却弹出触控对话框是违背承诺。BetterClock *接受* `betterclock://` deeplink，但不发布它们 | v1 不计划 |
| `DISMISS_ALARM` 的“最接近时间”搜索。`ALARM_SEARCH_MODE_TIME` 只做**精确**匹配：误关调用方没点名的闹钟就是漏响，没有任何距离能让这笔交易划算 | v1 不计划 |
| `SKIP_UI` 写入时的 Toast 或任何确认提示。`SKIP_UI` 意味着“跳过任何中间 UI”，语音助手会自己播报确认，而 `setAlarmClock` 点亮的状态栏闹钟图标本身就是平台的回执（§17） | v1 不计划 |
| 在任一编辑器中暴露 `delete_after_use`。它是契约设定的属性而非用户设置；用户编辑过的闹钟会保留该属性，此后果在 §17 如实记录，而非用复选框粉饰 | v1 不计划 |
| 未提供时长时把 `EXTRA_MESSAGE` 带入计时器设置面板。当前没有承载它的行，面板也没有标签字段 | v1 不计划 |
| 在 Intent 边界校验铃声 URI。M5 锁定“不可读铃声只上报、绝不改写”；未挂载的存储卡会重新挂载，边界不打开 `ContentResolver` | v1 不计划 |
| 无限贪睡选项、逐闹钟自动静音 | v1 不计划 |
| 闹钟仅作为浮动通知显示在其他应用上方、或息屏时的音量键设置（#18；系统不会把音量键分发给非交互设备的窗口）。后台应用收不到按键事件；唯一途径——用带 `VolumeProvider` 的远端播放 `MediaSession` 接管按键——在 Android 13+ 上对没有 MediaRouter2 路由会话的应用会被 `MediaSessionRecord.canHandleVolumeKey` 拒绝，抢不过前台或最近播放的应用，运行期间还会弹出投屏音量条和幽灵媒体播放器。AOSP DeskClock 和 BlackyHawky's Clock 也都只在闹钟 Activity 内处理音量键，与 `AlarmRingActivity` 相同 | 不计划 |
| 手动调整计时器顺序。`sort_order` 与 `TimerRepository.reorder` 存在但无调用方：列表按存储顺序展示，M5 对闹钟给出了同样答案，且拖拽界面还意味着放弃 `LazyColumn` | v1 不计划 |
| 逐计时器的振动、音量渐强或关闭挑战覆写。`timers` 恰好只有一个可空设置列（铃声）；再加四个需要为路线图未要求的设置改动 schema | v1 不计划 |
| 针对多个已到期计时器的“全部停止”。每个到期计时器需单独确认关闭 | v1 不计划 |
| 预设管理页（增删快捷启动时长本身）。M10 设置页可编辑 `default_timer_ringtone_uri`，但预设列表仍只能通过设置面板上的两个手势编辑 | v1 不计划 |
| 计时器的关闭挑战或贪睡。（计时器音量渐强已随 #22 落地，作为应用级计时器设置。） | v1 不计划 |
| 在 UI 中显示 `TimerSnapshot.anchorIsStale`。重启修复让它极其罕见且数值本身已足够诚实；v1 的行不标“估算” | v1 不计划 |
| 计次导出、分享、删除或编辑，以及任何“历史运行”记录。计次属于产生它的那次运行；保留旧运行是另一项需独立建表的功能 | v1 不计划 |
| 实时状态胶囊上的“计次”按钮。胶囊按设计只有两个控件，加第三个会推翻 M4 已断言的契约 | v1 不计划 |
| 用户可配置的计次上限或读数精度。两者都是有理由的常量（999 次、百分之一秒），M10 设置页不要求暴露它们 | v1 不计划 |
| 计次的排序、分组或过滤。列表按序号倒序（最新在前），仅此而已 | v1 不计划 |
| 开始前倒数、分段闹钟，或秒表的任何声音/振动。它必须静音，构建规则对此有硬约束（§8） | v1 不计划 |
| 秒表标签页上的指针表盘或 `MaterialShapes` 展示件。`PLAN.md` §8 仅批准在模拟世界时钟表盘、响铃屏与计时器进度上使用展示件；秒表没有可供表示比例的“进度” | v1 不计划 |
| 在 UI 中显示 `StopwatchReading.anchorIsStale`，原因同计时器：修复让它转瞬即逝，且显示值本身已诚实 | v1 不计划 |
| `world_clocks.label` 的重命名 UI。该列在**读取**时生效（有标签则显示），M10 备份也已在导出/导入中携带它，但应用内仍无*写入*标签的入口 | v1 不计划 |
| 逐城市详情页、地图、日出/日落时间或昼长条。`DayNight` 是用于形状变形的约定俗成公式，而非星历表（§16） | v1 不计划 |
| 时区选择器中的实时时间或长时区名。用户快速滑过的列表若渲染 450 行 ICU 长名称代价不小，而且会跳动的选择器本身就是噪音 | v1 不计划 |
| 按 `sort_order` 以外的任何方式重排世界时钟：不按大洲分组、不按时差排序、不支持置顶。列表就是用户排定的顺序 | v1 不计划 |
| 响铃屏或计时器进度上的 `MaterialShapes`。`PLAN.md` §8 批准了两处，但 M8 未重建它们，构建规则（§8）让放宽白名单成为一次刻意编辑 | v1 不计划 |
| 截图与商店页打磨 | M11 |

同样刻意缺失：任何预置默认数据。首次启动没有示例闹钟，也没有主世界时钟，所以空状态是真正的空状态。

闹钟引擎还刻意留了三处缺口：

- **无漏响闹钟通知或历史记录。** 自动静音的闹钟会静默视为漏响。不在 v1 路线图中。
- **无即将响起闹钟的常驻预告（此处指早期说明；#16 已加入 2 小时窗口内的即将响起通知，见 §11）。** `getNextAlarmClock()` 已画出状态栏图标，这就是平台的答案。
- **无内置回退铃声。** 音频链最终收尾于强制振动（§11）。应用虽内置了一段铃声“Timer expired”，但它仅作为选择器中的可选项存在，并非回退链中的一环。

---

## 11. 闹钟引擎

本里程碑真正的交付物；动任何与闹钟相关的代码前请先读本节。

### 形态

`AlarmResolver.resolve(alarm, state, now, zone)` 是**纯函数**。它返回下一次触发时间点、来源、*此时应持久化的响铃状态*，以及两条位于状态表之外的指令（`clearSkipFlag`、`disableAlarm`）。它从不碰仓储、时钟或 `ZoneId.systemDefault()`，因此本里程碑最难的一半可以直接用纯 JUnit 测试和手工输入调用，无需任何假实现。

`AlarmEngine` 拥有解析器要求的每一次写入，以及对四条接缝的每一次调用。它**绝不由 Flow 驱动**：解析会写状态，若引擎在每次仓储发射时重调度，就会被自己的写入重新触发。`reschedule()` 均由外部显式调用：来自 `ClockulaApp`、各接收器和闹钟编辑器。`upcoming()` 以预览模式运行同一个解析器并*丢弃*它返回的状态；读取不得写入，测试会断言在整个收集过程中存储没有任何写入记录。
“闹钟将在……”提示条（#19）也构建于 `upcoming()` 之上。应用级单例 `AlarmSetAnnouncer` 仅记录列表或编辑器里的用户操作刚设置了*哪一个*闹钟；当处于 resumed 状态的界面显示它时，文案通过 `AlarmSetCountdown`（纯函数，位于 `domain/alarm/`）从 `upcoming()` 推导：只播报已启用闹钟的自然触发，按列表行倒计时同样的规则取整，绝不播报贪睡或响铃。因此任何路径关闭或删除的闹钟都不会被宣告为已设置，而 `AlarmClock` Intent（本就有状态栏图标）也不会触发它。该宣告是*状态*，会一直保留到某个界面将其完整展示完毕：选时间 → 确定 → 返回会很快撤下编辑器的提示条，下方的列表会接力显示。编辑器在选时间后立即宣告，对重复星期点击则等待一秒稳定下来，使周一到周五合并为一条提示；该等待以及编辑器内会改变触发时间的写入与重调度，都会按点击顺序在应用作用域上执行，因此立刻离开编辑器既不会丢宣告，也不会留下未调度的已存时间。单调时钟上超过十秒的宣告会直接丢弃而不显示。

`upcoming(refresh: Flow<Unit>)` 把**重读节奏作为参数**接收。解析器需要 `now`，`upcoming` 在两个仓储 Flow 的 `combine` 内部读取它，否则基于它构建的倒计时会冻结到下次数据库写入。把节奏参数化既保持了 `PLAN.md` §5 的纪律（时间是参数，而非环境隐式读取），又不必给引擎塞入 `Ticker` 这类 Android 形态依赖：默认值 `flowOf(Unit)` 表示“每次仓储发射解析一次”，不影响既有调用方；闹钟界面则传入 `ticker.ticks(30.seconds)`。重新解析依然是只读的，测试会收集多次刷新并断言 `alarm_states` 零写入。

每个入口都是对 `alarm_states` 的读-改-写，它们来自彼此毫不了解的线程（`Dispatchers.Default` 上的广播、`ClockulaApp` 启动重同步、响铃界面），因此**串行化在同一个 `Mutex` 上**。没有它，*由触发广播引发的*冷启动可能会读到响铃前的状态，然后将其写回覆盖掉 `ringingSince` 或已处理水位线，结果要么把闹钟静音，要么让它响两遍。该锁不可重入，所以严格只有一层持锁：公开入口方法。`ClockulaApp` 通过 `onBootCompleted()` 进入而非逐一调用 repair、resume 和 reschedule，以便整轮执行都落在锁内。

### 优先级：固定且全序

1. **已禁用** ⇒ 清除贪睡、响铃与跳过水位线；保留 `handled_occurrence`，因为重新启用不得解除已关闭的抑制。
2. **响铃中**且位于“自动静音时长”窗口内 ⇒ `RESUMED_RING`，不调度任何东西：它不是未来的闹钟，而是正在发生的闹钟。响铃期间把时钟*往回拨*会得到负时长，仍落在窗口内，因此继续响铃。超出窗口则作为漏响自动关闭，解析继续向下穿透。
3. **已贪睡**且在未来 ⇒ 贪睡即下次触发，除非自然触发更早（这样定义是为了让函数成为全函数）。已到期但迟到未超响铃窗口 ⇒ 仍是该贪睡，保留其已过去的时刻，由 AlarmManager 立即触发：重启前承诺的贪睡必须兑现。更早则放弃。
4. **自然触发**，套用 §4 的宽限窗口、水位线与跳过规则。

### 响铃周期

一个周期在闹钟触发时开启，在手动关闭、达到贪睡上限，或超过**“自动静音时长”**窗口后自动静音时关闭。该窗口自 #17 起成为设置项（设置 › 闹钟：1、5、10、15、20、25 分钟或“永不”），默认 **10 分钟**——即 AOSP DeskClock 默认值和 v1 的固定值，因此升级无变化。贪睡会保持周期开启。

凡是衡量响铃处都从 `ClockDefaults.alarmSilenceAfter` 读取该窗口：解析器的响铃检查、`onFire` 设置的兜底定时，以及重启打断的响铃是否恢复。`AlarmResolver.resolve` 要求显式传入它而不设默认值，防止任何调用方按用户未选的窗口来衡量。贪睡到期后最迟多久仍会响起，取该窗口与 **`AlarmRing.SNOOZE_GRACE`（v1 的十分钟）中的较长者**：调短“自动静音时长”不得让已承诺的贪睡更容易在重启时丢失。

**“永不”实为一小时。** 兜底定时同样用来防止手机落在家中一直响到耗尽电量、限定响铃服务的唤醒锁时长，以及避免几小时后重启时恢复一场无人听见的响铃。因此“永不”映射为 `SilenceAfter.HARD_STOP`（60 分钟），长于任何有限选项，设置说明也用文字明确告知这一点。存储值在读取、写入及备份导入时均经 `SilenceAfter.sanitise` 清洗：60 及以上即“永不”，因此没有任何值能突破硬上限；负数回退到默认值而非钳位下限（那样会变成“永不”）。

响铃期间修改该设置会立即生效。设置页通过 `AlarmEngine.setAlarmSilenceAfter()` 写入，它在同一把锁内且不可取消地按新窗口从响铃*开始时刻*重新衡量当前响铃：已超时则通过 `closeCycleLocked` 按漏响关闭周期；仍在窗口内则将兜底定时移至新终点。时钟变更也会在重调度前按同样方式重新衡量：兜底定时是挂钟注册，因此时钟往回拨时最多按拨后时间重新设为一个窗口，往前拨超过窗口则直接关闭。若时钟被拨到响铃开始时刻之前，响铃起点会重锚为现在并落库一次，免得后续衡量把负时长误读成还剩一整轮；响铃中途往回拨最多多响此前已响的时长，而 v1 的固定兜底对此毫无约束。若兜底定时触发时响铃仍处于当前窗口内（因用户调大设置而留下的旧队列），它会重新武装而非关闭。

计时器设置出于同样原因通过 `TimerEngine.setTimerSilenceAfter()` 写入：在引擎锁内，它会先将已经超出旧窗口的会话记为已失效——即使尚无服务轮次见到它静音——防止调大设置后它又重新响起。

每当解析器关闭响铃（时钟前跳、响铃中的闹钟被关掉、重启耗时超过窗口），`persist` 都会停止响铃服务并取消兜底定时：存储说没有东西在响，就不能有任何声音。早期该路径只清除了 `ringingSince`，把停音丢给兜底定时。而解析器按漏响关闭的周期（超过窗口的响铃，或从未触发的贪睡）也会像 `closeCycleLocked` 一样**禁用单次闹钟**；若继续向下穿透，就会把它武装到明天同一时刻。

**非重复闹钟在周期结束时禁用，绝不在开启时禁用。** 一开始就禁用会清掉它自己的贪睡，导致闹钟在贪睡中途消失。自 M9 起其上多了一条分支：**临时**闹钟（`delete_after_use`，仅在契约的 `SKIP_UI` 创建路径上置位）在永久闹钟本应被禁用的每一处都会被**删除**而非禁用。`persist` 的 `disableAlarm` 和 `closeCycleLocked` 都统一经由私有方法 `disableOrDeleteLocked`。`alarm_states` 的外键会级联删除响铃状态，而既有的 `!isRepeating` 守卫让用户事后改为重复的闹钟天然安全（§17）。

供读者检索的引擎动词清单：`reschedule`、`onFire`、`onAutoSilence`、`snooze(id, minutesOverride = null)`、`dismiss`、`dismissUpcoming`、`dismissUpcomingOccurrence`（#16）、`onUpcomingWindow`、`onBootCompleted`、`resumeRingingIfAny`、`ringSession` 以及只读的 `upcoming`。M9 新增了后面的关闭方法与贪睡参数：`dismissUpcoming(id)` 同时服务于 `AlarmClock` 契约的关闭*和*选择对话框，使用户的关闭与助手的关闭走同一套代码。它会关闭响铃，或锁定重复闹钟的跳过，或禁用（乃至删除）单次闹钟，且**只取锁一次**。调用方若自己串 `find` → `setEnabled` → `reschedule`，就会在读取与写入之间和触发广播竞态，这正是这把锁存在的理由。`minutesOverride` 是一次性的，限幅到 1..60 且**不写入任何地方**：契约规定设置 `EXTRA_ALARM_SNOOZE_DURATION` 不得改变默认贪睡时长，测试会断言存储行与偏好文件都原封未动。它也不额外多给贪睡次数：被拒绝的贪睡仍会关闭闹钟。

关闭周期时，只有**当该闹钟正是此刻正在响铃的那一个**，才会碰响铃服务和自动静音注册。两者都是全局单槽位（只有一个响铃服务，停掉它就会停掉一切在播声音），因此从通知栏关闭一个仅仅*正在贪睡*的闹钟，必须让另一个真正响铃的闹钟及其兜底定时完好无损。

**最多只有一个闹钟在响铃，新触发的闹钟会抢占接管。** 两个铃声同时响不是功能，排队则凭空发明一个 07:00 无人能调试的状态机。被挤掉的闹钟保留其水位线，因此重新解析槽位时不会立刻反扑。由于其周期未关闭就被挤掉，被挤掉的单次闹钟会同其他所有关闭路径一样被关掉（若为临时则删除）。

`snoozeLimit == 0` 表示**禁用贪睡**，而非无限；v1 不提供无限贪睡，“0 表示无限”是个陷阱。被拒绝的贪睡会直接*关闭*闹钟，绝不把用户困在关不掉的闹铃里。

### 三个刻意分离的 AlarmManager 槽位

| 槽位 | 注册方式 | 用途 |
|---|---|---|
| 下一闹钟 | `setAlarmClock(AlarmClockInfo(fireAt, showIntent), …)` | 用户的下一个闹钟。豁免 Doze，也是唯一会填充 `getNextAlarmClock()` 的变体 |
| 自动静音兜底 | `setExactAndAllowWhileIdle` | 停止无人关闭的响铃 |
| 即将响起检查（#16） | `setExactAndAllowWhileIdle`，否则 `setAndAllowWhileIdle` | 在下一个即将响起闹钟的窗口打开时唤醒；见下文 |

将它们分开是因为 `getNextAlarmClock()` 负责绘制状态栏图标和锁屏行：如果兜底定时共享那个槽位，它就会把用户 07:00 的闹钟覆盖成内部的 07:10。每个槽位拥有独立的 `PendingIntent`、独立的请求码和独立的取消操作。测试会断言任意两个请求码互不冲突，因为冲突正是兜底定时吃掉用户闹钟的方式。**贪睡确实**走下一闹钟槽位：贪睡中的闹钟*就是*下一个闹钟。

如果精确闹钟不可用，闹钟仍会通过 `setAndAllowWhileIdle` 注册。没有第三条分支：迟到能忍，静音不能。

### 即将响起通知（#16）

对于已经醒着的用户，快要响的闹钟无需打开应用即可关闭：闹钟进入窗口后弹出一条静音的“即将响起”通知并附带**关闭**按钮，打开应用时闹钟行上也会出现同样的关闭芯片。

- **窗口长度**为 `UpcomingNotices.LEAD` = 自然触发前**两小时**，即 AOSP DeskClock 自身的提前量，据称 Google Clock 亦然。通知静音且为低重要性，早点出现毫无代价。它是常量而非设置：`alarm_upcoming` 渠道本身就是开关。只有 `FireSource.OCCURRENCE` 符合条件：贪睡闹钟自带含关闭按钮的通知，响铃闹钟则归响铃屏负责。
- **集中维护真相。** 所有会改变闹钟的路径最终都会落入 `rescheduleLocked`，因此在完成真实注册*之后*，正是在那里同步通知并为最早尚未打开的窗口武装第三个槽位。该检查也会在已通知触发点的宽限窗口到期后（防止通知比迟到的触发活得更久）以及已锁定跳过的宽限窗口到期后（让提前关闭的跳过按时消耗完毕，列表不再对已过去的触发显示“跳过下次”）各唤醒一次。两者都刻意等完宽限期而非卡在触发瞬间：届时仍在途的触发广播会因太晚而被拒，检查因此永远不会与其竞态。同步过程包裹异常捕获，通知失败零代价；在触发路径上它会推迟到响铃启动之后再跑，避免 binder 调用挡在触发与出声之间。检查的接收器只调用 `onUpcomingWindow()`，即 `reschedule()`。
- **关闭即 `dismissUpcoming`，锁定到单次触发。** `dismissUpcomingOccurrence(id, fireAt)` 在锁内重新解析，仅当该闹钟的下次触发仍是那一次自然触发*且仍在未来*时才执行；否则返回 `DismissOutcome.Stale` 且不关闭任何东西。没有这个锚定，正好在闹钟开响瞬间落下的点击就会关掉响铃并绕过关闭挑战。匹配时，它走 `dismissUpcoming` 自己的分支：重复闹钟跳过该次触发，单次闹钟关掉（临时则删除）。锁定跳过时已在途的触发广播会被 `onFire` 判为 `Ignored`，因为它会核对已锁定跳过水位线与广播携带的时间点。只核对跳过：已处理水位线仍交给解析器，后者刻意允许时钟往回拨后将已处理触发重新武装到未来。重复闹钟的解析结果会在锁定跳过前先落库，防止早已过期却未消耗的旧跳过吞掉新的跳过。有一处毫秒级窗口是刻意留下的：若关闭操作恰好跨越触发瞬间，且另有一次重调度在已发出的触发广播被处理前先消耗掉了跳过，该广播仍可能响起。要封死它需在标志之外另存跳过墓碑，而每次尝试都会在别处撕开更糟的窗口（宽限期内被关闭或重锁定的跳过）；在毫秒级竞态下误响一次，比那两种后果代价都低。
- **响铃前不设关闭挑战**，与 Google Clock 一致。挑战用于在闹铃响起时证明你已清醒；在此之前，编辑器里本就有一个无挑战开关可直接跳过。通知上的关闭按钮确实要求**解锁**（`setAuthenticationRequired`），防止别人拿起锁屏手机就能关掉闹钟。该标志需要 Android 12；低于此版本时通知设为 `VISIBILITY_SECRET`，隐藏于安全锁屏之外。它设为 local-only，绝不桥接至手表，因为在手表上解锁要求不生效。
- **通知权限被拒**只会失去通知，行上的芯片仍正常工作。滑动清除通知会通过 delete intent（仅在用户滑动时触发，应用自行取消、重启或屏蔽渠道都不会触发）以 `id@fireAt` 键记录在小型 SharedPreferences 文件中。因此即使在新进程里重调度也不会把用户滑掉的通知复活，而被系统清走的通知则会重新出现。

**`showIntent` 在 M9 之前一直是错的。** 当用户点击状态栏闹钟图标或锁屏下一闹钟行时，系统打开的就是它；以前它带 `FLAG_ACTIVITY_CLEAR_TASK` 指向响铃界面，于是点击“我的下一个闹钟”会为一个**并未响铃**的闹钟打开响铃屏，解析为 `Finished` 后又自己关掉。现在它只带 `AlarmIntents.ACTION_SHOW_ALARMS` 和 `NEW_TASK` 打开 `MainActivity`：`MainActivity` 是 `singleTop`，因此已有任务会被拉到前台，由 `onNewIntent` 选中闹钟标签页——这才是“给我看下一个闹钟”的本意。一条构建规则会在 `AndroidAlarmScheduler` 再次点名 `AlarmRingActivity` 时让构建失败（§8）。

### DST（夏令时）

`AlarmOccurrences` 按*本地日期*向前推进，并通过唯一的 `ZonedDateTime.of(date, time, zone)` 调用把每个日期映射为时间点——这是应用内唯一感知 DST 的调用。在昨天触发时间上直接加 24 小时，正是本里程碑存在的理由去避免的 Bug。

| 转换类型 | java.time 默认解析器 | 用户看到的行为 |
|---|---|---|
| **缺口**（拨快进入夏令时）：该本地时间不存在 | 按缺口自身长度向后顺延 | 柏林夏令时拨快之夜的 02:30 闹钟在本地 **03:30** 响起。会响；绝不跳过。30 分钟的缺口就顺延 30 分钟，而非一小时 |
| **重叠**（拨慢退出夏令时）：该本地时间出现两次 | 取**较早**的偏移 | 退出夏令时之夜的 02:30 闹钟只响**一次**，在第一个 02:30。绝不迟到，绝不响两遍 |

这些正是 AOSP DeskClock 的行为，也是用户会认同的两个答案（“我还是被叫醒了”、“我只被叫醒了一次”），而且直接白嫖平台能力而非手写偏移算术。它们由测试在 Europe/Berlin、America/New_York、Australia/Lord_Howe（30 分钟缺口）和 Pacific/Apia（消失了一整个日历日）断言精确时间点，而非靠注释保证。

相比之下，贪睡是**绝对时间点**：任何夏令时转换都挪不动它。

### 绝不静音

唯一的不可妥协底线，构建为一条回退链。它始于纯函数 `AudioSourcePolicy.sourcesFor(ringtoneUri)`（JVM 测试可完整枚举）；静音哨兵在这里解析为**空音源列表**，正因如此第 4 步会触发，所以“静音”意味着“仅振动”而非“毫无动静”：

1. 闹钟自身的铃声 URI，否则
2. 设备默认闹钟 URI，否则
3. `RingtoneManager.getDefaultUri(TYPE_ALARM)`，否则
4. **强制振动**：`RingFallbackPolicy.vibrationRequired` 会强制开启振动，即使该闹钟被用户设为不振动，因为在没有音源时另一个选择就是彻底静音。

音频归前台服务所有，通过 `USAGE_ALARM` / `CONTENT_TYPE_SONIFICATION` 播放以适用勿扰模式的闹钟豁免，并申请 `AUDIOFOCUS_GAIN_TRANSIENT`：闹钟是打断，不是闪避（duck）。音量渐强是纯函数 `MIN + (1 - MIN) · progress²`，每 200 ms 步进写入 `MediaPlayer.setVolume`，**绝不**写入 `AudioManager.setStreamVolume`（那样会改动用户自己的闹钟音量并遗留修改）。

`RingPresentationPolicy` 决定响铃如何*呈现*，其 `soundsAnyway` 在全部八种能力组合下都为 true（已穷举断言），因为那是整个应用赖以生存的不变量。

**M6 将这条链条共享给了计时器路径。** `MediaPlayer` 封装、`USAGE_ALARM` 属性、瞬态焦点请求、prepare-and-release 循环、渐强步进器、循环波形、`AudioSourcePolicy`、`RingFallbackPolicy` 与 `VolumeRamp` 全部迁至 `ring/` 和 `domain/ring/`，由两边原样共用，因此对计时器而言“静音”同样意味着“仅振动”。闹钟**自己保留**全屏 Intent、响铃 Activity、关闭挑战与贪睡；计时器参数化自己的铃声、自己的振动与渐强设置（#22；除非用户要求，渐强为 **0 秒**）以及自己的“自动静音时长”设置。其余见 §14，包括二者谁赢得唯一的音频流。

---

### 日期与暂停

两个可选字段在不触动解析器优先级的前提下塑造触发序列（#21）。两者都是**本地日期**，因此“28 号周四”指触发到达时手机所在时区的 28 号，且统一由唯一了解 DST 的 `AlarmOccurrences.sequence` 应用：

- **`scheduledDate`**（仅单次闹钟）是*下界*：排除更早本地日期上的所有候选。它不是过滤器，所以序列保持无限。若手机关机期间错过了指定日期，闹钟表现与错过的普通单次闹钟完全一致，会在下一个对应时刻响起；调用序列 `.first` 的贪睡与跳过路径也绝不会枯竭。在指定日期响铃会像任意单次闹钟一样关闭周期：闹钟自动关闭。
- **`pause`**（仅重复闹钟）是*空洞*：丢弃本地日期落在区间内的候选。实现上直接跳过区间而非逐日迭代，因此哪怕损坏出跨数百年的暂停也只需一步。“跳过下次”在暂停的闹钟上仍可用，会跳过暂停后的第一次响铃；它继续充当暂停的快捷版。

两者都会自动清除，且规则精确而非近似：一旦日期或暂停整体早于 `firstDateFor(now - fireGrace)`（序列考察的最早本地日期），就会被清除。此时它已不可能改变任何一个候选，清除不会改动行之外的任何语义。以 `now - fireGrace` 而非今天作为基准是承重设计：若以今天为准，午夜结束的暂停会在 00:00 被清掉，使最后一天 23:59 的触发通过宽限窗口漏响。解析器在每个分支（含已禁用闹钟）都会报告 `clearScheduledDate` / `clearPause`，引擎将其写成以“当前存储值仍等于刚解析的值”为条件的定向列 `UPDATE`，因此对旧暂停的解析绝不会清掉编辑器刚选的新暂停，也不会重写任何其他列。编辑器中每一次可能移动触发时间的写入（时间、星期、日期、暂停）都经过 `AlarmEngine.onScheduleEdited`，它会丢弃仍在未来的跳过水位线，让解析器按新序列重新锁定：移除暂停不能把跳过留在旧暂停后的第一次，在已跳过那天上加暂停不能把跳过白白花在本来安静的日子上，改时间不能让被跳过的那天按新时间响起。

期间各表面绝不展示过期值：`AlarmSchedule` 仅在指定日期的触发尚未到来时展示日期，仅在暂停最后一天尚未过去时展示暂停。编辑器的日期选择器从 `AlarmSchedule.earliestDate`（该闹钟下一个普通触发的日期）起选，因此既选不到过去日期，也选不到“今天但时刻已过”；若日期设为今天且把时间调早到当前之前，则丢弃该日期。选择日期会自动开启闹钟，免得关着的闹钟显示“已定于……”却保持静音。选择重复星期会清除日期，清空最后一个星期则会清除暂停，与 Google Clock 一致。`AlarmClock` 契约无法表达这两个字段，因此 `SET_ALARM` 绝不复用仍带有效日期或暂停的闹钟（§17）。

---

## 12. 应用外壳

四个标签页，一个宿主，以及一个随当前运行对象流动的常驻表面。

### 导航

使用 `material3-adaptive-navigation-suite` 中的 `NavigationSuiteScaffold`，并采用其默认 `navigationSuiteType`：紧凑宽度上为 M3 Expressive **短导航栏**，中等与展开宽度上为**宽侧边栏（wide rail）**。刻意采用默认值而非手写 `if (compact) NavigationBar else NavigationRail`，因为默认值还覆盖了桌面折叠姿态（tabletop）和紧凑*高度*等手写分支容易悄然出错的情况。

**四个标签页是同一个 `HorizontalPager` 的页面（#2）。** 在此之前，每个标签页都是独立的 `NavHost` 路由，返回栈是选中标签页的唯一真相来源；标签页只能点击切换。现在它们共处一条路由 `ShellNavigation.TABS_ROUTE`，**pager** 才是选中标签页的唯一真相来源：其状态可保存（saveable），提升到 `NavHost` 之上以便从编辑器点击也能切换它，且在旋转和进程死亡后保持不丢，无需自建易漂移的镜像。`NavHost` 只保留压在标签页之上的页面：两个编辑器、计时器设置页、设置。每个标签页仅在位于屏幕时组合（`beyondViewportPageCount` 保持为 0），离开屏幕时在自身页面键下保留可保存状态，其 ViewModel 保存在 tabs 路由的 store 中。

仅在使用导航**栏**时开启滑动切换：导航栏是这四个标签页的水平排列，左右滑动与其一一对应。在侧边栏（平板、展开的折叠屏）旁，标签页垂直堆叠，用户看不到与横滑对应的视觉隐喻，因此此时 pager 仅允许点击切换。外壳自行计算 `NavigationSuiteScaffoldDefaults.navigationSuiteType` 并把同一个值传给 scaffold，确保两者不可能不一致。

外壳遵循的策略是纯函数 `ShellNavigation`：

- 在标签页内点击相邻标签时平滑滑过去，跨越两页时则直接跳转，避免把中间页组合并闪过画面；
- 在嵌套页面上方点击标签页时，先弹出返回到标签页根路由再跳转；在编辑器下重新点击所属标签页会关闭编辑器，这正是 M5 编辑器依赖的契约。嵌套页面不再按标签页各自保留并在切回时恢复：每个页面都实时落盘（M5 D22），弹出不会丢失任何东西；
- Intent 请求打开的标签页（通知、微件、导出入口）执行同样的“弹出并跳转”：它永远落在标签页本身，而非上次停留的嵌套页面。微件在 `openAppIntent` 中统一构造该 Intent，除 `NEW_TASK` 外还携带 `CLEAR_TOP` + `SINGLE_TOP`，这样留在 `MainActivity` 任务顶部的 Activity（如编辑器打开的选择器）会被关闭，Intent 能抵达 `onNewIntent` 而不只是把任务拉回前台。两个时钟微件打开其配置页逐实例选定的标签页（`ClockWidgetTapTarget`，与样式相邻存储；未设时默认为闹钟，#8）；
- 从其余三个标签页按返回会回到**闹钟**；从闹钟页或空路由按返回会退出应用；嵌套页面的返回属于 `NavController`，不属于外壳。

预测性返回使用 kit 的 `Modifier.predictiveBack`，并严格按该策略门控：在闹钟页处理器是*关闭*的，手势直接透传给系统并预览退出应用，这才是真实的预览。嵌套页面使用 kit 的 `fadeThrough()`，因为它们与标签页之间没有空间位置关系，滑动转场反而会制造虚假的空间感。

### 实时状态胶囊（Live Pill）

`PLAN.md` §9 要求一个从每个标签页都可触及的运行状态表面。它真正的谓词是**活跃（active），而非运行中（running）**：从胶囊上点暂停不能让胶囊在按下去的拇指底下直接消失，否则用户从其他标签页就没有恢复或停止的入口了——而那正是胶囊要解决的问题。因此它在 `RUNNING`、`PAUSED` *与* `EXPIRED` 时都会显示，唯有它自己的“停止”（调用 `reset()`，绝非 `delete()`）会收起它。

优先级是全序的；第一个命中者胜出：

| # | 主体 |
|---|---|
| 1 | 此刻读作**已到期**的计时器（存储为 `EXPIRED`，或存储为 `RUNNING` 但快照已归零） |
| 2 | 读作**运行中**的计时器，取剩余时间最短者 |
| 3 | 读作**已暂停**的计时器 |
| 4 | **秒表**，当其状态不为 `IDLE` 时 |
| 5 | 否则不显示胶囊 |

同一计时器分桶内按 `sortOrder` 再按 `id` 打破平局，复用闹钟引擎优先级已有的“小 ID 胜出”规则，全应用保持同一条规则。计时器优先于秒表，因为计时器有截止时刻：错过计时器有代价，错过秒表一跳没有。

**M6 将第 1–3 行移入了 `TimerReadings`，并改写 `LivePillSelector` 去调用它。** 通知和响铃需要同样的答案（“多个运行中计时器里这条针对哪一个”），复制三份比较器正是三个表面开始打架的源头。`LivePillSelectorTest` **未作修改即通过**，证明抽取未改变行为；`LivePillSelectorPrecedenceTest` 交叉验证两个调用方保持一致。胶囊保留自己的三值 `LivePillMode`，因为它还要描述秒表，通过一个穷尽 `when` 从 `TimerMode` 映射而来。

**M6 同时把胶囊的计时器操作改指到了 `TimerEngine`。** M4 当时直接调用 `TimerRepository.pause/start/reset`；M6 之后存在需要随状态同步移动的 AlarmManager 注册与前台服务，直接从胶囊暂停会让到期槽位指向死掉的截止时刻、服务挂着过期通知。虽说下次扫描找不到到期项也会自愈，但既浪费又错误。

**M7 对秒表分支做了同样改造**，原因相同：M7 之后存在需要随状态同步的前台服务，直接暂停会让通知栏继续挂着运行中的秒表，点停止则会留下空荡荡的服务。胶囊自身契约不变：RUNNING 和 PAUSED 时显示，IDLE 时绝不显示；停止是 `reset()` 而非 `delete()`；且刻意**不设“计次”按钮**，因为胶囊按设计只有两个控件。

模式与数值均来自基于存储行*快照*（而非原始行）的 `TimerReadings` / `StopwatchReadings`，因此 §5 关于单调运行时间与挂钟时间、以及过期锚点的全部规则只实现一次。结果就是：运行中的计时器归零时胶囊立即翻转为 `EXPIRED`，无需等到到期扫描写入 `markExpired`。胶囊绝不倒数进负时间，也绝不会一边声称运行一边显示 `0:00`。

M4 曾注明这种双写入方场景当时无法手工演示。**现在可以了**，且表现正确：胶囊与扫描都经由 `Timer.snapshotAt` 读取，因此写入落地前胶囊显示的那一帧，与落地后行上显示的完全一致。

胶囊**不是** live region：按 1 Hz 播放的话，TalkBack 会在它运行期间一直不停播报倒计时。读数改用一句完整的 content description，仅在聚焦时朗读，绝不主动打断播报。

### 第三条时间形状的接缝

`Ticker` 加入 `domain/time/`，与 `WallClock`、`ElapsedRealtimeClock` 和 `ZoneProvider` 并列。读数必须在无仓储写入时前进，而 §5 的纪律是时间作为*参数*传递：因此“现在重读时钟”成为注入的 Flow，而非调用点上的 `delay`。它会立即发射一次，然后按周期发射（胶囊为一秒，因为胶囊格式化到整秒），新订阅者永远不会空白。`RealTicker` 内部只有 `delay`，可在 `runTest` 的虚拟时钟下测试。

`alignedTicks(unit)` 是面向整挂钟时间单位读数的同一接缝：首次立即发射后，它等待 `WallBoundaries.untilNext(now, unit)`，并在每次唤醒后重新对照 `WallClock` 测量，因此会精准落在整秒或整分钟边界上，单次跑偏的 `delay` 不会累积。等待中途修改系统时钟要等本次等待结束才会追上，因此使用长周期的调用方会在收到 `ClockChanges`（系统宣告时间或时区已变的信号）时重启 Flow。世界时钟是它唯一的调用方（§16“节奏”），正是这样做的，因此长周期并不意味着响应慢。

### 关闭挑战，以及为何它绝不会困住任何人

`ChallengeGate` 是一个纯状态机，其唯一布尔值 `open` 表示“此刻允许关闭”。`PLAN.md` §4 的“绝不能把用户困住”被写成了可执行逻辑而非口头承诺：对于每一种挑战类型，逃生通道都会在**答错三次**或**响铃满六十秒**（先到者为准）时打开，作为针对 `DismissChallenge` 的参数化不变量断言，而非三条顺风路径测试。

另外三条保证并行成立。贪睡永远不受门控：门控只保护关闭。无论门控状态如何，自动静音仍会在“自动静音时长”窗口到达时结束响铃，因为那是引擎的职责，界面只是跟随会话进入 `Finished`。而且答错没有锁定、也没有惩罚计时，只是换一道题而已。

完成长按本身*就是*关闭，答对本身*就是*关闭：不需要“解完题再点一次关闭”，免得半梦半醒的人还得发现第二步。长按目标还附带一个直接完成的无障碍 `onClick`：TalkBack 无法执行按住不放，而屏幕阅读器解不开的挑战恰恰是需求禁止的“困住用户”。

---

## 13. 闹钟界面

第一个拥有真实内容的标签页，也是为 §4 的 schema 和 §11 的引擎赋予面孔的里程碑。

### 同一扁平宿主内的两个目的地

列表留在 `ALARMS` 标签页路由；编辑器是同一 `NavHost` 中的**兄弟**路由 `alarms/edit/{alarmId}`，带 `NavType.LongType` 参数。三个性质直接从 §12 的既有策略自然推出，无需重新发明：`destinationOf("alarms/edit/7")` 为 null，因此编辑器打开期间闹钟标签页保持高亮；该路由的 `onBack` 为 `Exit`，因此外壳的预测性返回处理器让路，由编辑器自行弹出；点击标签页的 `popUpTo(start.route)` 会弹出编辑器，这正是 §12 为本里程碑写下的契约。标签页改成 pager 页面（#2）后，列表改驻共享的 tabs 路由，同样三条性质通过 pager 依然成立：编辑器下方仍选中闹钟页，外壳在嵌套路由返回时让路，在编辑器上方点标签页会弹出它。

这里**没有“新建闹钟”哨兵 ID**。FAB 直接创建闹钟（已启用、非重复、下一个整点、全部覆写为空）再导航到它的 ID。只有一种路由形状、一条加载路径，ViewModel 里没有“我正在编辑的东西尚不存在”的分支。

正是这个决定，敲定了 `PLAN.md` §6 中一句否则会被过分字面解读的话。§6 说畸形的 `SET_ALARM` Intent “会以预填状态打开编辑器，**而不是写入任何东西**”。本应用里根本不存在“对着空对象打开编辑器”，为 M9 发明一个会推翻上述规则。这句话的真正力度在于**“`SKIP_UI` 绝不意味着跳过校验”：用户必须亲眼看到这个闹钟，而不能背着用户悄悄写进去**，而这一点得到了严格遵守：不完整或畸形的 `SET_ALARM` 会用*合法*的那部分 extras 创建行（时间为 `AlarmDefaults.nextWholeHour`，已启用，绝非临时），然后把用户送进它的编辑器，时间选择器、星期选择器和**删除**按钮都在拇指下。绝不会静默写入并隐藏，这正是 §6 所禁止的（§17）。

### “你要关闭哪一个？”——选择对话框

`AlarmClock` 契约要求当 `DISMISS_ALARM` 搜索返回两条或更多匹配项时，显示结果并让用户选择。对于“从简短列表中选一项或取消”，M3 的规范组件是**包含列表的基础对话框**：默认配置的 `AlertDialog`（`surfaceContainerHigh`、28dp 圆角、`headlineSmall` 标题、tonal elevation 3），而不是全屏对话框（用于完整任务）或底部抽屉（这是一个提问而非操作表面）。

行是放在可 `verticalScroll` 的 `Column` 中的标准 M3 `ListItem`，每行携带与闹钟列表相同的三项信息：经由 `rememberAlarmTimeFormatter`（应用内唯一格式化器）格式化的时间、作为副标题的标签、作为上标（overline）的重复摘要。对话框与背后的列表因此完全一致。每行都设置 `ListItemDefaults.colors(containerColor = Color.Transparent)`，因为 `ListItem` 默认容器色是 `surface`，比对话框自身的 `surfaceContainerHigh` *更低*，否则会为每行画出明显发亮的色块。操作按钮**只有一个**——“取消”，放在 `confirmButton`（M3 放置单一按钮的位置）：点击行本身*就是*答案，沿用 M4 关闭挑战的同一规则。每行将子元素合并为一条 content description，念出时间、标签与点击后果，48dp 触控区则由 `ListItem` 免费提供。

`DismissChooser.rowsFor(rows, ids)` 是纯函数，按 `AlarmsViewModel` 现有 `AlarmRowState` 列表的顺序过滤（因此没有第二个数据源、也没有第二个 ticker），结果交给 `AlarmsViewModel.onDismissUpcoming(id)`，即 `AlarmEngine.dismissUpcoming`（§11）。

### 列表行

经由 kit 的 `GroupedRow` 实现的标准双行 M3 `ListItem`：格式化时间旁以 `onSurfaceVariant` 显示标签，摘要为 `重复 · 下次触发 · 跳过下次`，外加一个 `Switch`。**已禁用**的闹钟设为 `dimmed`——kit 针对“存在但关闭”的方案，会把文字淡化为 M3 禁用态强调度而开关保持完全不透明。**下一个**闹钟仅在其下次触发子句上使用 `colorScheme.primary`，别无其他：践行 `PLAN.md` §8 的“Expressive ≠ 又大又粗”，强调靠颜色而非多加一行或放大字号。

列表是置于 `CollapsingScaffold(scrollable = false)` 内的 `LazyColumn`，这正是该参数存在的场景；FAB 放在 kit 新增的 `floatingActionButton` 槽位（floret-kit 0.6.0）。FAB 与列表底部 `contentPadding` 都避让 `LocalLivePillInset`，因为胶囊在底部居中而 FAB 在底部末尾。

### 按一天中的时间排序，而非按下次触发排序

`AlarmEngine.upcoming()` 按下次触发排序，因为它的职责是“哪个闹钟最早注册”。但那是列表的错误顺序：07:00 和 22:00 两个闹钟会在 **07:00 互换位置**，直接在用户拇指底下重排。因此 `AlarmListRows.from` 按 `time.minutesOfDay` 再按 id 重排，这恰好也是 `AlarmDao.observeAll` 的发射顺序，所以界面顺序只是重申存储顺序而非另造新规。已禁用闹钟留在原位：它已经变暗了，沉底只会重复表达同一件事，还会移动用户没动过的行。

### 下次触发文案

`NextFireFormat.labelFor(nextFire, now)` 返回数据而非字符串（`NotScheduled`、`Imminent`、`InMinutes`、`InHoursMinutes`、`InDaysHours`），文案放在 `strings.xml`，沿用 `RingUiState` 先例。整单位统一**向上**取整，与 `ClockFormat.countdown` 方向一致：“in 9h 12m”必须意味着*至少*九小时十一分多，距离触发 61 秒的闹钟不能显示“in 1m”（它更接近两分钟）。引入 `InDaysHours` 是因为每周闹钟可能远在六天之后。

刷新节奏为 30 秒（`AlarmsDefaults.NextFireTick`）：读数单位是一分钟，半个单位足以限制显示误差，而实时胶囊需要的一秒节奏会把每个闹钟重解析六十遍，只为更新一个一分钟才变一次的数字。“正在响铃”不会等 tick：它随 `alarm_states` 写入立刻重发。

### 每个覆写项都是选择器，且首项为“应用默认”

逐闹钟设置是可空覆写项（§4），因此存储值是**三态的**：缺失，或恰好选了 `false` / `0`。`Switch` 无法表达“我未作选择”：拨一下就会把“跟随默认”静默变成“明确开启”，且无法退回。因此全部五个覆写项（振动、渐强音量、贪睡时长、贪睡次数上限、关闭挑战）都使用 kit 的 `OptionPicker`，其第一行为“应用默认（开）”并标明当前默认值究竟是什么。所有可选项都落在 `ClockPrefs` 的限幅范围内，选中后绝不会被下次读取钳位掉；且 `snoozeLimit == 0` 标为“禁止贪睡”，绝不标为“无限”（§11“0 表示无限是个陷阱”）。

每行摘要展示当前生效值，并在继承时加前缀，不用点开就能看清继承关系。没有三态 hack，也没有需要用户自己去发现的“重置此闹钟”按钮。

### 铃声选择器

基于 `FullScreenPicker(scrollable = false)` 定制，而非 `OptionPicker`，因为设备铃声列表可能有数百行。`RingtonePicker.optionsFor` 是纯函数，按 URI 去重后产出四类行：

1. **应用默认**，摘要标明当前解析到的铃声，若应用默认本身为 null 则显示“设备默认闹钟铃声”；
2. **静音**：`Ringtones.SILENT_URI`，即 `betterclock://silent`。`null` 已经用来表示*继承*，所以静音需要自己的值，私有 scheme 不会与任何 ContentProvider URI 冲突。它解析为空音源列表，进而触发强制振动（§11）；标签为“静音”、摘要为“仅振动”，不说假话；
3. **设备未列出的当前闹钟铃声**：SAF 选取的文件，或其他应用写入的 URI。没有这一行，用户自己的选择在打开的选择器里就会隐身而无法勾选；
4. 来自 `RingtoneCatalog.alarmTones()` 的声音：APK 内置铃声排在最前（`BundledTones`，目前仅有“Timer expired”），随后是按标题排序的设备闹钟铃声。若列出的全都是内置铃声，则显示“此设备没有闹钟铃声”。

“从文件中选择……”是**操作**行而非选项，让纯列表继续保持为可选状态的集合。选取的文档会通过 `RingtoneCatalog.persistPickedDocument` 持久化读取授权；若失败，URI **依然会保存**（回退链保护响铃），且该行如实提示“BetterClock 之后可能失去对此文件的访问权限”。目录此刻无法打开的已存铃声同样**只上报、绝不改写**：“此刻不可读”与“永久丢失”无法区分，未挂载的存储卡会重新挂载，静默丢弃用户的选择反而是更糟的故障。

试听经由 `RingtonePreviewer`（双方法接缝），使用与响铃服务相同的 `USAGE_ALARM` 属性，保证试听听起来就和闹钟响起时一样。全局只有一个试听器，因此开始新试听会停掉上一首；选中选项、关闭选择器和 `onCleared()` 都会停止它。刻意不申请音频焦点、不渐强：试听不是闹钟。

### 由其他应用播放的声音

“从音乐应用选择……”是第二条操作行。它在选择器上方打开 `MediaAppPickerScreen`，自带基于 `MediaLibrary` 接缝的 `MediaAppPickerViewModel`，因此三个宿主（闹钟编辑器、计时器编辑器、设置）除了通过 `onChoose` 接收 URI 外无需增加一行代码。该选择器列出导出了 Android 标准 `MediaBrowserService` 的应用（由清单中唯一一条 `<queries>` 条目提供可见性，无需任何权限），浏览所选应用的媒体库，并在根目录提供“从上次中断处继续播放”。

**存储是一条 URI，无 schema 变更。** `MediaSources` 将选择编码为 `betterclock://media?pkg=…&svc=…&app=…&id=…&title=…`，复用静音哨兵所在的私有 scheme。因此它能原封不动存进 `ringtone_uri`、默认声音偏好和备份里。外部交互入口仅接受 `content://` 与 `android.resource://`（`InteropLimits.RINGTONE_SCHEMES`），因此其他应用无法让 BetterClock 绑定它指定的任意服务。编辑器直接展示编码在 URI 中的标题，渲染时从不连接目标应用。

**响铃时刻。** `AudioSourcePolicy` 把 `MEDIA_APP` 放在常规默认项之前。`RingAudioPlayer.start` 不会等待出声：它异步发起尝试后立即返回，让响铃服务在此期间先行发布通知并启动振动。每次 `start` 与 `stop` 都会递增一个**代际（generation）**计数器，使仍在途中的工作（如 `prepare`、或迟迟才响应的应用）能发现自己已不再被需要。仅对当前活跃代际触发的 `onSilenced`，取代旧的布尔返回值成为启动强制振动的信号。

连接之前，`MediaRouteCheck` 会询问媒体音频此刻是否**听得到**。对方应用按媒体流而非闹钟流播放，因此既拿不到闹钟的勿扰豁免，也拿不到强制扬声器路由，而且无论能否听见，其会话都会报告“正在播放”。当勿扰模式不放行媒体，或媒体路由包含耳机或类型不明的外接设备时，`MediaRoutePolicy` 会拒绝之。经典蓝牙（A2DP）可能是音箱也可能是耳机，区分两者需要 `BLUETOOTH_CONNECT` 权限；LE Audio 音箱会报告自身类型因而放行。一旦被拒，立即改响常规回退链。

`MediaAppRing` 通过与选择器共享的唯一封装 `connectMediaBrowser` 建立连接。若目标应用已在播放，它会先暂停它，以确保此后的“正在播放”真正意味着本次请求被履行。接着调用 `playFromMediaId`（续播时调用 `play`）并等待 `STATE_PLAYING`。每一步等待都有上限（`MediaRingPolicy`：连接 5 秒、暂停 2 秒、起播 15 秒）。起播后看门狗每秒用两个时钟检查一次：已停止满 5 秒，或*未在播放*（含缓冲中）满 15 秒。任一触发，或路由检查转变为失败，都会停止媒体响铃并无渐强地切回常规回退链。

**这是 BetterClock 唯一调整系统流音量的地方。** 对方应用走媒体流，而用户可能把媒体音量调到了零。因此 `MediaAppRing` 会将渐强曲线步进写入 `STREAM_MUSIC`，目标值为闹钟流在自身量程中所占比例折算出的媒体音量（`MediaRingPolicy.mediaVolumeTarget`，至少为 1，启动时固定），且仅在刻度索引变化时写入。`MediaRingRegistry` 是进程级单例：在第一个媒体响铃启动时保存用户音量，在最后一个结束时恢复，避免同时通过音乐应用响铃的闹钟与计时器把对方抬高的音量存成“用户原音量”。它也仅在没有其他活跃响铃仍在使用某应用时才暂停它。不申请音频焦点，因为对方应用自己会申请。关闭时执行*暂停*而非停止，使对方的播放队列停留在闹钟介入时的位置。若响铃中途进程死亡，媒体音量会停留在渐强所处的位置。

这些行不支持试听。在设置页面里用闹钟音量试放其他应用的曲目太冒昧了，试听器会忽略此类 URI。

### 未来读者最容易“简化”掉的规则

**正在响铃的闹钟在被编辑、禁用或删除之前，必须先经由引擎关闭。**

`AlarmResolver` 的已禁用分支会清除 `ringingSince` 并由引擎落盘，但该路径自身并不会停止响铃服务。响铃服务与自动静音兜底都是全局单槽位（§11），仅由 `closeCycleLocked` 触及，而 `onAutoSilence` 一旦见到 `ringingSince` 为 null 就会提前返回。于是直接在本界面关掉或删除一个正在响铃的闹钟，会清掉它的状态却让它**一路响到 15 分钟唤醒锁超时，且兜底定时已被自己的守卫解除**。因此列表会在调用 `setEnabled(id, false)` 之前先执行

```kotlin
if (engine.ringSession()?.alarm?.id == alarmId) engine.dismiss(alarmId)
```

删除是引擎自己的动词（下文 `AlarmEngine.delete`），它自己能停掉响铃，但在列表和编辑器发起时会直接拒绝删除响铃中的闹钟。上述检查在引擎自身的 mutex 内读取存储，因此不会与它所询问的那次触发竞态，而且刻意是**有条件**的：无条件关闭会连带丢掉仅在*贪睡*中闹钟的待处理贪睡，对编辑标签而言显然不对。

自 #17 起，每当解析器关闭响铃，引擎的 `persist` 也会停止响铃服务并取消兜底定时（§11），因此禁用分支不再会任由闹钟继续响。但先关闭规则仍然保留：它负责*以关闭的方式*结束周期（禁用单次闹钟、清除贪睡通知），况且已删除的行根本不会抵达解析器。

### 即时生效

没有“保存”按钮、没有脏状态、没有放弃对话框：`PLAN.md` §11 将 Google Clock 定为交互参考，这正是它的模型。编辑器直接修改持久化行，每个控件立即落盘。标签在每次击键时经由一个可合并（conflating）的 `MutableStateFlow` 写入（按序写入首个值与最新值，绝不交错），`onCleared()` 会在 kit 的 `@ApplicationScope` 上重新发射最后一个值，保证输入半个词就退出编辑器也不会丢字。`reschedule()` 仅在可能改变触发时间的操作后调用（创建、删除、启停、改时间、改重复日、跳过下次），调声音设置不会产生任何 AlarmManager 开销；修改贪睡*时长*也不会移动已存为绝对时间点的待处理贪睡。

在 M3 就已构建但一直没有调用方的“跳过下次触发”，现在由编辑器提供，且仅面向**重复**闹钟。解析器对置位了跳过的单次闹钟的响应是禁用它，一个写着“跳过”却静默关掉闹钟的开关是在撒谎；想要关掉它，用户有启停开关。

### 删除与撤销

闹钟可通过向末尾方向滑动卡片、使用卡片的**删除**自定义无障碍操作（面向 TalkBack 与开关控制的同一动词，因为那里没有滑动），或从编辑器顶栏删除。三者均不事先二次确认。*响铃中*的卡片既不提供滑动也不提供该无障碍操作：点击它应当进入响铃屏，滑动绝不能成为绕过关闭挑战的捷径。引擎会在锁内复核（`delete(id, unlessRinging = true)`），因此就在闹钟刚响起、列表尚未赶上的瞬间松开的滑动不会删除任何东西，卡片会弹回原位。编辑器的删除也传同一个标志：既然取消了确认对话框，否则那里点一下就能做到滑动被禁止做的事，因此被拒绝的点击改为打开响铃屏，在那里处理闹钟。每次删除后列表都会弹出一条提示条（“已删除 07:00 的闹钟”，**撤销**），与 Google Clock 一致。v1 曾主张先弹窗确认，理由是误删要到 07:00 才会被发现。但对话框并不比提示条更防误删：两者都只能拦截当下意识到的手滑，而习惯性点过的确认框拦截率反而更低。撤销在不向每次有意删除收税的前提下提供了同样的保护，因此编辑器的确认对话框也一并去掉，以免两条删除路径有不同的安全网。

`AlarmEngine.delete(id)` 在引擎锁内完成全部工作：停掉响铃中闹钟的服务与自动静音兜底（§11 的全局槽位）、清除贪睡闹钟的通知、删除行（响铃状态级联删除）并重新解析槽位。它返回经 `AlarmDeletion.snapshot` 决定的 `DeletedAlarm`（该行及其响铃状态）；`AlarmEngine.restore` 则把它们**以原 ID** 放回（`alarms.id` 是 `AUTOINCREMENT`，不可能被新闹钟占走）并重新解析，从而重新注册到 AlarmManager。快照完整保留所有设置与当时的响铃状态，因此已贪睡的闹钟回来后仍是贪睡中、通知也在，`handled_occurrence` 水位线仍会阻止刚结束的触发响两遍。**响铃中**的闹钟是例外：删除它实质等同于关闭，因此恢复后呈关闭应有的状态（周期结束，单次闹钟被关掉），不会再次响起；响铃中的临时闹钟因关闭本就会被删掉，根本不提供撤销。删除期间已过期的贪睡在恢复时由解析器关闭，不再发通知。触发前刚删、触发后刚恢复的闹钟会立刻响起，因为该触发仍在宽限窗口内：撤销的意思是“仿佛从未删过”，而那个闹钟本就会响。

待撤销删除记录保存在单例 `AlarmUndo` 中，而非任一 ViewModel。闹钟一旦删除，编辑器立刻被弹出，其 ViewModel 在任何人来得及点提示条前就会被销毁；下方的列表从单例读取该记录并显示提示条（`UndoChipBand`）。提示条被操作或超时、被更新的删除取代，或未作回应便离开该界面（切去其他标签页、进设置、关闭应用）时都会清空：扣住不发、以后再弹的撤销会把很久之前的快照在毫无上下文的情况下恢复出来，甚至可能覆盖期间导入的备份。旋转屏幕是唯一例外，会重新显示提示条。如果删除发生时列表不在屏幕上（刚在编辑器点完删除就按 Home），超过 30 秒再回到列表时会直接丢弃不显示。两个列表共享 `UndoSlot` 实现。它只存在内存中，进程死亡也会丢失。

滑动是手写的（`ui/common/SwipeToDelete`），而非 M3 的 `SwipeToDismissBox`，因为各标签页是 `HorizontalPager` 的页面，而后者会吞掉两个方向的水平拖拽——哪怕那个方向根本没有锚点。这里只认领从起始侧向末尾侧的拖拽，反方向不消费，因此划过卡片依然能切换标签页。从起始侧向末尾侧同时也是 pager 的“上一页”方向，而在首个标签页“闹钟”上向左滑本就无处可去，因此两个手势绝不会争抢同一次拖拽。

---

## 14. 计时器

动任何与计时器相关的代码前先读本节。`AlarmEngine` 与 `TimerEngine` 是**对等**的：互不驱动，唯一共享的是一句只读查询（见下文）。

### 形态

`TimerEngine` 是 §11 闹钟引擎在计时器侧的对应物：纯 Kotlin，**永不包含任何 `android.*` 导入**，通过三条它不自行实现的接缝接触平台：`TimerScheduler`（单个 AlarmManager 槽位）、`TimerServiceHandle`（前台服务）和 `AlarmRingStatus`（只读：“是否有闹钟正在响铃”）。它拥有纯策略要求的每一次写入，每个公开入口都串行化在同一个不可重入的 `Mutex` 上，因为调用来自彼此毫无了解的线程：`Dispatchers.Default` 上的广播、服务自身的收集器、ViewModel、`ClockulaApp` 的启动巡检。

它**不由 Flow 驱动**，原因与闹钟引擎相同：解析会写状态，若在每次仓储发射时重同步就会被自己的写入再次触发。`resync()` 均由外部显式调用。

引擎拥有全部**生命周期**动词（`start`、`pause`、`reset`、`addTime`、`delete`、M9 的 `dismissAllExpired`/`dismissExpired`，以及 `onExpiryDue`/`resync`/`onBootCompleted`），因为每个动词都可能移动槽位、服务或响铃会话，且全部都能从没有 ViewModel 的通知按钮抵达。刻意把 `delete` 放在引擎上而非“ViewModel + `resync`”路径上：删除一个*正在响铃*的对象却留下全局响铃槽位继续作响，这是 M5 已经撞见过的 Bug 类型；防止它再次发生最便宜的方式，就是让错误的调用无法被写出来。**配置**编辑（`rename`、`setDuration`、`setRingtoneUri`）留在 `TimerRepository` 上，由编辑器直接调用。

卡片角落的删除按钮不事先二次确认，列表提示条提供**撤销**。`TimerEngine.delete` 返回经 `TimerDeletion.snapshot` 决定的行，`TimerEngine.restore` 将其按原 ID 和原位置放回并重同步。运行中的计时器回来时仍带着自己的锚点，因此它离开期间照常计时，如果期间结束时间已过就会响铃，仿佛从未被删。已结束的计时器回来时已重置：删除它等于让它静音（即关闭），因此不会响第二遍（已结束的临时计时器不提供撤销）。待撤销行存在 `TimersViewModel` 状态中，因为删除与提示条都在列表上；编辑器内的删除仍保留确认对话框。

`TimerRepository` 刻意**不提供类似 `AlarmRepository` 的通用 `edit(id, transform)`**：计时器行带有三个衍生锚点，其一致性就是 §5 的全部；把 `(Timer) -> Timer` 交给调用方就可能破坏它们。除非计时器处于 `IDLE`，否则 `setDuration` 会被拒绝。

### 到期：一个槽位、两个触发器、一次幂等扫描

所有计时器共享**一个** AlarmManager 注册，保存最早的运行中截止时刻，且**不携带任何计时器 ID**。触发时执行 `TimerEngine.onExpiryDue()`：将快照已归零的*所有*计时器标为 `EXPIRED`，然后重新注册下一个最早的截止时刻。由此自然得出三条性质，每条都有测试：

- **迟到**的触发仍会把延迟期间到期的全部计时器标为过期；
- **提前**到达、或对应计时器已被用户停止的触发，扫描下来一无所获且不写入任何东西，因此触发器无需自己的宽限窗口或水位线：锚点*本身*就是水位线；
- 同一秒内到期的两个计时器在同一轮内处理完毕，毫无竞态。

基准使用 **`ELAPSED_REALTIME_WAKEUP`**，与领域层锚定的时钟形成镜像：**闹钟是 `RTC_WAKEUP`，计时器是 `ELAPSED_REALTIME_WAKEUP`。** 必须一一匹配：挂钟注册会在用户修改系统时间时漂移，使 `TIME_SET` 扭曲运行中计时器的到期时刻，而 §5 明确禁止这一点。使用此基准后，`TIME_SET` 完全无需重新注册；测试断言在系统时钟正反各跳三小时期间，槽位值与所有存储行原封不动。

先尝试 `setExactAndAllowWhileIdle`，失败则回退 `setAndAllowWhileIdle`。它**不**经过 `SchedulingPolicy`（后者的 `EXACT_ALARM_CLOCK` 分支调用 `setAlarmClock`），且**计时器绝不得填充 `getNextAlarmClock()`**，因为那个槽位绘制状态栏闹钟图标和锁屏行，只属于用户的下一个*闹钟*。迟到的计时器可以忍受，静音的不能，因此没有第三条分支。

*已知限制，如实记录而非粉饰：* 设备空闲时，`*AllowWhileIdle` 闹钟按应用受频率限制。BetterClock 持有 `USE_EXACT_ALARM` 可获豁免，但如果某台设备拒绝授予，连续多个短计时器可能会迟到。幂等扫描是第一重缓解；第二重是**服务在存活期间会 `delay` 到同一个截止时刻并调用同一个 `onExpiryDue()`**，因此两个触发器无需单独可靠。

两个 `delay` 时长都来自**引擎**（`TimerServiceState.expiresIn` 与 `silenceIn`），因此时序能在 JVM 测试中断言，服务只管执行 `delay(d)`。两者都以 `TimerRing.WAKE_FLOOR`（100 ms）为下界，避免舍入误差导致空转循环。

### 一个前台服务，恰好在有活跃计时器期间存活

`TimerService` 是单个 `systemExempted` 前台服务，同时涵盖倒计时与响铃两个阶段。其生命周期谓词就是实时状态胶囊的“活跃”（比“运行中”更宽）：只要有任何计时器处于 `RUNNING`、`PAUSED` 或 `EXPIRED` 就保持运行，全部 `IDLE` 或清空时停止。把 `PAUSED` 纳入谓词的原因同 §12：暂停即撤销通知会让从通知栏点暂停的用户无从恢复，只能打开应用。整个应用只有一套“活跃”谓词。

只建一个服务，是因为在一个计时器运行期间另一个到期时不应需要第二个服务，而且响铃阶段所需的一切倒计时阶段都已经具备。

**倒计时阶段不持有唤醒锁。** 让一个 45 分钟的计时器一直拖着 CPU 不睡是耗电 Bug；唤醒设备是 AlarmManager 槽位的职责。只有*响铃*阶段持有一把带 15 分钟超时的唤醒锁，与 `AlarmRingService` 完全一致。

服务只是读数与控制面。保存时间靠的是存储锚点与 AlarmManager 槽位，两者在服务不在时依然健在。因此 `TimerServiceHandle.sync` 用 `runCatching` 包裹启停两步，服务自身不含任何策略，也没有除一个 `alreadyAlerted` 标志外的任何状态。它的触发 Flow 是 `combine(timers, alarmIsRinging, defaults)`，刻意**排除了**响铃会话锚点，使引擎自己写入锚点时不会重新触发导致它的收集器。

### 音频仲裁：闹钟胜出，计时器响铃延后而非丢失

BetterClock 绝不同时播放两条 `USAGE_ALARM` 音频流，而 §11 的响铃服务与自动静音兜底都是全局单槽位。因此，在闹钟响铃期间到期的计时器**仍会标记为 `EXPIRED`**（数据诚实，用户必须知道意面煮好了），通知也会如实显示，但它**不会打开音频**。一旦闹钟周期关闭，计时器即开始发声，且*不需要任何东西重新武装它*：决策是当前状态的纯函数，而非事件。

```
TimerRingPolicy.decide(expired, defaults, alarmIsRinging, soundingSince, now)
```

`alarmIsRinging` 经由一条只读接缝 `AlarmRingStatus` 传入，底层是 `AlarmStateRepository.states()`。因此计时器引擎绝不直接读取 `alarm_states`、绝不调用 `AlarmEngine`、也绝不触碰闹钟的响铃槽位或自动静音注册；测试会断言以上全部。测试只需塞给引擎一个布尔值，无需搭建闹钟状态。

反向情况免费且对称：闹钟在发声中的计时器上方触发时，布尔值翻转、Flow 重发、计时器音频立即停止。`AlarmEngine` 会*先*写入 `ringingSince` 再启动自身音频，因此翻转领先于出声。

### 任意多个计时器共用一个响铃会话与一个窗口

- **到期是一个集合。** 所有到期的计时器都标为 `EXPIRED`。
- **响铃只有一个。** 主体是按 §12 顺序排在首位的已到期计时器，播放的就是它的铃声。
- **停止只确认一个计时器。** 停止主体会重置*那一个*计时器；若还有其他已到期计时器，响铃会继续为下一个主体播放。每个计时器都是用户分别设下的任务，因为确认了一个就静默重置全部会毁掉“究竟哪几个结束了”的信息。两个计时器就要点两次，这是对的：**UI 里**依然没有“全部停止”，M9 也没有加按钮。不过 M9 确实新增了 `TimerEngine.dismissAllExpired()`，仅能由不带 data URI 的 `ACTION_DISMISS_TIMER` 抵达：前述规则针对的是响铃时拇指的点击（静默重置两者会丢掉“哪个结束了”），而其他应用明说“关闭所有已到期计时器”则已经表明它要放弃的正是那份信息。它的姊妹方法 `dismissExpired(id)` 响应 `betterclock://timer/{id}` deeplink，且**仅在该计时器读作 `EXPIRED` 时**才重置它，否则静默返回 `false`——因为对方引用了一个计时器就去关掉仍在运行的倒计时会毁掉一次测量。两者经由同一个私有重置函数，因此都遵循 `delete_after_use`（§17），且都持有引擎锁使到期槽位、服务与响铃会话同步移动。
- **一个会话对应一个窗口。** 窗口在音频*真正开始发声*时开启，在已到期集合清空时关闭。会话中途到期的第二个计时器会继承会话的剩余窗口，而非重开一个新窗口。这是保守方向，与 §11“重启不会给闹钟买一个新窗口”是同一条规则。锚点取音频*开启*的时刻而非到期时刻，避免前面一场漫长的闹钟响铃吃光计时器的整个窗口。
- **已失效的窗口不会静默下一个计时器。** 跑完的窗口属于用户选择任其停留在 `EXPIRED` 的那些计时器；*此后*归零的计时器是新事件，会开启属于自己的新会话。该决策落在扫描逻辑里，因为只有扫描知道有计时器刚刚到期：非空的到期集合会丢弃已失效的锚点，下一轮便会打开带有自身浮动提醒的新窗口。在仍*活跃*的窗口内到期的计时器则继续继承。

该窗口取自计时器自己的**“自动静音时长”**设置（`ClockDefaults.timerSilenceAfter`，设置 › 计时器，#17），默认十分钟：与闹钟相同的选项集合、同样的一小时“永不”，但值是独立的——耦合两者会让一个数字回答两个问题。`TimerRingPolicy` 从它已接收的 defaults 中读取它，因此修改在服务下一轮即生效。安静下来的会话会保持安静：自动静音时策略会把已存锚点拨回 `SilenceAfter.HARD_STOP` 之前，防止随后调大设置让它重新作响。服务的单次浮动提醒绑定在会话锚点（`Sound.openedAt`）而非窗口终点上，编辑设置移动终点并不会凭空造出新会话。与闹钟不同，计时器的**自动静音只停掉声音，让行保持 `EXPIRED`**。自动静音的闹钟是*漏响*闹钟，周期关闭；自动静音的计时器仍然结束了，用户回来时必须能看见它并给它加一分钟。自动静音判定先于抑制判定，因此盖在已超时窗口上的闹钟不可能白送给它一个新窗口。

计时器的渐强时长是 `ClockDefaults.timerVolumeRampSeconds`，除非用户在“设置 › 计时器”里另行选择（#22；此前是常量 `TimerRing.RAMP_SECONDS`），否则为 **0**。音量渐强是为了避免惊醒睡梦中的人；计时器是醒着的人设的，他们想*立刻*知道到了，对多数人来说轻柔起音反而是音量太小，因此默认保持平直。`VolumeRamp.levelAt(_, 0s)` 本就返回 `1f`，所以“参数化”只意味着给同一个播放器传一个不同的参数。

振动使用 `ClockDefaults.timerVibrate`，绝不使用闹钟的 `vibrate`：希望震醒床垫的闹钟与只想嘀嘀响的厨房计时器是两回事。在 #22 之前，计时器是否振动完全跟随闹钟默认值，因此为保证升级用户的体验不变，`SettingsPrefs.settleTimerVibrate` 会在启动时于独立协程（与各引擎巡检并发而非前置）把闹钟默认值一次性拷贝进新键，此后二者各自独立。在新键尚未落盘的那一瞬，它自身的默认值是 `true`（与闹钟默认值一致；升级后首次启动恰好在那瞬间响起的计时器可能振动一次）；拷贝失败会在下次启动时重试。因此全新安装默认开启计时器振动（同闹钟）：可靠区分全新安装与升级所需的机制远超该默认值的价值，而且开关点一下就能改。

会话中途重启的响铃（交接给第二个已到期计时器、闹钟放行后恢复、服务重建）会按窗口剩余时间算出的 `TimerRing.rampElapsed` 从会话当前进度续接渐强，而非再次从低语起步。静音且关振动依然不是彻底无声：`AudioSourcePolicy` 给静音返回空音源，播放器的 `onSilenced` 会无视振动开关强制启动振动器。

### 通知：一个渠道、一个 ID、仅提醒一次

主体按 §12 规则选定；其余折叠为一个计数。

| 主体读作 | 标题 | 正文 | 操作 |
|---|---|---|---|
| `RUNNING` | 标签，或“计时器” | **系统原生倒计时器（chronometer）** | 暂停 · +1 分钟 |
| `PAUSED` | 标签 | “已暂停 · 4:32” | 继续 · 重置 |
| `EXPIRED` | 标签 | “已结束” | 停止 · +1 分钟 |

有其他活跃计时器时附带“+2 个其他计时器”。最多两个操作，且与列表行在该模式下提供的*完全相同*，因此通知栏与列表行共享同一套词汇。这里刻意放弃了在通知栏里逐个控制非主体计时器的能力：它们点一下进应用就能看到，而替代方案（每个计时器一条的通知分组）会成倍增加 ID、请求码和进程被杀后的孤儿通知。

使用 `setUsesChronometer(true)` + `setChronometerCountDown(true)` + `setWhen(base)` 意味着由**系统**渲染跳动，因此服务只需在状态变更时发布一次通知，而非在 45 分钟里每秒发一次。基准取自 `timers.ends_at_wall_clock_millis`，这也是整个计时器路径中唯一的挂钟值，带来一个诚实后果：计时器运行期间用户修改系统时钟，会让该已存基准（及通知读数）指向错误时刻，而计时器本身毫不动摇。因此 `SystemEventReceiver` 的 `TIME_SET`/`TIMEZONE_CHANGED` 分支调用 `timerEngine.onSystemTimeOrZoneChanged()`：它不重调度任何东西，只根据单调锚点（§5）重锚 `ends_at_wall_clock_millis` 并用恢复真实的基准重发通知。缺乏挂钟结束时间的运行行（损坏行）会回退到静态读数，而非展示指向错误时刻的倒计时器。

一个渠道（`timers`，`IMPORTANCE_HIGH`，关闭声音和振动因为二者归服务所有）、一个 ID，且**整个响铃会话只有首次发布允许响亮提醒**。因此倒计时更新绝不会弹浮动通知或震动，到期恰好弹一次浮动通知，无需玩渠道花样，也不需要第二条通知。每次非提醒发布除了 `setOnlyAlertOnce(true)` 还会带上 `setSilent(true)`，因为 `setOnlyAlertOnce` 只管对*已在屏幕上的*通知的后续更新；在高重要性渠道上，倒计时的首次发布以及服务进前台用的占位通知否则都会弹出横幅。规则是纯函数（`TimerNotificationState.alertOnce`）；服务持有消费它的标志并按会话窗口限定作用域，因此在决策转为 `Silent` 或开启新窗口时都会重置它。

每个操作都是指向 `TimerActionReceiver` 的 `PendingIntent.getBroadcast`，形态同 `AlarmActionReceiver`：`goAsync()`、`@ApplicationScope`、调一次引擎、`finish()`。刻意**不用** `PendingIntent.getService`（后台启动前台服务可能被拒，广播不会）也不用 Activity（操作控件不应被迫打开应用）。除了计时器 ID 之外不携带任何数据——而且它还可能过期——因此**每个引擎动词都按其适用状态做守卫**，不匹配即静默空转，随后按真相重发通知。请求码沿用 `RingNotifications` 的 `base * 100_000 + (id % 100_000)` 步长，测试断言闹钟与计时器请求码的**并集**互不冲突，因为冲突正是某个 `PendingIntent` 静默吃掉另一个 extras 的途径。

点击通知打开**计时器标签页**，走最简洁诚实的深链：content intent 携带 `TimerIntents.ACTION_SHOW_TIMERS`，`MainActivity` 在 `onCreate` **和** `onNewIntent` 中将其读入同一个 `mutableStateOf`，`ClockulaShell` 通过重放 `ShellNavigation.onTabSelected`（即点击标签页产出的同一命令）消费它一次。`startDestination` 保持为**闹钟**：它是 `popUpTo` 锚点以及 M4 已断言返回策略的根，为了通知点击而改动它会改写该策略。（自 #2 起外壳改为重放 `ShellNavigation.onTabRequested`：执行标签页点击同样的弹出，但用跳转而非滑动切到起始页仍为闹钟的 pager；见 §12。）

M9 完善了这一表面并仅拓宽一步。`tabForAction` 仅新增**一个** action：`AlarmIntents.ACTION_SHOW_ALARMS`。平台自身的 `AlarmClock` 字符串从不到达 `MainActivity`（导出入口已将其翻译为内部 action），在这里映射它们只会留下像契约一样的死代码。又由于该契约有三种结果并非“选中某个标签页”，外壳的 Intent 参数从 `openTab: ClockulaDestination?` 扩展为由纯函数 `ShellNavigation.requestFor(action, alarmId, alarmIds)` 构建的 `openRequest: ShellRequest?`：

| `ShellRequest` | 外壳行为 |
|---|---|
| `OpenTab(destination)` | 与点击标签页相同的命令，不变 |
| `OpenAlarmEditor(id)` | 闹钟标签页命令，随后 `navigate(AlarmRoutes.editor(id))`：与 FAB 相同的两步，保持 M5 已断言的返回栈 |
| `ComposeTimer` | 计时器标签页命令，随后打开设置面板：列表非空时打开 `ModalBottomSheet`，列表为空时无需额外操作（设置面板本身就是空状态） |
| `ChooseAlarmToDismiss(ids)` | 闹钟标签页命令，随后弹出选择对话框（§13） |

启动 Intent 只读取**一次**：`onCreate` 仅在 `savedInstanceState` 为 null 时推导请求。`setIntent` 会保留原 Intent，若在每次配置变更时都重新推导就会重放*有状态*导航：旋转屏幕会把用户强行拽回编辑器、重新弹出计时器设置抽屉，或再问一遍他刚答完的关闭问题。真正的新 Intent 则经由 `onNewIntent` 抵达。每个 extra 都在 `runCatching` 内读取，原因同 `IntentExtrasReader`：`MainActivity` 是导出的，读取任何 extra 都会解包整个 `Bundle`，如果里面混入了本类加载器不存在的 Parcelable 就会在 `onCreate` 里崩掉，这种启动崩溃还会喂给 `CrashReporter.isCrashLoop`。action 本身从不触发解包，因此无法解包的 Intent 依然能选到对应标签页。

`requestFor` **降级而非抛异常**：缺失或非正数的闹钟 ID、或空的 ID 列表，都会回退到 `OpenTab(ALARMS)`，保证畸形到达 `MainActivity` 的 Intent 仍把用户放到合理之处。未知 action 返回 `null`，绝不被它的 extras 拯救。选择对话框的候选 ID 以 `rememberSaveable { LongArray }` 存于 `ClockulaShell` 中，因此提问途中旋转不会丢失；进程死亡则会丢失，这很合理，因为发起提问的 Intent 早已被消费。

### 进程死亡与重启

- **进程死亡**毫无损失。倒计时保存在 `ends_at_elapsed_realtime` 中，AlarmManager 注册独立于进程存活。`ClockulaApp.onCreate` 在闹钟引擎巡检之后调用 `timerEngine.onBootCompleted()`，执行扫描、重新注册与服务重同步。若服务自身被杀，到期广播会重新拉起它。
- **重启**走 §5 的 `RebootRepair`，且 M6 为它接上了一个会*响铃*的调用方：`TimerEngine.onBootCompleted()` 在自身锁内调用 `repairIfRebooted()` 再扫描，因此重启期间已过期的计时器会被修复为到期并**在设备开机后发声**。启动 ID 门控使同一启动内的第二次调用为空操作，所以两个引擎互不依赖调用顺序。
- **`MY_PACKAGE_REPLACED`** 会清空 AlarmManager，因此调用 `resync()`。

### 标签页

按存储顺序（`sortOrder` 再按 `id`）排列的 `LazyColumn`，恰好就是仓储发射的顺序，界面只重申顺序而非另立规则。**已到期的计时器不会跳到顶部**：会在拇指下瞬移的行比需要扫一眼找的行更糟，这是 M5 对闹钟给出的同一答案。选主体是胶囊和通知的事，列表不为之重排。

新建计时器包含数字键盘、一行预设芯片、读数和一个**开始**按钮。同一个面板在列表非空时承载于 `ModalBottomSheet` 中，在列表为空时*内联*呈现——它本身**就是**空状态，免得用户还要先看一眼“暂无计时器”卡片再把它关掉。这里刻意偏离了 M5 的“先创建再导航”：闹钟创建即生效，先创建很诚实；而计时器有自然的提交点，误点 FAB 造出一行纯属垃圾。依然没有哨兵 ID，因为面板根本不绑定任何行。

已输入数字和抽屉开关状态存在 **composable** 的 `rememberSaveable` 里而非 ViewModel 中，因此旋转*与*进程死亡后都能存活；纯对象 `TimerDurationEntry` 从保存的数字字符串推导而出，“开始”按钮受 ViewModel 重入标志保护。`TimerDurationEntry` 从右侧移入数字并按 `h*3600 + m*60 + s` 解析，**不对分钟或秒钟钳位到 59**，因此 `0:00:99` 就是 99 秒。这契合 Google Clock 的宽容行为，也是个测试一目了然的纯函数。超出 1 秒…24 小时时 `canStart` 为 false。

预设是 DataStore 中的**应用级**快捷启动时长（§6），并非某一行属性：一条 `timers` 行本身*就是*自己的预设，因为它会持久化且 `reset` 会让它回到配置时长。整套管理界面就是设置面板上的两个手势：当当前输入时长还不是预设时出现“保存”芯片，以及每个芯片自带的移除入口。键盘初始为空；没有默认计时器时长。（M2 曾建过 `default_timer_duration_millis` 偏好，M10 曾给它加过设置行，但从未有任何创建计时器的逻辑读过它，因此已移除。仍带该键的备份文件导入时会忽略它。）

计时器恰好只有**一项**逐行设置覆写——铃声，因为 `timers` 恰好只有一个可空设置列。振动与渐强取自 `ClockDefaults` 中计时器专用的 `timerVibrate` 和 `timerVolumeRampSeconds`（#22），而非闹钟默认项。选择器是 M5 移至 `ui/common/` 的同一套，因此该行白嫖了全部行为：“应用默认”标明解析结果、静音作为强制振动的显式哨兵、持久化授权失败仍保存 SAF 文件，以及不可读铃声**只上报、绝不改写**。

Expressive 组件包括：每张卡片顶部的 `LinearWavyProgressIndicator`（其**振幅即状态**：运行时保持默认波浪，暂停或结束时拉平）、使用 `positionOf(index, count)` 的 kit `GroupedSurface`、带按压加宽 `animateWidth` 的 `FilledTonalButton` 组合 `ButtonGroup`，以及用于到期卡片的 `tertiaryContainer`（这*正是*实时状态胶囊为到期计时器使用的 token，两个表面保持一致）。读数是 `headlineLarge`，设置面板的输入是 `displayMedium`，都是基础字阶角色，因为 `ui/theme/Type.kt` 注明大号读数字阶要等 M7 对着真正的秒表再敲定，而不在脚手架阶段瞎猜。

---

## 15. 秒表

动任何与秒表相关的代码前请先读本节。

### 形态

`StopwatchEngine` 是第三座引擎，与另外两座对等：纯 Kotlin，**永不包含任何 `android.*` 导入**（由构建规则强制），通过它不自行实现的**一条**接缝 `StopwatchServiceHandle` 接触平台。每个公开入口都串行化在同一个不可重入的 `Mutex` 上，因为调用来自彼此毫无了解的线程：通知按钮广播、服务自身的收集器、标签页的 ViewModel、外壳的胶囊、`ClockulaApp` 的启动巡检。

它刻意比 `TimerEngine` 小得多，因为秒表需要管辖的东西更少：**完全没有 AlarmManager 注册**（没有任何截止时刻）、**没有响铃**（没有任何东西到期）、**没有仲裁**（不发声），且只有一条记录而非 N 行。它确实有四个动词（`start`、`pause`、`lap`、`reset`）可从没有 ViewModel 的通知栏抵达，这正是它们落在引擎而非界面上的原因。`StopwatchRepository` 保持为存储面，且仅新增一个方法 `lapCount()`；引擎之上的任何代码（含 `ShellViewModel`，见 §12）不再直接调用它的生命周期动词。

与另外两座引擎一样，它不由 Flow 驱动：`resync()` 均由外部显式调用。

### 服务类型，以及为何不用 `systemExempted`

使用 `specialUse`，子类型为 `stopwatch`，并新增一项对应权限。原因见 §9。在本里程碑的所有决定里，这一项最值得细看：图省事的做法会让应用向平台谎称自己正在延续闹钟功能，而秒表并不是。

服务在运行处于 `RUNNING` **或** `PAUSED` 时存活，处于 `IDLE` 时停止。这恰好就是实时状态胶囊的谓词，也恰好就是 `StopwatchReadings.isActive`，因此通知栏、胶囊和标签页不可能对“是否存在秒表”产生分歧。纳入 `PAUSED` 是为了确保在通知栏点暂停的用户在那里仍有“继续”可用。

有一个已接受的后果：重启后修复会把运行中的秒表置为暂停，因此服务会以一条没人要求的“已暂停”通知重新拉起。这是诚实的（秒表*确实*暂停了，计次也完好无损），而且它自带的“重置”按钮一点即清。自动重置则会毁掉用户记录的计次，那更糟。

### 计时器基准是实时推导的，绝不落库

运行中通知使用**系统原生正计时器（chronometer）**：`setUsesChronometer(true)` + `setChronometerCountDown(false)` + `setWhen(base)`，由系统渲染跳动，使服务只需在状态变更时发布一次，而非每秒发布六十次。基准值为 `wallClock.now() - elapsed`，在发布时刻现算且**绝不写入任何地方**。这样既让通知拿到了挂钟基准，又不违背 §5 的“`StopwatchRun` 完全不携带任何挂钟时间字段”（有测试直接断言落盘字节）。计时器的对应基准*是*存储列，因此时钟变更时需要重锚；秒表的基准只需重发一次通知，这正是 `onSystemTimeChanged()` 做的全部工作。

因此通知栏读数精确到整秒。而*已暂停*的正文是静止的，所以展示完整的 `StopwatchFormat.precise` 值——既然稳定了，精确度正是停下来的意义。通知使用独立渠道 `stopwatch`，级别 `IMPORTANCE_LOW`，关闭声音与振动：这里没有任何需要弹浮动通知的事，因为没有任何东西会结束。因此整条路径中不存在仅提醒一次规则、不存在 `alreadyAlerted` 标志，也不存在会话窗口。通知 ID 为 1_003；操作是指向 `StopwatchActionReceiver` 的广播且**完全不带 extras**，因为秒表只有一个。

### 读数精确到百分之一秒，且拆为两个字符串

`StopwatchFormat.readout` 返回 `StopwatchReadout(major, hundredths)` 而非单个字符串：标签页以主视觉字阶绘制 `major`，以小两档的字阶和 `onSurfaceVariant` 颜色按基线对齐绘制 `hundredths`。若百分位和秒数一样大，变化最快的字符反而最抢眼，会把视线从真正重要的数字上拽走。

`major` **直接调用** `ClockFormat.elapsed` 而非重写，保证秒表、实时胶囊与计时器行对时长读法永不分歧，同时也继承而非重述“截断、绝不四舍五入”的规则。`hundredths` 为 `(millis % 1000) / 10`，按 `Locale.ROOT` 补零，理由同字宽对齐。截断、绝不四舍五入：秒表绝不能读在现实前面。取百分位而非十分位（手按计时太粗）也非毫秒（60 Hz 下三位数字纯属噪音）。

### `StopwatchReadings`：一个读数，三个调用方

`StopwatchReadings.of(run, elapsedRealtime)` 是唯一的纯读数函数，`LivePillSelector`、`StopwatchNotificationPolicy` 和 `StopwatchRows` 全部调用它。这是与 M6 抽取 `TimerReadings` 相同的重构，原因也相同：复制三份“它此刻读作什么”正是三个表面开始打架的源头。`LivePillSelectorTest` **未作修改即通过**，证明抽取未改变行为。它的两条规则已在 §5 阐明：模式取自快照，数值以最后计次累计值为下界。

### 最快与最慢

在 `LapStats` 中敲定，因为路线图留下了空白：

- **记录计次少于三条 ⇒ 不做任何强调**（`LapStats.MIN_LAPS`，作为常量断言，防止无意改动）。只有一条时无可比较；有两条时“最快”和“最慢”会标满每一行，相当于把同一件事说两遍。
- **平局取序号最小者。** “最先达成”是站得住脚且确定性的解读。
- **若最快与最慢分段相等，则两者皆不存在。** 每一圈一模一样算不上存在最快和最慢。
- **进行中计次绝不强调**，也不进入 `LapStats` 的输入：它还没跑完，不可能是最快的。因此同一条计次绝不可能既是“最快”又是“最慢”，这一性质直接源于规则而无需额外守卫。

最快使用 `colorScheme.primary`，最慢使用 `colorScheme.tertiary`，都是配色方案 token。刻意不使用 `error`，因为慢一圈不是失败。颜色也不是唯一通道：每行都带 content description 念出它是哪一档，因为屏幕阅读器听不见的区分不算区分。

### 标签页

固定的读数与控制区位于计次列表**上方**，确保滚动长列表时“计次”按钮不会跑出视野；列表按**最新在前**排列，即 Google Clock 的顺序（`PLAN.md` §11）。计次行是三列表格（序号 · 分段 · 累计），因此采用定制 `Row` 而非 `GroupedRow`：`ListItem` 只有一个尾部槽位，而表格需要两个数字列。

第一行是**进行中计次**：序号 `laps.size + 1`，累计值为当前读数，分段为 `elapsed - lastLapCumulative`（下界钳位在零）。这正是 `stopwatch_last_lap_cumulative_millis` 自 M2 存在至今却一直无调用方的用处。它**仅在已记录至少一条计次后**出现：一条都没有时，其分段*与*累计都等于主数字，页面会把同一个数字印三遍。暂停时它也继续显示且保持静止，因为用户确实停在了这一圈中途。

按钮词汇为 **开始 · 暂停/计次 · 继续/重置**。空闲秒表只显示一个按钮：无东西可计时的“计次”和无东西可清空的“重置”都是死控件。运行时不提供“重置”：用户先暂停，同样对齐 Google Clock。胶囊上的“停止”依然可在任意状态下重置，这是 M4 的契约且未变。“停止”一词刻意不出现在本标签页上：在 BetterClock 里“停止”已经意味着“重置”，在这里搞一个表示“暂停”的“停止”会成为全应用动词里唯一的不一致。

刷新节奏为 `StopwatchDefaults.ReadoutTick`（16 ms，约 60 Hz，即屏幕自身刷新率），且**仅在存储状态为 RUNNING 时**订阅 ticker。因此暂停或空闲的秒表零开销；Flow 经过 `distinctUntilChanged`，吸收了“记录声称运行但读数未动”那一种情形。节奏是注入的 `Ticker` 参数，绝不是调用点上的 `delay`。

`StopwatchLaps.MAX = 999`。达到上限后“计次”按钮禁用（description 标为“已达计次上限”），`StopwatchEngine.lap()` 返回 null。挂在一个可长按按钮背后的无界表，是用户既看不见又只能靠重置清除的存储泄漏；同时 999 把序号列宽度锁在三位数，既是布局事实也是上限。守卫在引擎锁内完成，读取 `lapCount()`。

这里刻意没有 `MaterialShapes` 变形，也没有波浪进度条。秒表没有进度（没有任何东西可作为分母），装饰性的弧线不过是精确到小数点后两位的谎言。

### 排版规范：在此为全应用敲定

`ui/theme/Type.kt` 从 M0 起就以书面承诺记录了这一点，M7 用两件事将它敲定。

`ClockulaTypography` 为 M3 默认字阶的 display、headline 和 title 角色启用**等宽数字（tabular figures）**（`fontFeatureSettings = "tnum"`）。这是应用级的那一半：每个既有读数（`TimerRow` 的 `headlineLarge`、`TimerSetupPanel` 的 `displayMedium`、实时胶囊的 `titleMedium`）在数字变化时不再左右抖动，且**无需修改任何调用点**。body 和 label 角色保留比例数字，因为正文不是数字列。

`ClockulaReadoutDefaults` 按 M3 `*Defaults` 形态命名了读数所需的三个角色（基于 `MaterialTheme.typography` 的 composable getter，主题变更仍可正常流动）：`Hero`（`displayLarge`，`FontWeight.Medium`）、`HeroFraction`（`headlineMedium`，约为主数字一半大）和 `Figure`（启用等宽数字的 `bodyLarge`，用于表格行内的数字——唯一一处 body 字阶本身*就是*数字列的地方）。不引入新字体，不使用 M3 字阶以外的字号，字重不超过 Medium：`PLAN.md` §8 的“Expressive ≠ 又大又粗”最该约束的，正是这个最容易破戒的界面。一条构建规则把 `fontFeatureSettings` 限制在 `ui/theme/` 内，使其只配置一次。

---

## 16. 世界时钟

动任何与时区相关的代码前请先读本节。

### 没有引擎，也不应该有引擎

`AlarmEngine`、`TimerEngine` 和 `StopwatchEngine` 之所以存在，是因为各自都拥有必须随存储状态移动的平台注册：AlarmManager 槽位、前台服务、响铃会话。**世界时钟一无所有。** 它不调度、不唤醒、不响铃、也不发通知，因此第四座引擎只会是三条空接缝和一把守护空气的 `Mutex`。

所以 M8 的形态正是 §13/§14 为*界面*描述的形态：纯状态构建器（`WorldClockRows`）、将其余部分（仓储、偏好、目录、时钟与 ticker）组合进来的 `Source`，以及直接调用仓储和 `SettingsPrefs` 的 ViewModel。标签页的每个动词（`add`、`remove`、`reorder`、`setHomeZone`）都是一次单纯写入，事后无需驱动任何系统组件。

### ICU 接缝，以及 tzdata 中纯洁的那一半

设备 tzdata 提供两样不同的东西，它们分属边界两侧。

**ID** 来自 `java.time.ZoneId.getAvailableZoneIds()`：纯 JVM，无需假实现即可在单元测试中断言。它们通过既有 `ZoneProvider` 接缝的 `available(): Set<String>` 提供，因为在调用点静态调用 `getAvailableZoneIds()` 与 `PLAN.md` §5 禁止的 `now()` 属于同一类隐式环境读取，而且测试需要塞入一个精简集合。

**名称**（代表城市、国家与长时区名）来自 `android.icu`，它不存在于 JVM 测试 classpath 上。它们放到 `data/zones/` 的 **`ZoneNames`** 后面，形态与 `RingtoneCatalog` 如出一辙。每个方法都是**全函数且绝不抛异常**：某台奇葩 OEM 固件上的 ICU 最多只能让副标题降级，绝不能炸掉标签页，因此 `IcuZoneNames` 把每个方法体都包在 `runCatching` 里，并把空白结果读作无结果。构建规则将其钉死：`android.icu` 只能出现在 `data/zones/` 下。

`ZoneDirectory` 是连接两者的 `@Singleton`。它运行在 `@IoDispatcher`（§7）上，在单个 `Mutex` 下按 **locale tag** 缓存目录，且**懒加载**：标签页通过 `entryFor` 仅解析已存时钟对应的条目，只有选择器才会调用 `entries()`。这些条目也在此按同一 locale tag 记忆化，因此应用级语言切换会重新解析城市名；若在接缝之上另做缓存，就会出现 ICU 时区名切了新语言、城市行却还停在旧语言的尴尬。长时区名按 `(locale, zoneId, DST 阶段)` 记忆化，因此每次 tick 只需一次 map 查找，且跨过夏令时切换仍开着的标签页会在下一 tick 自动换上“夏令时”，无需重启进程。两份缓存都支持**批量**查询（`entriesFor`、`displayNamesOf`），让一次 tick 只花两次线程分发而非每行两次。

### 目录：规范的区域制 ID，外加 UTC

`ZoneCatalog.pickableIds` 保留一个 ID，当且仅当其首段是十个 IANA 大区之一**且**它本身就是规范 ID。第一条过滤掉 `Etc/GMT+5`、`US/Pacific`、`SystemV/AST4` 和 `EST5EDT`——它们不是城市 ID，选了“GMT+5”的用户其实是选了个半年后就会错的固定偏移。第二条过滤掉 `backward` 别名，使选择器提供 **Asia/Kolkata** 而不同时列出 Asia/Calcutta，且判断直接借用 tzdata 经 ICU 暴露的规范化结果，不维护一张早晚会腐烂的私有映射表——这践行了 `PLAN.md` §0 的第二条承诺。别名仅在其规范 ID 本身确实可用时才被剔除：ICU（`com.android.i18n`）和 tzdata（`com.android.tzdata`）是各自独立更新的 APEX 模块，一台 tzdata 仍写着 `Europe/Kiev` 而 ICU 已改叫 `Europe/Kyiv` 的设备，绝不能因此一个乌克兰时区都选不到。

**`UTC` 是唯一按名特赦的例外**：两条规则它都不满足，但一个不能显示 UTC 的时钟应用缺少了所有旅行者与日志文件共享的唯一时区。仅在设备确实认识它时才保留；绝不凭空造出。

搜索是**折叠文本上的词前缀匹配**，而非子串匹配：NFD 分解、剥离组合记号、按 `Locale.ROOT` 转小写、按非字母数字切词。因此“São Paulo”折叠为“sao paulo”，“york”、“new yor”和“yor new”都能找到 New York，“germany”能通过国家找到 Berlin，而 **“erl”找不到 Berlin**——三个字母的查询不该喷出四十条毫不相关的结果。过滤后保留目录原有顺序而不做相关性打分，因为目录已按城市排好字母序，人人可预期的字母表胜过无人能懂的相关分。

自 M9 起，折叠逻辑本身迁至 `domain/text/TextFolding`，`ZoneSearch` 委托给它：`ALARM_SEARCH_MODE_LABEL` 必须以相同方式折叠，复制第二份 NFD 折叠转小写正是“café”在一处搜得到、另一处搜不到的开端。*匹配*策略仍刻意保持不同（选择器用词前缀，标签搜索用子串，§17）。`ZoneSearchTest` 未作修改即通过，证明抽取未改变行为。

### 时差与跨日按当下时刻计算

`ZoneComparisons.compare(home, other, at)` 读取**两个**时区在 `at` 时刻的偏移并相减。不存储、不缓存，也不用所谓“标准偏移”做算术：

```
offsetMinutes  = other.offset(at) − home.offset(at)，以分钟计
dayDifference  = DAYS.between(home 本地日期, other 本地日期)
```

这正是 `AlarmOccurrences` 为闹钟采用的纪律（§11）：让 `java.time` 回答夏令时转换。柏林↔悉尼一月相差**十**小时，七月相差**八**小时，用标准偏移相减两次都会错。跨日信息取自两个本地*日期*而非时差：柏林与檀香山相差十一小时，仍可能落在同一日历日。

标签沿用 `NextFireFormat` 先例，返回**数据而非字符串**：`OffsetLabel.Same | Ahead(h, m) | Behind(h, m)` 与 `DayLabel.YESTERDAY | TODAY | TOMORROW`。文案放在 `strings.xml` 中，`h`/`m` 为非负绝对值，正负号由变体承载，因此加德满都是 `Ahead(4, 45)`，无需译者去解释带符号的 285。`dayLabelFor` 将差值钳位在 ±1 以保持全函数；极端两时区的实际跨度为 26 小时，±1 本就是 tzdata 能抵达的全部结果。

### 主时区（Home）

`HomeZone.resolve(stored, deviceZone)` 就是全部规则：设备仍认识已存时区时用它，否则用设备自身时区。它是单个纯函数，让回退成为显式测试对象而非隐含假设；且 `ClockPrefs.homeZoneId` 已在双向经 `Zones` 归一化（§6），因此被 tzdata 后来删掉的时区在抵达 `resolve` 之前就已经读作缺失。

由此产生的后果都是刻意的。**不做任何预置数据**：全新安装在表盘上显示设备时区、列表为空，且表盘本身不是存储行。**主时区就在本标签页通过顶栏操作设置**，因为用户够不着的偏好不算支持；M10 可再次暴露它。**主时区也可以作为普通行添加**，对此不加阻拦：`add` 对 `zone_id` 幂等，该行会简单显示“与主时区时间相同”。

### 自动本地时钟（#24）

Google Clock 的“自动主时钟”会在你旅行时加上主时区行，因为它的主视觉是*当地*时间。BetterClock 的主视觉是主时区，因此出差时主时区本来就在屏幕上，丢失的反而是当地时钟。所以该功能被反过来设计：只要**存储了**主时区且设备时区在*此刻*处于不同的 UTC 偏移，标签页就会在表盘与已存城市之间显示一条临时本地时区行，标为“当地时间”，并像其他行一样对照主时区计算时差。

`LocalClock.zoneToShow` 就是全部规则，纯函数且有测试。与 Google 一致，比较的是此刻的偏移而非时区 ID：主时区为柏林、人在巴黎时什么也不显示；主时区为丹佛、人在菲尼克斯时仅在夏令时期间出现。如果某个已存城市已经处在设备当前偏移上，则会隐藏该临时行，因为那个城市已经在显示当地时间了。跟随设备的主时区永远不可能与设备不同，因此未存主时区时该规则恒返回 null，“设置 › 时钟”会在开关下方说明这一点而非隐藏开关。若设备按 UTC 偏移而非城市设置，它会上报类似 `Etc/GMT-9` 的 ID——其末段符号与实际相反——因此在任何用 ID 回退城市名之处（`ZoneCatalog.cityFallbackFor`）都会改以真实偏移（“GMT+9”）命名。

该行不落库。它是 `WorldClockUiState.Loaded.local`，由数据源每次 tick 时复用表盘使用的同一次 `zones.current()` 读取构建，因此 `TIMEZONE_CHANGED` 无需接收器即可在一 tick 内让它出现或消失（D2）。它位于 `ReorderableColumn` 之外，无移动或移除操作，使用保留 ID `WorldClockRows.LOCAL_ROW_ID`（`-1`；Room ID 从 1 起），且不计入 `WorldClocks.MAX`。开关为 `automatic_local_clock`，默认开启，随备份设置一起迁移。

### 表盘，以及为何它的变形是信息

`PLAN.md` §8 批准在模拟表盘上使用 `MaterialShapes` 变形，同时警告不要“到处乱洒”。M7 拒绝给秒表加变形时写下了这里必须回答的那句话：*秒表没有进度，装饰性的弧线不过是精确到小数点后两位的谎言。*

因此这里的变形**承载真实信息**。表盘外形是 `Morph(MaterialShapes.Circle, MaterialShapes.Sunny)`，其进度为 `DayNight.fractionAt(localTime)`：当地午夜时是一枚素圆，正午时化为太阳。“那里此刻是不是半夜”恰恰是世界时钟存在的原因，用形状而非第三行文字来回答它，正是 §8 所说“精致来自形状、色彩、留白与动效”的含义。

`DayNight` 是明示的约定而非星历表：05:00 以下为 0，线性过渡至 07:00 为 1，保持到 17:00，再线性回落至 19:00 为 0。它无需纬度、测试一目了然，应用也从不声称这是真实日出日落。

其余是围绕 `AnalogFace` 纯角度的常规 `Canvas` 绘制：十二个整点刻度（四个四分之一点更长）、时针与分针（开启秒数时再加秒针，见下文）、中心轴帽，全部使用配色方案 token。变形对象只构建一次，每帧通过可在 `DrawScope` 内调用的非 `@Composable` 函数 `toPath(Morph, Float, Path)` 重写复用的 `Path`。M8 最初以“印出数字时间的模拟表盘没人会去看”（D11）为由省掉了表盘下的数字时间。**这一决定已被推翻：** 现在表盘下方以应用 12/24 小时制格式用 `displaySmall` 显示主时区时间，因为大多数人打开这个标签页就是想看准确分钟，拨针表盘读起来慢。表盘则保留了数字无法承载的昼夜形态。既然时间已作为文字在屏幕上，表盘本身对 TalkBack 隐藏，而数字读数、“主时区”、城市与时区名合并为单个无障碍节点，保证时间只念一次。两者都不是 live region，因为那样只要开着标签页就会不停播报时间——那正是 M4 已经为实时胶囊拒绝的错误（§12）。

### 刷新节奏

**显示秒数**（设置 › 时钟，`world_clock_show_seconds`，默认关闭，#23）决定标签页多久唤醒一次。关闭时，表盘只有时针和分针，其下读数与每行只显示时和分，标签页**每分钟** tick 一次。开启时，读数与各行按同样的 12/24 小时制和 locale 格式加上秒（`HH:mm:ss` 或 locale 的 medium 时间），表盘增加秒针，标签页**每秒** tick 一次。秒针归属这个开关而非始终存在：每秒走一格的秒针正是迫使标签页每秒唤醒的原因，开关的意义就在于不让没要求的人白白买单。

两种节奏都使用 `Ticker.alignedTicks`（§12），周期取自 `WorldClockDefaults.tickFor(showSeconds)`，它与读数截断用的 `unitFor` 同源推导，使每次 tick 精准踩在挂钟边界上，而不是最多迟到一整个周期；自由奔跑的一秒 `delay` 可能会让秒针比设备时钟整整慢一秒。这取代了 M8 的 200 ms 自由 tick——当年它只靠把唤醒频率提高五倍才做到五分之一秒内的对齐。`HomeFaceState.time` 和 `WorldClockRowState.time` 均按同一单位截断，Flow 保持 `distinctUntilChanged`，现在只用于吸收偶尔的提前唤醒。该设置与已存列表及主时区一同读取，因此拨动开关会通过同一个 `flatMapLatest` 立刻切换节奏。

对于标签页开在屏幕上时到来的 `TIME_SET` 或 `TIMEZONE_CHANGED`（落地时网络切时区、分屏），等一分钟太久了。因此 `ClockChanges`（`AndroidClockChanges`，仅在标签页收集期间注册的接收器）负责重启 tick：这两条广播让状态立刻重读时钟与时区，重启后的 ticker 会对照新时钟测量下一次等待。该信号在 `flatMapLatest` *之外*与已存列表、主时区和设置组合，保证每次订阅只注册一次接收器，而非每次编辑列表都重注册。每次广播多花一次 `build`，无变化时由 `distinctUntilChanged` 丢弃。界面还在每次 resume 时向同一信号发送刷新：应用级语言切换会重建 Activity 却不重建 ViewModel，也没有广播通知，否则城市名要等到下一整分钟才会换语言。对齐 `delay` 本身有一个缺口：5 秒 `WhileSubscribed` 宽限期内若进入深度休眠，主 looper 时钟停摆会拉长等待；但标签页重新可见必然触发 resume，随即重读时钟。

即使开启秒数，提供给 TalkBack 的依然是精确到分钟的时间：行描述与主时区读数的语义都采用分钟格式化器，跳动文字移出语义树，免得聚焦中的节点每秒文本变动导致每秒重念一遍。

### 二十四座城市，以及屏幕阅读器够得着的重排

kit 的 `ReorderableColumn` 不是懒加载的且把行高固定在 64dp，因此列表需要上限：**`WorldClocks.MAX = 24`**，一天一小时，一眼能扫完。达到上限后 FAB 的 description 变为“最多添加 24 个城市”，列表下方也印出同一句话供明眼用户阅读，且 ViewModel 拒绝继续添加。（M3 的 `ExtendedFloatingActionButton` 没有 `enabled` 参数可供置灰，而只有屏幕阅读器听得到的拒绝，对其他用户就是颗死按钮。）这与 `StopwatchLaps.MAX = 999`（§15）同一形态：一个有理由的常量，作为常量断言防止无意改动。

仅靠拖拽重排是无障碍灾难。TalkBack 不能长按拖拽，键盘也不能，而 M4 在长按挑战加上无障碍 `onClick` 时就确立了原则：*TalkBack 无法完成的交互恰恰是需求禁止的“困住用户”。* 因此每行除了手柄和长按之外，还携带三个自定义无障碍操作（**上移**、**下移**、**移除**）。行还将子元素合并为一条 content description（将城市、时间与摘要合为一句话），而非让 TalkBack 按子节点顺序零碎念出三条文字；那里也是“你的设备上已无此时区”唯一会被念出的地方。前两个操作背后的算术是纯函数（`WorldClocks.moveUp`/`moveDown`）：已在边界或 ID 不存在时为空操作，输出恒为输入的排列，且未产生变化的移动不写库。

移除需要长按并经点名该城市的对话框确认，刻意**不提供撤销提示条**。这曾是 M5 与 M6 的共同取舍，闹钟与计时器列表后来改为了撤销（§13、§14）；移除城市依然先询问。待移除 ID 存在 `rememberSaveable` 中，确认途中旋转不丢问题。

设备 tzdata 不再认识的时区行展示**无时间、无时差、无日期**（`WorldClockRowState` 三者皆为 `null`，当且仅当 `known` 为 true 时非空），改显示“你的设备上已无此时区”。该行保留、绝不改写：§4 早已决定如此，为无人能解析的时区编造时间只会更糟。

---

## 17. 系统交互（System interop）

`android.provider.AlarmClock` 是设备上所有其他应用驱动时钟应用的契约：语音助手、自动化应用、手表伴侣、shell 脚本。M9 响应其**全部七个** action：`SET_ALARM`、`SET_TIMER`、`SHOW_ALARMS`、`SHOW_TIMERS`、`DISMISS_ALARM`、`SNOOZE_ALARM` 和 `DISMISS_TIMER`。动任何与 Intent 相关的代码前请先读本节。

### 形态：一个纯解析器、一个 Android 适配器、一个导出入口

```
   其他应用 / 语音助手
            │  android.intent.action.SET_ALARM + extras + 可选 data URI
            ▼
  interop/AlarmClockActivity            ← 导出、受权限保护、无窗口
            │  (1) IntentExtrasReader.read(intent)        Android → 普通 Map
            │  (2) AlarmClockRequests.parse(...)          纯函数，校验器
            │  (3) AlarmClockHandler.handle(request)      suspend, @ApplicationScope
            │  (4) InteropLaunch.intentFor(outcome)       纯函数，若有需要则决定打开什么
            ▼
       MainActivity (仅内部 action) → ShellNavigation.requestFor → 外壳
```

一切*做决定*的逻辑都是 `domain/interop/` 下的纯 Kotlin。Android 半边是两个不带任何策略的文件。`AlarmClockHandler` 是编排器，与三座引擎一样**永不包含任何 `android.*` 导入**。

**写入**绝不在外壳里发生，也绝不发生两次：入口先处理 Intent，再把一条幂等导航用的*内部* action 交给 `MainActivity`。正因如此，进程死亡后用原 Intent 重建 `MainActivity` 也不会重新执行一次 `SKIP_UI` 写入（若让 `MainActivity` 自己解析 `SET_ALARM` 就会出这事）。handler 在注入的 `@ApplicationScope` 上通过 `async` 启动，入口在 `lifecycleScope` 中 `await` 它，因此即使任务中途被划掉，写入仍能完成，而随后的 `startActivity` 仅在入口仍存活时执行。`await` 包在 `runCatching` 中：调用方的破损 Intent 绝不能在闹钟途中拖垮应用。

### 诚实建模的 `Bundle`

恶意输入不只是“越界整数”。它可能是本应是 `String` 处塞来 `Int`、非 `String` 的 `CharSequence`、含 `null` 的列表、存在但值为 null 的键。平台的类型化 getter 把这些全藏在默认值背后，区分不开“缺失”与“类型错误”，而这正是本里程碑要守住的区分。因此解析器的输入是 `IntentExtras`——基于 `Map<String, Any?>` 的值类，其四个访问器都是**全函数**：缺失*或*类型错误一律读回 `null`。适配器用一处有注释说明的 `@Suppress("DEPRECATION")` 调用 `Bundle.get`（唯一能完整保留异构值原始类型的 API），精确提取契约的十一个键，因此类型规则只有**一份**，且测试运行的就是那一份。`string()` 接受任意 `CharSequence`（其他应用传来的 `SpannableString` 是合法消息）；`int()` 只接受 `Int`（给 `EXTRA_HOUR` 传 `7L` 的调用方就是错的，替它猜正是闹钟被设到错误小时的根源）。

### 范围规则

`PLAN.md` §6 称 extras 应“校验并限幅”；M6 为计时器预设锁定了相反原则：“丢弃，绝不限幅”。两者说的其实是不同东西，M9 需要一条统一规则：

> **决定未来何时响铃的值越界时直接丢弃；修饰用户此刻正在执行的动作的值越界时予以限幅。**

| Extra | 范围 | 越界行为 |
|---|---|---|
| `EXTRA_HOUR` | 0..23 | **丢弃** ⇒ 规格不完整 ⇒ 打开编辑器 |
| `EXTRA_MINUTES` | 0..59 | **丢弃** ⇒ 不完整。缺失 ⇒ **0**（契约自身默认值） |
| `EXTRA_LENGTH` | 1..86 400 s | **丢弃** ⇒ 打开设置面板 |
| `EXTRA_DAYS` 条目 | Calendar 1..7 | 逐条**丢弃**，但见下文 |
| `EXTRA_RINGTONE` | 我们接受的 scheme | **丢弃** ⇒ 继承应用默认 |
| `EXTRA_ALARM_SNOOZE_DURATION` | 1..60 min | **限幅** |

限幅小时会把调用方要求设为 25:00 的闹钟启用并设到 23:00，在没人选过的时间响起。限幅贪睡则恰好相反：闹钟*此刻*正在响，用户要的是安静，拒绝一个 1 000 分钟的贪睡让它继续响，远不如给它 60 分钟。1..60 正是 `ClockPrefs` 自己的限幅，保证 Intent 能请求的贪睡永远在用户手动可选范围内。

`EXTRA_DAYS` 多一条规则，其实是同一条规则的另一面：条目逐个丢弃，但若调用方**传入了非空列表**且**无一幸存**，则规格视为不完整，打开编辑器让用户过目。算数的是*传了什么*而非解析出什么：`[0, 99]` 和 `["mon", "tue"]`（后者即 `putStringArrayListExtra` 的产物）是同一种错误，若把任一者当作“调用方要一个单次闹钟”，就会把重复闹钟变成启用的单次闹钟，导致下周漏响。只有**显式为空**的列表、缺失的键，或压根不是列表的值才是单次闹钟。`IntentExtras.listSize` 正是为此存在：`intList` 会按类型过滤，区分不开空列表与全是垃圾的列表，而这里两者绝不能同解。以 `IntArray` 传入的列表也算列表，因为不调用 `putIntegerArrayListExtra` 的调用方就会写 `putExtra(key, intArrayOf(...))`。

另有两处清洗器。`EXTRA_MESSAGE` 转为标签：trim、剥离一切低于空格的字符（单行 `ListItem` 里的换行是布局 Bug，`TEXT` 列里的 `\u0000` 更糟），并**截断**到 256 个字符。截断而非丢弃是因为半个标签仍能指代闹钟，半个小时不能。`EXTRA_RINGTONE` 仅在 trim 后长度不超过 2 048 字符、不含控制字符且以 `content://` 或 `android.resource://` 开头时被接受；`"silent"`（精确匹配，区分大小写）映射为强制振动的 `Ringtones.SILENT_URI`，使其他应用设置的静音闹钟仍是个闹钟。其余一切（`file://`、`http://`、裸路径）都读回 `null`（在 BetterClock 中即*继承*，恰是契约文档规定的回退）。这是丢弃而非拒绝：不可用的铃声绝不得阻止设置闹钟。

### 各 action 行为

| Action | 行为 |
|---|---|
| `SET_ALARM`，小时合法，`SKIP_UI` | 创建或复用闹钟，启用，设为临时；不打开窗口 |
| `SET_ALARM`，小时合法 | 同上，但不设为临时，然后打开闹钟标签页 |
| `SET_ALARM`，无合法小时 | 在 `nextWholeHour` 创建闹钟，带上所有*合法*的 extras，启用，绝非临时，然后打开**其编辑器**（§13） |
| `SET_TIMER`，时长合法 | 创建或复用计时器并**启动**（“该 action 总是启动计时器”），视情况打开或不打开计时器标签页 |
| `SET_TIMER`，无合法时长 | **不写入任何东西**；打开设置面板 |
| `SHOW_ALARMS` / `SHOW_TIMERS` | 打开对应标签页；不读取任何 extra |
| `DISMISS_ALARM` | 见下文 |
| `SNOOZE_ALARM` | 仅作用于正在响铃的闹钟，按限幅后分钟数贪睡；无响铃时不写入 |
| `DISMISS_TIMER` | 无 data URI 时关闭全部已到期计时器；有时仅关闭 `betterclock://timer/{id}` 指定的计时器。指向不存在计时器的 URI **什么也不关闭**并打开计时器标签页，因为打错的 ID 绝不能扩大成“全部关闭”（对临时计时器而言意味着全部删除，§14） |
| 其余或 null | `Unsupported`：不写入、不打开窗口，避免别人往导出 Activity 扔垃圾就免费抢占屏幕 |

**复用**（“相同的闹钟可以复用”）指时间、重复星期、标签、铃声和振动均与清洗后的请求相等。这是 extras 能设置的五个字段，因此用户手设的贪睡覆写不影响复用。平局取**小 ID**，沿用闹钟引擎优先级的同一规则。被复用的闹钟会被启用*并*清除任何待处理跳过，免得留着它静默吃掉刚请求的这次触发；且按契约括号注明，它绝不会被改为临时。带有指定日期或暂停的闹钟绝不视为相同：extras 表达不了这两者，复用它要么让调用方的闹钟在暂停期内保持安静，要么丢掉用户设好的假期，因此会改为新建闹钟。计时器仅在处于 **IDLE** 且时长与标签均相同时视为相同：重启别人正在跑的倒计时属于破坏性操作。

### `DISMISS_ALARM`：哪个闹钟，以及何时询问

| 来源 | 候选集合 |
|---|---|
| data URI `betterclock://alarm/{id}` | 该闹钟，无论启用与否 |
| `ALARM_SEARCH_MODE_NEXT` | 若有响铃中闹钟则取它，否则取下一个将触发的闹钟 |
| `ALARM_SEARCH_MODE_ALL` | 所有**已启用**闹钟 |
| `ALARM_SEARCH_MODE_TIME` | 一天中时间恰好等于该值的所有已启用闹钟 |
| `ALARM_SEARCH_MODE_LABEL` | 折叠后的标签**包含**折叠后短语的所有已启用闹钟 |
| 均未指定 | 所有**已启用**闹钟 |
| 参数不可用的搜索模式 | 空 |
| 指向不存在闹钟的 data URI | 空 |

三处刻意收窄，均因另一选项更糟。**存在但不可读的 data URI 不等于没有 URI**：它匹配为空，而非跌落到搜索模式（或在无模式时跌落到未指定搜索的*全部已启用闹钟*）。否则调用方点名一个闹钟却打错了 ID，就会误关并未点名的闹钟；在恰好只有一个已启用闹钟时甚至会静默完成，绕过两项以上的对话框。**时间只做精确匹配，绝不“最接近”**：契约虽说“most closely matched”，但无论距离多近，误关未点名的闹钟都是漏响。**`EXTRA_IS_PM` 仅在小时存在歧义时参考**：13..23 是 24 小时读法，压过相互矛盾的标志；12 + AM 为午夜，12 + PM 为正午；0..12 且标志*缺失*（契约称有歧义并要求询问的情形）时将**两种**读法都纳入候选，只有数据本身无法裁决时才把歧义抛给用户。标签搜索在折叠后采用子串匹配而非时区选择器的词前缀匹配，因为“my gym alarm”必须能找到“Morning gym”；**空白**短语匹配为空，防止通配针误关应用内所有闹钟。

何时询问：`ALL` 的语义就是“全部”，因此它会关闭所有匹配项而绝不询问；照字面执行契约的“show the results”反而会让该模式沦为废品。其他任何搜索命中**两项及以上**时返回 `ChooseAlarmToDismiss` 且不写入；命中一项时直接关闭；命中零项时打开闹钟标签页且不写入。“关闭”即 `AlarmEngine.dismissUpcoming`（§11），与对话框调用同一入口。

### `delete_after_use`

契约两次强调：非重复的 `SKIP_UI` 闹钟以及 `SKIP_UI` 计时器“应在关闭后移除”。没有它，每天早上说“六点半叫醒我”就会每天留下一条禁用的 06:30 垃圾行。该标志**仅**在 `SKIP_UI` 创建路径上置位（绝不在复用或畸形/编辑器路径置位），因此只有语音/自动化途径会产生临时行；它在两处被执行，均位于引擎内部且持有引擎锁（§11、§14）。`upcoming()` 仍保持只读：在临时闹钟上收集它绝不会删除任何东西。

有一个已接受的后果：用户编辑过语音助手创建的闹钟标签后，它依然是临时闹钟，响完仍会消失。这也是 Google Clock 的行为——该闹钟仍是“助手设下的那一个”；若改为任何编辑都清除标志，编辑器就得去认识一个它本无需接触的契约。

### Deeplink

BetterClock **接受** `betterclock://alarm/{id}` 和 `betterclock://timer/{id}`，解析严格：精确小写的 scheme 与 host、仅含数字的单段 path、正 `Long`、无 query、无 fragment，解析前先 trim（Intent 的 data 可能来自 shell 命令行）。其余一律读作 `null`，跌落回搜索模式而非猜测。v1 **不发布**任何 deeplink：发布需要 `VoiceInteractor.CompleteVoiceRequest` 流程，§10 已将其划出范围。从不受信任调用方读取 ID 是安全的：关闭闹钟可逆，调用方本就持有 `SET_ALARM`，且每个引擎动词都按适用状态做守卫。

### 下一闹钟发布，以及无 Toast

自 M3 起，`setAlarmClock` 就已画出状态栏闹钟图标和锁屏行；M9 修复了点击它们打开的目标（§11）。那个图标也是 `SKIP_UI` 写入时**不弹 Toast**（不同于 AOSP DeskClock）的原因：`SKIP_UI` 的本意是“跳过任何中间 UI”，语音助手会播报自己的确认，应用历经九个里程碑从未用过任何 Toast，而且格式化“已设定 7:00 的闹钟”还需要第二个非 composable 的 12/24 小时制格式化器——那正是 M8 花了一整期才消灭的东西。平台自带的回执比 Toast 更好，且零成本。

---

## 18. 就寝模式（Bedtime）

Issue #1：仿照 Google Clock 就寝标签页的可选勿扰模式，但不设第五个标签页。v1 的四个表面维持不变；就寝是一个嵌套目的地（`settings/bedtime`），可从设置中心的一行、自身提醒通知以及系统设置中的模式页进入。

### 为何使用 BetterClock 自己的模式

数字健康（Digital Wellbeing）的就寝模式不对第三方开放。`NotificationManagerService` 会拒绝除 `config_systemWellbeing` 所列包名外任何应用创建 `TYPE_BEDTIME` 的 `AutomaticZenRule`，第三方也无法触发数字健康的模式或读取其时间表。Android 提供给获授勿扰权限（`ACCESS_NOTIFICATION_POLICY`，在“特殊应用权限”下手动授予）的应用的，是它自己的自动勿扰规则：

- **Android 15 及以上**：一个*模式（mode）*，由 `AutomaticZenRule.Builder` 构建，类型为 `TYPE_SCHEDULE_TIME`，在“设置 › 模式”中以 BetterClock（“时钟”）名称和 `ic_bedtime` 图标展示，附带触发摘要（“23:00 至 07:00”）及界面提供的公开 `ZenDeviceEffects`：灰度、壁纸变暗、深色主题、隐藏息屏显示。隐藏效果（自动亮度、轻触/抬起唤醒、Doze、射频）会被 `ZenModeHelper` 在应用设置时丢弃，因此界面不予提供。允许手动触发，用户也能从系统设置或快捷设置开关该模式。
- **Android 10 至 14**（minSdk 29）：由接收 `ZenPolicy` 的七参数构造函数创建的普通定时勿扰规则。无类型、无屏幕效果：界面如实说明并隐藏效果开关。

规则需要归属一个 `ConditionProviderService` 或一个配置 Activity。BetterClock 把本就导出的 `MainActivity` 用作配置 Activity，不额外暴露新组件。系统设置打开它会带上显式组件、`NotificationManager.EXTRA_AUTOMATIC_RULE_ID` / `ConditionProviderService.EXTRA_RULE_ID` 中的规则 ID，且**不带 action**；于是 `MainActivity` 把携带任一 extra 的无 action Intent 转为提醒自己的 `ACTION_SHOW_BEDTIME`，外壳随后打开就寝界面（`ShellRequest.OpenBedtime`）。没有 `ConditionProviderService`：BetterClock 通过 `setAutomaticZenRuleState` 自行报告规则状态。

两个模式可以共存。同时使用数字健康就寝模式的 Pixel 用户会在“设置 › 模式”里看到两个模式；界面会提醒并建议只启用一个。

### 绝不抑制闹钟

规则的 `ZenPolicy` 精确只设两项：`allowAlarms(true)` 与 `allowMedia(true)`（让助眠声音继续播放），其余字段全部留空，因此来电、消息等遵循设备自身的勿扰默认值。BetterClock 的闹钟与计时器使用 `USAGE_ALARM` 播放，故豁免生效。仅当规则携带的字段变化时（时间、效果、总开关；提醒不算）才重写规则，且只要既有策略仍放行闹钟，重写就会复用它，使 Android 10 至 14 上用户在系统设置中调整的“允许谁打扰”得以保留（Android 15 会自行跨应用更新保留用户编辑）。唯一会被重写还原的修改，是屏蔽闹钟的那一项。自检页面（M10 的 `SelfCheck`）无论成因如何，仍会把“完全静音”报为问题。

### 引擎

`BedtimeEngine` 是位于三条接缝之后的纯 Kotlin，同其他引擎一样做 JVM 测试（`ArchitectureRulesTest` 约束其不含 `android.*` 导入）：

- `BedtimeScheduler`，**一个**属于它自己的 AlarmManager 槽位。其 `PendingIntent` 以独立 action 和请求码指向 `BedtimeReceiver`，武装或取消它绝不会替换或取消闹钟或计时器的注册。类型为 `RTC_WAKEUP`。只有结束模式的起床唤醒使用 allow-while-idle（`setExactAndAllowWhileIdle`，失败回退 `setAndAllowWhileIdle`），避免勿扰模式在 Doze 延迟下拖到上午好几个小时。一晚仅此一次，完全在计时器到期槽位也共享的应用级 allow-while-idle 配额内（闹钟本身使用不受配额限制的 `setAlarmClock`）。就寝开始、提醒与重试使用 `setExact`（无精确闹钟权限时为十分钟 `setWindow`），绝不消耗该配额；深度 Doze 下它们等待维护窗口，只会推迟一部无人正在使用的手机进入就寝。绝不使用 `setAlarmClock`：那个槽位属于状态栏的下一个*闹钟*。
- `BedtimeMode`，即该规则。每个调用都受守卫保护，无权限时为空操作。
- `BedtimeNotifier`，即提醒通知，使用独立渠道 `bedtime_reminder`。

每个入口都是围绕 `BedtimeSchedule` 计算的“时间表此刻处于何处”执行一次幂等巡检：每晚窗口从选定夜晚的就寝时刻（按傍晚命名，因此凌晨 06:00 前的就寝落到下一日历日：“周四晚”的 00:30 是周五凌晨，而白班倒休者的 08:00 仍留在所选当天）延伸到其后的首个起床时刻（更早的起床时刻算作次日早晨，按本地时间判定，免得夏令时拨快缺口里的就寝把同一晚的起床推迟一天；两者相等则根本不构成窗口，因为每晚一整天等于永不结束的勿扰，界面会提示这一点），同闹钟一样从本地时间与时区解析，因此夏令时之夜的时长就是挂钟显示的长度。槽位武装在“当前窗口结束、下一窗口提醒、下一窗口开始”三者中最早的一个。

| 入口 | 调用方 | 行为 |
|---|---|---|
| `update(transform)` | 就寝界面，跑在应用作用域以免离开界面截断写入 | 存储设置；若规则携带字段变动则重写规则；当时间表或规则变动时把模式设为当下应处的状态（23:00 就寝在 23:30 打开开关会立即开启；仅改提醒不会碰手动开启的模式）；武装槽位。界面的写入以 undispatched 方式启动，使它们按发起顺序排入引擎的公平锁。关闭总开关会移除规则、结束模式、取消槽位并清除提醒 |
| `onSlotFired()` | `BedtimeReceiver` | 跟随刚跨越的边界，发布到期提醒，武装下一事件。仅提醒触发不会跨任何边界，因此不会动手动开启的模式 |
| `resync()` | `ClockulaApp.onCreate`（强行停止会清空槽位）、`SystemEventReceiver`（开机、应用更新、时间或时区变更、精确闹钟权限变化） | 规则缺失时创建，跟随刚跨越的边界，武装槽位 |
| `resync(refreshRule = true)` | 勿扰权限变化（界面的 `ON_RESUME` 检查） | 同上，但额外重写规则并重新断言模式状态 |
| `resyncAfterRestore(previous)` | 已执行到应用设置阶段的备份恢复 | 逐字段对比当前与此前存储，规则同一次编辑，因此恢复相同时间表或仅提醒不同的备份不会碰手动开启的模式 |

“跟随刚跨越的边界”正是让手动开关模式得以与时间表共存的那条规则。BetterClock 上次设定的状态会被持久化（`bedtime_applied_active`，属设备状态，不进 JSON 备份）；非编辑引起的巡检仅在时间表当下给出不同结果、或规则刚被重建（新规则初始关闭）、或刚被重写（Android 10 至 14 更新规则时会清掉 condition）时才切换模式。只有系统接受的状态才记为已应用。被拒绝的状态变更记为欠账（`bedtime_state_owed`），被拒绝的规则重写记为过期（`bedtime_rule_stale`），后续每次巡检都会强制重试直至成功；同时槽位会拉近到 15 分钟后重试，关闭就寝时被拒的移除同样保持槽位武装。槽位武装写在 `finally` 中，保证中途抛异常（DataStore 写入、取消）也不会留下未武装状态。下午启动应用不会动用户手动打开的模式；强行停止期间睡过起床时间后再启动则会关掉它。每次巡检只读时钟**一次**，使模式状态与下一槽位对“现在”位于边界哪一侧永远一致。一旦不再有即将到来且落在提前量内的就寝时刻，任何巡检都会撤回已发提醒，避免移动时间表后遗留过期提醒；标题计数显示实际剩余分钟数，防止迟到触发仍承诺完整提前量。

共享路径上的每一次就寝调用都放在闹钟、计时器与秒表巡检**之后**，且包在 `runCatching` 中（在 `SystemEventReceiver` 里放在 `finally` 中，使前面出错也不会剥夺就寝的巡检），保证就寝的任何行为都不可能拖慢或弄坏它们。`BedtimeReceiver` 与界面同样守卫各自调用。

### 不存储规则 ID

`NotificationManager.getAutomaticZenRules()` 只返回调用方应用自己的规则，而规则的 condition ID（`condition://<package>/bedtime`）标记了哪条属于 BetterClock。因此关于规则不存储任何信息：重装、清数据或恢复到另一台设备都会找到既有规则或创建新规则，多余的第二条会被删掉。更新时保留规则自身的启用开关，保证在 BetterClock 界面上的修改不会重新启用用户在系统设置中停用的规则。

### 权限的授予与撤销

勿扰权限无法通过弹窗申请。缺失时界面显示一条引导行，深链至 `Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`，并在每次 `ON_RESUME` 重读权限；若发现变化则立刻运行 `resync(refreshRule = true)`（权限已在但尚无规则时亦然，覆盖界面关闭期间完成授权的情况），让用户授权回来就看到模式已建好。不监听系统的 `ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED`：它仅投递给动态注册的接收器，而且下一次槽位触发或应用启动反正会捡到授权。没有权限时，时间表仍会照常运行以发送提醒。在系统设置中撤销权限会一并移除应用规则（那是设置自己的确认弹窗），而 BetterClock 无权限时无法移除规则，因此从设置外部撤销后残留的规则由平台负责。关闭就寝会干净移除规则；“上次已应用”状态仅在移除成功后清除，确保被拒的移除由下一次巡检重试，而不是把模式留在开启状态（已关闭时间表的快速早退路径仍会检查是否遗留了属于 BetterClock 的规则）。

### 备份

设置随备份中的 `settings.bedtime` 对象迁移（`docs/BACKUP.md`）；issue #1 之前的文件不含 `bedtime`，导入时会保留设备当前的就寝设置；没有任何夜晚的设置则会恢复为每晚。`BackupEngine.import` 会在替换完成或回滚之后把此前存储的设置交给引擎（`resyncAfterRestore`）。
