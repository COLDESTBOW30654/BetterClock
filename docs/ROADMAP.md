**语言**：简体中文 | [English](en/ROADMAP.md)

# 时钟（BetterClock）— 路线图

状态视图与待办队列。本文各项决策的设计依据位于 [`PLAN.md`](PLAN.md)；从 M2 起，当前代码结构记录在 [`ARCHITECTURE.md`](ARCHITECTURE.md) 中。

状态图例：✅ 已完成 · 🚧 进行中 · ⬜ 未开始

---

## 当前状态（一句话）

✅ **M10 已完成。** BetterClock（时钟）现已具备以下能力：设置中心（主题、动态取色、语言、每个新建闹钟或计时器继承的闹钟/计时器/时钟默认项、帮助）；文档化且带版本号的 JSON 备份（`docs/BACKUP.md`），通过 SAF 导出并恢复闹钟/计时器/世界时钟及设置（仅含配置，不含响铃状态，也不含计时器的运行锚点），并在用户确认前明确说明这是一次整体状态替换；"为什么我的闹钟可能不会响？"自检页面，会读取真实设备状态（精确闹钟与通知权限、全屏 Intent、电池优化、勿扰模式、闹钟音量、已知激进 OEM 白名单，以及系统自身记录的下一个闹钟与 BetterClock 计算结果的对比），并可直接深链跳转到各项对应的准确设置页面；以及三个 Glance 桌面小组件（下一个闹钟、计时器、时钟），镜像现有状态并在每次写入时由事件驱动重绘，自身不带定时器。下一步是 M11（发布就绪）。

---

## 迭代推进方式

每次迭代完成一个里程碑，并自动继续。每次迭代包含以下步骤：

1. 选取第一个未标记为 ✅ 的里程碑。
2. 完整实现该里程碑下的每一个清单项。
3. 构建并运行该里程碑指定的测试。测试全部通过前，里程碑不算完成。
4. **提交**（如果 `floret-kit` 子模块有变更，先提交子模块，再提交 BetterClock 的指针更新；分开提交，粒度细化，使用小写模块前缀）。
5. 在本文中将该里程碑标记为 ✅，更新**当前状态**，并一并提交。
6. 继续下一个里程碑。

每次迭代都必须遵守的规则：

- **绝不让 Room 实体或 `@Query` 字符串泄露到数据层之上**（`PLAN.md` §0）。
- **绝不**在任何地方添加 foojay 工具链解析器，哪怕是在注释中。
- 每完成一个工作单元即提交，绝不堆积 WIP 改动。
- 如果某个里程碑事后证明有误，明确指出并修订 `PLAN.md`，不要悄悄改做别的东西。
- `ARCHITECTURE.md` 和 `CHANGELOG.md` 随引入变更的里程碑同步更新，而不是留到后续清理阶段。

---

## v1 里程碑

### ✅ M0 — 骨架与流水线
项目搭建完成、可构建、已套用主题，并具备自动发布能力。
- Gradle 项目：`settings.gradle.kts`、从 Agendula 复制的版本目录（移除 `:provider`，新增 Room + KSP）、AGP 9.x 约定、release 构建关闭 `vcsInfo`、不使用 foojay 解析器。
- 将 floret-kit 作为 git 子模块并配置 `includeBuild`，记录被 gitignore 忽略的 `floret-kit/local.properties` 约定。
- 接入 Hilt、Compose、`MainActivity`，将 `FloretExpressiveTheme` 重新取种为 `#6B7A5C`（`ui/theme/Color.kt` + `Theme.kt`），并手工微调浅色/深色配色方案。
- 接入 `core-crash`；接入 `core-locale` + `res/xml/locales_config.xml`。
- 以 GitHub 仓库（`github.com/COLDESTBOW30654/BetterClock`）为权威源。按 `PLAN.md` §10 搭建发布与协作配置：`.github/workflows/release.yml`、GitHub Issue/PR 模板以及 fastlane 目录树（已移除上游额外的 CI/翻译同步/依赖更新流水线与独立商店元数据）。
- `README.md`、`LICENSE`（MIT）、`CHANGELOG.md`、`.editorconfig`、`.gitattributes`、`.gitignore` 以及 `docs/README.md` 索引。
- **完成标准：** 可构建、可安装、展示套用主题的占位界面，且 CI 变绿。

  ✅ `assembleDebug`、`lintDebug` 和 `testDebugUnitTest` 全部通过；`scripts/check_reproducible_release.sh` 报告所有不变量均成立。两点留待后续处理：商店列表文案和 `fastlane` 更新日志已写好，但目前尚无截图（M11）；`docs/ARCHITECTURE.md` 按设计暂未编写，将在 M2 有实际架构可描述时再写。

### ✅ M1 — floret-kit：`core-prefs` + `core-di`
偿还工具库路线图中一直在等待第三个应用来触发的公共模块提取。
- 在工具库中新增：`core-prefs`（`ThemeMode`、`dynamicColor`、类型化 DataStore 封装、`toEnum()`）和 `core-di`（`@IoDispatcher` + 提供者），各自附带测试、模块文档、`CHANGELOG` 以及 `ROADMAP`/`ARCHITECTURE` 更新。
- BetterClock 接入这两个模块。迁移 Calendula 和 Agendula 明确不在本次范围内，仅在工具库路线图中记为后续事项。
- **完成标准：** 工具库测试通过，BetterClock 能够基于新模块成功构建，且两个仓库均已提交（先提交子模块，再更新指针）。

  ✅ floret-kit 0.4.0。`core-prefs`（56 个工具库测试）为家族应用提供了基于 DataStore 的类型化 `Pref<T>`/`PrefStore`：读取出错时会退回默认值而非抛异常，且 `flow()` 具备 `distinct-until-changed` 语义。外观相关的键名冻结为 Calendula 和 Agendula 已写入的名称，因此兄弟应用后续迁移（记录在工具库路线图中，不在此处执行）无需做数据迁移。`core-di` 自身携带 `hilt-compiler`，因为 `@InstallIn` 模块只有在自身库被注解处理器处理过后才会进入消费方的组件；BetterClock 的 `assembleDebug` 就是该绑定的集成测试。BetterClock 的主题现已读取已存储的偏好设置，且 DataStore 配置了损坏处理器，确保无法读取的 prefs 文件不会导致启动变砖。

### ✅ M2 — 数据层
完整的无头存储栈，不包含 UI。
- Room：`alarms`、`timers`、`world_clocks`、`stopwatch_laps`（`PLAN.md` §5），导出并提交 schema，编写 DAO。
- 领域模型（纯 Kotlin）+ 映射器。暴露 Flow 的 Repository。
- DataStore 偏好设置（主题、动态取色、默认项、秒表运行状态）。
- DI 模块。
- **测试：** 映射器、Repository 行为，以及在模拟时钟跳变下 `elapsed-realtime` 与 `wall-clock` 的区分。
- 编写初版 `ARCHITECTURE.md`。
- **完成标准：** schema 已导出并提交，`data/` 之上的任何层都未出现 Room 类型或查询字符串，且构建、lint 和单元测试全部通过。

  ✅ 共四张表（`alarms`、`timers`、`world_clocks`、`stopwatch_laps`），schema v1 导出至 `app/schemas`，以便从一开始就测试迁移。应用层面对的是四个使用领域类型和 Flow 的 Repository 接口；一旦 `data/` 之上出现 Room、实体类或查询字符串，`ArchitectureRulesTest` 就会让构建失败。时间作为参数传入而非隐式环境读取：`WallClock` 和 `ElapsedRealtimeClock` 是两个独立类型，因此运行中的计时器锚定在单调时钟上，仅将墙上时钟值保留为重启后的回退值，而秒表则完全不保留墙上时钟值。这留下一个缺口：一旦重启后的运行时长超过已存锚点，重启就会被漏检，因此需要持久化一个启动 ID 并配合 M3 的 `BOOT_COMPLETED` 接收器来闭合。每次读-改-写都在 DAO 事务内执行，秒表运行记录则在单次 DataStore 编辑中整体写入，因此并发写入不会互相覆盖，也不会持久化出撕裂记录。基于假 DAO 和注入假时钟编写了 151 个 JVM 测试；迁移测试是唯一需要设备的测试。

### ✅ M3 — 闹钟引擎
核心难点（`PLAN.md` §4），除响铃界面的底层管道外仍保持无头。
- 下次响铃时间解析：本地时间 + 重复掩码 → 设备时区下的下一个时刻；`skipNextOccurrence`；稍后提醒（snooze）。
- 基于 `setAlarmClock` 的 `AlarmScheduler`，单一下一个闹钟注册，`USE_EXACT_ALARM` 及 `SCHEDULE_EXACT_ALARM` 回退路径。
- 接收器：触发、`BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED`、`MY_PACKAGE_REPLACED`。
- 响铃前台服务：音频焦点、`USAGE_ALARM`、音量渐强、振动、铃声 URI；在响铃途中经历进程被杀和重启仍能存活。
- 全屏 Intent 通知 + `canUseFullScreenIntent()` 处理，无法使用时降级为仍会响铃的高优先级浮动通知，绝不降级为静音。
- **测试：** 夏令时（DST）拨快与拨慢、全部重复组合、跳过、稍后提醒与下一次响铃的交互。这些是决定应用成败的测试。

  ✅ 326 个 JVM 测试，其中 172 个为新增。引擎是一个纯 Kotlin 类，通过它自身并不实现的四个接口访问 Android，因此决定应用成败的核心行为无需模拟器即可锁定。一旦 `domain/`、`AlarmEngine.kt` 或 `system/` 中出现 `android.*`，`ArchitectureRulesTest` 就会让构建失败。响铃时刻通过 `ZonedDateTime.of` 逐日推进本地日期来生成，而非给时间戳加 24 小时，这正是夏令时处理的全部要领：拨快之夜 02:30 的闹钟会在 03:30 响铃而不会消失，拨慢之夜则只响一次而非两次。上述行为已在 Berlin 和 New York 时区以及全部 128 种重复掩码上断言验证。两条规则保证了持续重解析的可靠性：2 分钟宽限窗口让迟到的触发依然算数，以及 `handled_occurrence` 水位线——它能抑制重复触发，却永远不会静音未来的闹钟，因为抑制还要求候选时刻不晚于当前时间。跳过功能需要自己独立的水位线，因为光靠一个布尔标志会在跳过时刻过后吞掉第二次响铃。同一时间最多只有一个闹钟在响，新触发的闹钟会接管响铃，因此结束一个周期时，只有在该闹钟正是当前响铃闹钟的前提下，才会动到共享的响铃与自动静音槽位；对 `alarm_states` 的每次写入都在同一把互斥锁下执行，否则触发广播引发的冷启动会与自身的重调度流程产生竞态。"绝不静音"链路是一项可测试的不变量：全屏 Intent → 否则仍会响铃的浮动通知 → 否则默认铃声 → 否则强制振动。Schema v2 新增了 `alarm_states`，同时启动 ID 补上了 M2 中运行中计时器与秒表的盲区（这项从 M7 前移的范围调整记录在 `ARCHITECTURE.md` §5 中）。已知未完成项：迁移测试与其余 12 个插桩测试可以编译，但因未连接设备而从未在真机上运行；被自动静音的闹钟会被静默错过，目前尚无漏接闹钟通知，待有需求时再加。

### ✅ M4 — 应用外壳
- 导航宿主、四个标签页、M3 导航栏，宽屏布局下自适应切换为侧边导航栏（rail）。
- **实时胶囊（live pill）**（`PLAN.md` §9）：共享的运行状态界面，可在任意标签页执行暂停与停止。
- 响铃界面 UI：锁屏上方显示、点亮屏幕、稍后提醒/关闭、不会把用户困死的可选关闭挑战。
- 动效来自工具库的 `identity` 模块；支持预测性返回（predictive back）。

  ✅ 480 个 JVM 测试，其中 154 个为新增，依然没有引入 Robolectric。要保持这一点，就必须把所有做决策的逻辑都移出 Composable：`ShellNavigation`（点击标签页如何影响返回栈，以及从其他标签页返回时回到闹钟页、从闹钟页返回时退出应用）、`LivePillSelector`（多个任务同时运行时胶囊该展示哪一个）、`ClockFormat` 和 `ChallengeGate`。自适应部分直接采用 `NavigationSuiteScaffold` 的默认行为（手机用底部短栏，平板用宽侧边栏），而不是手写宽度分支以免漏掉桌面折叠态（tabletop posture）。实时胶囊不仅对运行中的计时器显示，也对暂停和已到期的计时器显示：点击胶囊上的暂停，不能让胶囊在按下的手指底下突然消失。其数值取自快照，因此在 M6 的到期写入落盘前，归零的计时器就已经切换为"已结束"。挑战的逃生出口在答错三次或响铃满六十秒后开放，对所有挑战类型均如此，并作为一条参数化不变量进行断言；稍后提醒永远不受挑战限制；完成长按操作*即*完成关闭，且无障碍点击会直接完成该长按——因为 TalkBack 无法回答的挑战正是需求所禁止的"困死用户"。floret-kit 升至 0.5.0 仅做了一处修改：将 `CollapsingScaffold` 的 `onBack` 改为可空，这样顶级标签页就不会画出一个点下去什么也不弹出的返回箭头。

  已知未完成项：M4 没有提供应用内*启动*计时器或秒表的入口，因此在 M6/M7 前无法手工演示实时胶囊。其行为由单元测试和直接向 Repository 注入数据的插桩测试证明，且没有为此塞入任何调试按钮。9 个新增插桩测试已在构建门禁中编译，但因未连接设备而从未在真机上运行。`POST_NOTIFICATIONS` 在首次启动时请求一次；拒权后的原因说明以及精确闹钟与全屏 Intent 的授权深链全部移至 M10 的自检页面，因为那里才有空间把缘由讲清楚。

### ✅ M5 — 闹钟页面
列表、创建、编辑、删除、启用/禁用。时间选择器、重复日选择器、标签、铃声选择器、振动、稍后提醒设置、单闹钟覆盖选项。每行显示下次响铃倒计时（"in 9h 12m"）。基于 `GroupedSurface`/`GroupedRow` 构建。

  ✅ 624 个 JVM 测试，其中 144 个为新增，依然没有引入 Robolectric——即便面对一整个*表单*（页面最容易妥协引入 Robolectric 的地方）也坚持了下来。每次点击所做的决策都是纯对象（`AlarmListRows`、`NextFireFormat`、`RepeatDaysSummary`、`AlarmDefaults`、`AlarmOverrides`、`RingtonePicker`、`AudioSourcePolicy`、`AlarmRoutes`），或是基于真实 `AlarmEngine` 测试的 ViewModel 方法；三条新增的 `ArchitectureRulesTest` 规则让这一点成为构建约束，而非仅靠习惯。

  值得了解的设计决策：下次响铃提示行来自 `AlarmEngine.upcoming`，该方法新增了一个 `refresh: Flow<Unit>` 节奏参数，使倒计时无需写数据库就能推进，页面也无需重复实现引擎的时间运算；列表按一天中的时间排序而非按下次响铃排序，以免行项在 07:00 突然在手指底下互换位置；每个单闹钟覆盖项都是一个 `OptionPicker`，其第一行是"应用默认（开）"，因为存储值是三态的，`Switch` 无法表达"我尚未做出选择"；静音是一个显式哨兵值（`betterclock://silent`），会解析为空音频源列表并因此强制振动，确保"静音"闹钟仍然是一个闹钟；无法读取的铃声仅做报告而不做覆盖写入，因为卸载的存储卡还会再挂载回来；每次编辑写入都是事务性的读-改-写，因此若单次闹钟在编辑页打开期间自动禁用了，下一次不相关的点击也不会把它重新启用。

  发现的正确性问题：过去禁用或删除正在响铃的闹钟时，会直接清空 `ringingSince` 却不停止响铃服务（其自动静音兜底又会因自身的空值判断而解除武装），导致闹钟一直响到 15 分钟唤醒锁超时为止。现在两个新增 ViewModel 都会先通过引擎有条件地关闭响铃，因此仅处于稍后提醒状态的闹钟会保留其稍后提醒。

  floret-kit 升至 0.6.0 仅做了一处修改：`CollapsingScaffold` 接收一个 `floatingActionButton` 插槽并转发给底层的 `Scaffold`，而不是让每个应用自己在 `Box` 里重新推导 inset 数学。

  已知未完成项：不支持手动重排闹钟（按时间排序已足够，且 `alarms` 没有 `sort_order` 列）、不支持多选或批量删除、删除后不显示撤销提示条（改为带闹钟名称的确认弹窗；后已替换为滑动删除并支持撤销，#20）、不支持重复预设，也不支持单闹钟自动静音（最早到 M10 再考虑）。编辑各覆盖行所跟随的应用级默认项属于 M10 的设置页面。7 个新增插桩测试已在构建门禁中编译，但因未连接设备而从未在真机上运行。

### ✅ M6 — 计时器
多个并发计时器、预设、标签、添加/暂停/重置/+1 分钟。带通知控制的前台服务，到期响铃复用 M3 的音频路径。锚定在单调时钟（elapsed-realtime）上。

  ✅ 843 个 JVM 测试，其中 219 个为新增，依然没有引入 Robolectric——面对第二个页面*以及*前台服务（项目最常妥协的另一个地方）依然守住了底线。每个决策都是纯对象（`TimerReadings`、`TimerExpiry`、`TimerRingPolicy`、`TimerNotificationPolicy`、`TimerPresets`、`TimerDurationEntry`、`TimerListRows`、`TimerRoutes`），或是引擎与两个 ViewModel 上的方法，并在真实的 `TimerRepositoryImpl` 与真实的 `TimerEngine` 上测试。`TimerService` 除了一个标志位外不持有任何策略或状态；甚至它的两个 `delay` 时长也取自引擎，因此时序可以在 JVM 测试中断言验证。三条新增的 `ArchitectureRulesTest` 规则锁定了这一设计，其中一条会让出现*第二个* `MediaPlayer` 直接导致构建失败。4 个新增插桩测试使已编译总数达到 32 个。

  值得了解的设计决策：到期槽位是 `ELAPSED_REALTIME_WAKEUP` 基准上的单一注册（因此 `TIME_SET` 不会扭曲运行中的计时器，计时器也永远不会写入属于用户下一个*闹钟*的 `getNextAlarmClock()`），其触发是一次不带 ID 的幂等扫描：迟到的触发会让所有已到期计时器到期，提前的触发什么也不写，锚点*本身*就是水位线；服务为同一扫描增加了第二个独立触发源，因为二者无需单独可靠；单一 `systemExempted` 前台服务同时覆盖倒计时与响铃，存活条件复用实时胶囊自己的"活跃但非运行"谓词，倒计时期间不持有唤醒锁（负责唤醒设备的是闹钟槽位）；正在响铃的闹钟会赢得音频仲裁，计时器响铃延后，由于仲裁是当前状态的纯函数而非事件，反向场景对称且零额外成本；两个计时器同时到期时共享同一次响铃会话和同一个 10 分钟窗口，并各自单独停止，因为静默重置两者会丢失"到底是哪一个结束了"的信息；自动静音会停止声音但将行状态保留为 EXPIRED，这是与闹钟最核心的结构性差异；预设保存在 DataStore 的应用级配置中，越界值直接丢弃而不做钳制；通知倒计时使用平台原生 chronometer，因此服务只需在每次状态变化时发布一次通知，而不是在四十五分钟里每秒发布一次。

  清单未列出的两处改动也已一并完成，并记录在 `ARCHITECTURE.md` 中：对已到期计时器点击"+1 分钟"现在会在单个事务内直接以新增时长恢复运行（M2 当时尚无任何 UI 且无测试锁定，把它留在了暂停状态；只有直接恢复才能避免向胶囊和列表行发出一个中间 PAUSED 帧）；实时胶囊的计时器操作现在统一走 `TimerEngine`，因为 M6 之后有 AlarmManager 注册和服务需要随状态同步变化。胶囊自身契约保持不变：M6 将其优先级规则*提取*到了 `TimerReadings` 中，使胶囊、通知和响铃共享同一套排序，`LivePillSelectorTest` 无需修改即可通过就是证明。

  无 schema 变更（数据库仍为 v2；响铃会话唯一易失的状态是一条 DataStore 记录，符合 `PLAN.md` §5 的记录与行分离原则，也能将其排除在 M10 的备份之外）、无新增权限（计时器从不接管屏幕：无全屏 Intent、无响铃 Activity），也无 floret-kit 变更：工具库已在 0.6.0 为这种标签页形状准备好了 `CollapsingScaffold` 的 `floatingActionButton` 插槽，M6 直接消费即可。

  已知未完成项：不支持手动重排计时器（`sort_order` 和 `TimerRepository.reorder` 与闹钟一样保持无调用方）、不支持单计时器的振动、音量渐强或关闭挑战覆盖（`timers` 只有一列可空设置字段，再加四列就需要变更 schema）、多个计时器到期时没有"全部停止"、删除后无撤销（与闹钟一样改为确认弹窗；后已补充，#20）、计时器响铃无渐强（后已作为应用级计时器设置补充，#22）、无预设管理页面且暂不可编辑 `default_timer_duration_millis` 或 `default_timer_ringtone_uri`（M10 的设置页面）。`TimerSnapshot.anchorIsStale` 仍未在 UI 中展示。在 `AlarmClock` Intent 契约中，目前只有进程内钩子 `ShellNavigation.tabForAction` 接通了一个动作；其余归 M9 负责。4 个新增插桩测试已在构建门禁中编译，但因未连接设备而从未在真机上运行；M5 的 7 个测试也有同样的前提。

  新测试套中有两条用例目前仍为红灯。两者都是测试本身而非代码的缺陷，因此属于设计讨论而非行为缺口：`TimerIntentsTest` §5.17 #3 对一个按构造就包含两次*相同* `requestCodeFor(REQUEST_PAUSE, 1L)` 调用的列表断言了 `containsNoDuplicates`，任何确定性函数都不可能满足该断言；`TimerPrefsTest` §5.10 #11 在同一作用域下对一个已打开的活跃文件创建了第二个 DataStore，而正如 `SettingsPrefsTest` 自身文档所述，DataStore 按设计拒绝这样做。

### ✅ M7 — 秒表
开始/停止/重置、带分段与累计时间的计次、最佳/最差计次高亮。配备前台服务以保证退到后台后继续存活；计次记录跨进程被杀持久化。全应用的大字号读数排版也在此定型。重启后修复逻辑不在此处：已由 M3 接管（`ARCHITECTURE.md` §5），M7 只负责如何呈现暂停后的结果。

  ✅ 968 个 JVM 测试，其中 125 个为新增，依然没有引入 Robolectric，如今已覆盖第三个页面和第三个服务。该标签页的所有决策都是纯对象（`StopwatchFormat`、`StopwatchReadings`、`LapStats`、`StopwatchLaps`、`StopwatchNotificationPolicy`、`StopwatchRows`），或是引擎与 ViewModel 上的方法，并基于真实的 `StopwatchRepositoryImpl`（经过真实的 `appendLap` 事务）以及 `@TempDir` 下的真实 DataStore 测试。`StopwatchService` 不持有任何策略和任何状态（连计时器那一个 `alreadyAlerted` 标志也没有，因为这里永远不会触发提醒），也没有任何 `delay`。新增 2 条并扩展 2 条 `ArchitectureRulesTest` 规则；4 个新增插桩测试使已编译总数达到 36 个。

  值得了解的设计决策：前台服务类型是 `specialUse` 而非 `systemExempted`，因为秒表不是闹钟功能——它不调度任何东西、不唤醒任何东西、也不响铃，冒用该类型相当于让应用向平台说谎。它永远不持有唤醒锁，因为已用时长是在读取时根据持久化的单调锚点推算出来的；通知使用向上计数的平台 chronometer，其基准 `now - elapsed` 在发布时推算且绝不存储，这样运行记录才能守住"完全不包含墙上时钟字段"的规则；通知渠道为 `IMPORTANCE_LOW` 且静音，因为这里永远不会"结束"，所以整条路径中不存在"仅提醒一次"规则或会话窗口；读数精确到百分之一秒且拆成两个字符串，让变化最快的字符不是视觉上最抢眼的部分；最佳和最差计次至少需要三条记录，平局取最早的一条，全部相等则都不标记；计次上限为 999 条，由引擎通过一次 `COUNT(*)` 守卫，避免追加时把所有行都物化出来；标签页仅在运行中以约 60 Hz 刷新，暂停或空闲的秒表几乎零开销。

  清单未列出的三处改动也已一并完成，并记录在 `ARCHITECTURE.md` 中：实时胶囊的秒表操作现在走 `StopwatchEngine`（M6 曾将其记为已知未完成项），胶囊自身契约不变，`LivePillSelectorTest` 未修改即通过就是证明；`LivePillSelector` 改为指向新的纯对象 `StopwatchReadings`，与 M6 为计时器做的提取如出一辙，防止胶囊、通知栏和标签页对"当前读数是多少"给出三种答案；`ui/theme/Type.kt` 不再只是 `Typography()`，而是在全局范围内为 display、headline 和 title 角色启用了等宽数字（tabular figures），所有调用点无需改动，同时由 `ClockulaReadoutDefaults` 命名读数使用的三个字体角色。

  发现的正确性问题：若某次运行在计次中途遇到重启，会出现 `accumulated = 0` 而计次表仍记录着四十秒的情况，因此诚实的读数除了不低于零外，还必须以最后一次计次的累计值为下限。显示一个低于同一轮运行已打印计次的读数是没人会信的，而计次是真实测量结果，绝不会为了凑平算术而被删掉。此事已记录在 `ARCHITECTURE.md` §5。评审还发现了问题的另一半：这个下限不仅要用于显示，也必须真正入账。恢复运行会写入 `accumulated = max(accumulated, lastLapCumulative)`，暂停和计次也会入账同一个取下限后的读数；否则记录会从低于上次计次的值开始走表、通知栏里自由走时的 chronometer 会继续跑动而标签页却停滞不动，下一次计次还会记录出低于上一次的累计值。同一轮评审还将引擎的动作方法改为基于读数的模式而非存储行本身，使一条过期记录上的"恢复"按钮能够真正恢复，而不是悄悄变成空操作。`pauseAfterReboot` 本身依然未动。

  无 schema 变更（数据库仍为 v2；`LapDao` 仅新增一个 `COUNT(*)`）、新增一个权限（`FOREGROUND_SERVICE_SPECIAL_USE`，如实表达服务实际用途），也无 floret-kit 变更：工具库保持在 0.6.0，未动。

  已知未完成项：不支持计次导出、分享、删除或编辑，也无"历史运行"记录；实时胶囊上没有计次按钮（设计上只保留两个控件）；不支持用户配置计次上限或读数精度；不支持计次的重排、分组或筛选；秒表没有任何倒计时开始、分段计次闹钟、声音或振动（一条构建规则强制保证其静音）；无模拟秒表表盘，也无 `MaterialShapes` 展示元素（`PLAN.md` §8 将其保留给世界时钟表盘、响铃界面和计时器进度）。`StopwatchReading.anchorIsStale` 仍未在 UI 中展示，与 M6 对计时器的处理一致。在 `AlarmClock` Intent 契约中，仅进程内钩子 `ShellNavigation.tabForAction` 新增了第二个动作；其余归 M9 负责。4 个新增插桩测试已在构建门禁中编译，但因未连接设备而从未在真机上运行；M5 的 7 个和 M6 的 4 个测试也有同样的前提。

### ✅ M8 — 世界时钟
带搜索的 IANA 时区列表、经过 ICU 本地化的城市和时区显示名、相对本地时区的时差与跨日差、重排、本地时区处理。基于 `MaterialShapes` / `androidx.graphics.shapes` 构建的模拟表盘是全应用刻意打造的一个视觉亮点。

  ✅ 1,139 个 JVM 测试，其中 171 个为新增，依然没有引入 Robolectric，如今已覆盖第四个页面。这是最容易让人想破戒的里程碑，因为 ICU 和 `Canvas` 看起来都离不开设备。实际上并不需要：所有由 ICU 回答的问题都隔离在 `ZoneNames` 后面（提供假实现，带分方法调用计数器和 `failEverything` 标志），表盘绘制的所有内容都是基于 `AnalogFace` 角度与 `DayNight` 分数的 `DrawScope` 调用（两个纯对象无需一个像素即可在一天中的每一分钟上断言），列表与选择器的所有决策都位于 `WorldClockRows`、`ZonePickerRows`、`ZoneSearch`、`ZoneComparisons`、`ZoneCatalog` 和 `WorldClocks` 中。每次写入都是 `WorldClockViewModel` 的方法，经由真实的 `WorldClockRepositoryImpl` 调用 `FakeWorldClockDao`（因此会跑通 `addIfAbsent` 和 `reorder` 的真实事务）以及 `@TempDir` 下的真实 DataStore。新增 3 条 `ArchitectureRulesTest` 规则；4 个新增插桩测试使已编译总数达到 40 个。

  值得了解的设计决策：这里没有也不得有引擎，因为世界时钟不持有任何 AlarmManager 槽位、服务或响铃会话，第四个引擎只会是三个空接缝和一把什么也不保护的 `Mutex`；标签页读取墙上时钟，并在每次 tick 时同时重读时刻与设备时区，从而零成本支持 `TIME_SET` 和 `TIMEZONE_CHANGED`（无需新增接收器分支）；时区 ID 保持纯粹（通过新增的 `ZoneProvider.available()`），只有名称穿过 ICU 接缝——该接缝仅位于单个文件中，端到端用 `runCatching` 保护，并由构建规则钉死在此；目录只保留自身即为规范 ID 的地区型 ID（从而借 tzdata 自身的规范化自动丢弃 Asia/Calcutta 并保留 Asia/Kolkata，不会有自家映射表腐化），除非设备上压根没有那个规范 ID——因为 ICU 和 tzdata 是可分别更新的 APEX 模块，可能出现不一致——外加显式收录的 `UTC`；搜索是在折叠规范化后的文本上做词前缀匹配，因此"erl"刻意不会匹配到 Berlin；时差和跨日差在当前时刻按两个时区的规则计算，延续 `AlarmOccurrences` 的纪律，因此 Berlin↔Sydney 在一月相差十小时、在七月相差八小时；标签以数据而非字符串表达，因此 Kathmandu 是 `Ahead(4, 45)` 而不是丢给译者去解读的带符号 285；刷新节奏为 200 ms，状态截断到秒（表盘）和分（列表行）后接 `distinctUntilChanged`（自 #23 起改为与墙上时钟对齐的 tick：每分钟一次，或在开启"显示秒"后每秒一次）；列表上限为 24 个，达到上限时直接在页面写明，因为 M3 的 `ExtendedFloatingActionButton` 没有 `enabled` 可置灰；减弱动态效果会让形状变形直接跳变，但绝不停止秒针，因为秒针不走的时钟就是坏时钟。

  清单之外的三处改动也已一并完成，并记录在 `ARCHITECTURE.md` 中：`ZoneProvider` 新增了 `available()`，因为在调用点直接用 `ZoneId.getAvailableZoneIds()` 与 `PLAN.md` §5 禁止的 `now()` 同样属于隐式环境读取；`ui/common/AlarmTimeFormatter.kt` 新增了 `rememberLocalTimeFormatter` 并让原函数委托给它，使 M5 的"单一 12/24 小时格式化器"得以延续到第四个调用方，而非长出第二套实现；`ShellDefaults.EmptyTabScreen` 已删除，其自身 KDoc 已说明它只存在到 M5–M8 各自替换掉自己的标签页为止，世界时钟是它的最后一个调用方。

  完全无 schema 变更（数据库仍为 v2；`WorldClockEntity`、其 DAO、映射器及 Repository 均未编辑）、无新增权限与清单条目、新增一个依赖坐标（`androidx.graphics:graphics-shapes:1.0.1`，钉死在原本已传递解析出的版本，因为 M8 直接导入了该包），也无 floret-kit 变更：工具库保持在 0.6.0 未动，已有的 `ReorderableColumn`、`GroupedSurface`、`FullScreenPicker`、`InlineTextField` 和 `CollapsingScaffold` 的 FAB 插槽已经足以支撑整个页面。

  已知未完成项：`world_clocks.label` 暂无重命名 UI（读取时会尊重该列，M10 的备份导入也会携带标签）；旅行时不会自动显示"本地"行（那是带独立偏好的另一个功能，而且顶部主表盘本就跟随设备时区）；无单城市详情页、地图、日出/日落或昼长条（`DayNight` 是用于形状变形的约定，不是星历表）；选择器中不显示实时时间或完整长时区名；无预置数据，全新安装确实是空列表；不支持除 `sort_order` 外的排序方式；响铃界面或计时器进度上也尚未使用 `MaterialShapes`（`PLAN.md` §8 同样允许它们使用；构建规则让放宽这份白名单必须经过一次刻意的编辑）。4 个新增插桩测试已在构建门禁中编译，但因未连接设备而从未在真机上运行；M5 的 7 个、M6 的 4 个和 M7 的 4 个测试也有同样的前提。

### ✅ M9 — 系统互操作
完整的 `android.provider.AlarmClock` 契约（`PLAN.md` §6）：`SET_ALARM`、`SET_TIMER`、`SHOW_ALARMS`、`SHOW_TIMERS`、`DISMISS_ALARM`、`SNOOZE_ALARM`，以及下一个闹钟发布。在 Intent 边界执行恶意/异常输入校验。
- **测试：** extra 校验，包括格式错误和越界输入。

  ✅ 1,420 个 JVM 测试，其中 281 个为新增，依然没有引入 Robolectric，如今连*边界层*（项目最后通常妥协的地方，因为"它是 `Intent`"听起来总像离不开设备）也守住了。实际上并不需要：入口被拆分为纯决策层（`AlarmClockRequests`、`AlarmMatching`、`IntentExtras`、`InteropText`、`InteropDeepLinks`）和不含策略的两个 Android 文件（一个 `Bundle` 读取器和一个 `Intent` 构建器）。`AlarmClockHandler` 像三个引擎一样在不含任何 `android.*` 导入的前提下编排流程，并通过新的 `InteropHarness` 在两个真实引擎上接受测试。它刻意没有组合现有的 harness，因为每个 harness 都会在同一个文件名上构建 DataStore，而 DataStore 会拒绝在同一活跃文件上创建第二个实例。新增 4 条 `ArchitectureRulesTest` 规则并新增 `ManifestRulesTest`，因为清单文件正是这个里程碑最容易悄悄出错、且编译器完全不会报错的地方。5 个新增插桩测试使已编译总数达到 45 个。

  第七个动作 `ACTION_DISMISS_TIMER` 既未在本清单中也未在 `PLAN.md` §6 的表格里列出，但依然一并实现：因为该里程碑第一句话就是"完整的契约"，交付七个里的六个却称作完整，正是这套循环要避免的那种悄无声息的缺口。

  值得了解的设计决策：一条范围规则解决了所有 extra——决定*未来*何时响铃的值若越界则直接丢弃，修改用户*当前*操作的值则做钳制，因此 25 点绝不会变成已启用的 23:00 闹钟，而 1,000 分钟的稍后提醒会被钳制到 `ClockPrefs` 允许的 60 分钟；`Bundle` 被如实建模为带四个*全函数*访问器的 `Map<String, Any?>`，因为异常输入更常见的是本应为 `String` 的字段里塞了个 `Int`，而非数字越界，而平台的强类型 getter 无法区分"缺失"和"类型错误"；`SKIP_UI` 绝不意味着跳过校验，因此不完整的 `SET_ALARM` 会按*确实合法*的那些 extra 在下一个整点创建行，并把用户带到其编辑页，因为 M5 已约定编辑页编辑的是持久化行，绝不会写入却隐藏起来；`ALARM_SEARCH_MODE_TIME` 采用精确匹配而非"最近"，且缺少 `IS_PM` 的模糊 0..12 小时值会同时携带*两种*解读作为候选，只有在数据自身无法定夺时才会询问用户；`ALARM_SEARCH_MODE_ALL` 绝不弹问（若照字面理解契约里的"展示结果"，该模式将毫无用处），而其他搜索只要命中两条及以上，就会打开本里程碑唯一的新界面——一个使用 M3 基础对话框的 `ListItem` 列表，点击某一行*即*作出选择。

  这里修复了一个正确性问题：`AlarmClockInfo` 的 `showIntent`（用户点击状态栏闹钟图标或锁屏下一闹钟行时系统打开的入口）原本带 `CLEAR_TASK` 指向*响铃界面*，导致点击"我的下一个闹钟"时会为未在响铃的闹钟打开响铃界面，进而解析为 `Finished` 并自行关闭。现在它改为打开 `MainActivity` 的闹钟标签页，且一条构建规则保证一旦 `AndroidAlarmScheduler` 再提及 `AlarmRingActivity` 就会让构建失败。对用户而言，这个 Intent 才是"下一个闹钟发布"的真正含义。

  Schema 升至 v3：在 `alarms` 和 `timers` 上新增 `delete_after_use`，`MIGRATION_2_3` 中包含两条 `ALTER TABLE`，导出并提交 `3.json`，`1.json` 和 `2.json` 保持未动。契约在两处提到 `SKIP_UI` 闹钟或计时器在关闭后应当移除，没有这一列，每天一句"6:30 叫我"就会把闹钟标签页变成坟场。该标志仅在 `SKIP_UI` 创建路径上设置，并在两个引擎各自的锁内执行。

  清单之外的四处改动也已一并完成，并记录在 `ARCHITECTURE.md` 中：`AlarmEngine` 新增 `dismissUpcoming(id)` 并为 `snooze` 新增 `minutesOverride`，因为两者都会改动响铃槽位、自动静音兜底和下一闹钟注册，而让处理器连续调用三个 Repository 会与触发广播竞态；`TimerEngine` 新增 `dismissAllExpired()` 和 `dismissExpired(id)`（前者正是 UI 刻意不提供的"全部停止"，因为那条规则针对的是响铃时的拇指误触，而程序化请求已经明确说明了它要丢弃什么）；提取出 `domain/text/TextFolding`，让 `ZoneSearch` 委托给它，`ZoneSearchTest` 未修改即通过就是证明；外壳的 `openTab` 改为 `openRequest: ShellRequest?`，因为契约的三种结果并非"选中某个标签页"。

  无新增 `<uses-permission>`：唯一新增的权限字符串是入口上的 `android:permission`，它是对调用方的要求。无新增依赖坐标，也无 floret-kit 变更；工具库保持在 0.6.0 未动，因为唯一的新界面直接使用了 material3 自带的 `AlertDialog`。

  已知未完成项：不支持语音交互后续流程（`VoiceInteractor.CompleteVoiceRequest`/`PickOptionRequest`），因此刻意未声明 `android.intent.category.VOICE`，BetterClock 会接受 `betterclock://` 深链但不对外发布；不支持"最接近匹配"的时间搜索；`SKIP_UI` 写入时无 toast 提示（状态栏图标本身就是平台的回执）；两个编辑页均不展示 `delete_after_use`，因此用户编辑过的语音助手闹钟仍保持临时属性，与 Google 时钟一致；未提供时长时不会把 `EXTRA_MESSAGE` 带入计时器设置面板；`AlarmScheduler.systemNextAlarm()` 目前仍无调用方，归属 M10 的自检页面。5 个新增插桩测试与 2 个新增迁移用例已在构建门禁中编译，但因未连接设备而从未在真机上运行；M5 的 7 个、M6 的 4 个、M7 的 4 个和 M8 的 4 个测试也有同样的前提。

### ✅ M10 — 设置、备份、自检与小组件
- 使用工具库组件组合设置页：主题、动态取色、语言、闹钟/计时器/时钟默认项、关于 + 崩溃报告。
- 通过 SAF 进行 JSON 备份导出/导入（`PLAN.md` §7），schema 文档见 `docs/BACKUP.md`。
- "为什么我的闹钟可能不会响？"自检页面（`PLAN.md` §4）：读取真实设备状态，并深链跳转到对应的准确设置页面。
- 三个 Glance 桌面小组件：下一个闹钟、计时器、时钟（`PLAN.md` §9）。
- **测试：** 备份往返测试与未知字段容忍度；每种权限/状态组合下的自检规则逻辑；小组件模型选择/格式化。

### ⬜ M11 — 发布就绪
完善中英文文案（`scripts/check_translations.py`）、完成 fastlane 元数据与截图、针对子模块验证可复现性构建守卫、运行插桩冒烟测试、无障碍走查（尤其是响铃界面的 TalkBack）、真机跨数晚的可靠性长测。之后通过 `.github/workflows/release.yml` 发布 1.0.0。

---

## v1 之后

刻意延后，大致按优先级排序：

- ~~**底座 / 屏保模式**：基于 `DreamService` 的全屏时钟。~~ 已于 BetterClock 精简版本中移除（历史备份中的 `screen_saver_*` 字段在导入时会被安全忽略）。
- ✅ **快捷设置磁贴**（#26）：在下拉面板中查看下一个闹钟和启动快速计时器。"下一个闹钟"读取下一个闹钟小组件的模型并打开闹钟标签页（锁屏状态下解锁后打开）；"快速计时器"是快速计时器小组件的孪生项，拥有独立时长（长按选择，纳入备份），并像计时器通知一样支持在锁屏状态下直接操作。两者均为活跃磁贴，由 `WidgetSync` 在写入时重绘，而非在每次打开面板时绑定。无新增权限。
- 🚧 **就寝 / 睡眠计划**（Issue #1）：初版已作为设置页下的可选页面上线，而非第五个标签页。采用 BetterClock 自己的勿扰模式（在 Android 15+ 的"设置 › 模式"中是真实模式，支持灰度、调暗壁纸、深色主题和隐藏息屏显示；在 Android 10–14 上是普通勿扰规则），包含就寝和起床时间、生效夜晚、可选提醒与备份。数字健康（Digital Wellbeing）的就寝模式仍不可触及（平台拒绝向第三方开放 `TYPE_BEDTIME`）。仍待解决：就寝前的放松准备（wind-down）阶段，以及起床是否应联动闹钟。详见 `ARCHITECTURE.md` §18。
- **floret-kit 中的 `core-notification`**：待 BetterClock 真实的通知界面形态确定后再重新评估（`PLAN.md` §3）。
- **将 Calendula 和 Agendula 迁移至 `core-prefs` + `core-di`**：在工具库的路线图中追踪，不在此处记录。
- **Wear OS 伴侣应用**（[#27](https://github.com/COLDESTBOW30654/BetterClock/issues/27)）：受限于隐私与分发决策而暂缓。要在手表上显示并控制手机的计时器和下一个闹钟，需要一条手机到表端的通道。最常见的方案——Google Play Services 的 Wearable Data Layer——属于 `PRIVACY.md` §2 排除的"第三方服务"，且在没有产品风味（product flavor）的情况下会进入每个 APK，导致官方 F-Droid 拒绝构建。任何自建通道都需要新增权限（`PRIVACY.md` §7）并引入一条新的数据路径：§5 明确称崩溃报告是唯一的数据路径，§4 则涵盖了自动备份（Auto Backup）。自带计时器和闹钟的独立手表应用虽不需要以上任何一项，但无法控制手机，也没有通过 F-Droid 安装到手表的途径。
