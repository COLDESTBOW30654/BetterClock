<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="时钟应用图标">

<h1>时钟（BetterClock）</h1>

<p><strong>语言</strong>：简体中文 | <a href="README.en.md">English</a></p>

<p><strong>支持 Miuix（默认）与 Material 3 Expressive 双设计体系的 Android 时钟应用。</strong><br>
集闹钟、计时器、秒表、世界时钟与积木规则引擎于一体。无需账号，核心功能离线可用，联网仅限定用于节假日同步与更新检查。</p>

<p>
<img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
<img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
<img src="https://img.shields.io/badge/UI-Miuix%20%26%20MD3-4285F4" alt="Miuix & MD3">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-green" alt="GPL-3.0 协议"></a>
</p>

</div>

**BetterClock**（桌面显示名：**时钟** / **Clock**）由 **白鹿原嚒**（[`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)）发起并维护，默认语言为简体中文，同时提供完整英文支持。

> **开发方式说明**：本项目由 **AI Agent 主导开发**（架构设计、代码实现、测试编写、文档与国际化均由 AI 智能体完成；维护者负责需求方向、关键决策与真机验收）。

## 功能特性

### 闹钟与智能节假日

- 按系统真正的闹钟机制调度：豁免 Doze 省电限制，支持 Direct Boot（重启后首次解锁前响铃），并在锁屏与状态栏显示
- 每当时区变化时自动按当前时区重新解析，夏令时与跨时区旅行不会导致时间偏移
- 支持重复周期、单次定时、区间暂停、跳过下一次、稍后提醒、自定义铃声、振动、音量渐强、音量键行为与解除挑战（算术题 / 长按）
- **智能工作日与休息日**：内置 `2025-2027` 年中国法定节假日与调休离线表（源自 `NateScarlet/holiday-cn`），支持四级优先级覆盖：**手动覆盖 > 在线缓存 > 系统日历快照 > 内置离线表 > 周一至周五回退**
- **纯本地农历与二十四节气**：内置 1900-2100 年离线公历/农历互转（含闰月、月末与传统节日）及二十四节气计算，无需联网或依赖系统 ICU
- 未来响铃预览支持点按任意一天临时标记为休息或补班
- 内置自检界面，直接读取设备真实设置状态；若存在可能导致闹钟不响的设置，会明确指出并直达对应设置页

### Scratch 3.0 积木规则编辑器与总闹钟高级自定义

- **经典 Scratch 3.0 视觉体系**：区分事件帽型、C 型容器、E 型分支、六边形布尔、圆角胶囊数值与凹槽动作积木轮廓，配备 9 类饱和浅/深色分类色板
- **三模式自由切换工作台**：支持「积木自动排版」、「自由 2D 缩放拖拽画布」（0.5x-1.8x 缩放、平移、磁吸对齐发光、垃圾桶删除、自动排版与适应屏幕）与「只读表达式树」无损互切
- **丰富条件与表达式积木**（上限 `8` 层嵌套 / `120` 个节点 / `16` 个变量）：
  - 逻辑与控制：`且`、`或`、`非`、`异或`、`至少 N 项`、`如果…那么…否则…`、相对日期偏移（`-30..+30` 天）
  - 连续区间与周期：连续工作日/休息日第 1 天、最后一天、正/倒数第 N 天与总长度，本周/本月第 N 或倒数第 N 个工作日，工作日+星期（当天匹配 / 连续期包含）
  - 日历与传统历法：隔 N 天/周/月、指定日期/区间、每月几号/月末/倒数第几天、第 N 个星期 X、单双周、季度、闰年、年内第几天区间、每年固定日期、农历/闰月/传统节日、二十四节气及前后偏移
  - 运算与变量：嵌套算术/指标表达式（除零与溢出安全）、数值比较与布尔/数值自定义变量
- **总闹钟高级自定义**（闹钟页顶栏快捷按钮 / 设置 -> 闹钟 -> 总闹钟高级自定义 / 闹钟编辑页）：
  - 通过事件帽型「当评估闹钟时」统一管理全部闹钟，支持按时间、标签、重复类型与闹钟 ID 筛选
  - 支持 14 种动作：跳过本次、仅静音、时间平移（`-180..+180` 分钟，支持跨午夜严格单调调度）、停用闹钟（仅真实触发评估时刻执行）、覆盖标签/振动/渐强/稍后提醒时长与次数/解除挑战/铃声/自动静音/音量键行为与停止匹配
  - 每条规则支持「强制覆盖」与「仅未单独设置时生效」优先级；单个闹钟可单独关闭「应用总闹钟高级规则」，并在闹钟卡片上以徽章显示平移、静音、停用与命中规则
- 内置 9 条单闹钟预设与 3 条全局预设，提供**只读沙盒测试器**（展示当日连续区间事实、逐块求值明细与最终变量快照）以及 `betterclock-rule` JSON 剪贴板导入/导出

### 计时器、秒表、世界时钟与就寝模式

- 5 栏自适应壳层：**闹钟 / 计时器 / 秒表 / 世界时钟 / 设置**（宽屏与平板自动切换侧边栏）
- 支持同时运行多个计时器，提供数字键盘与输入框双输入方式、预设保存与通知栏控制；独立振动与音量渐强设置
- 支持计次的秒表（自动标注最快/最慢计次，通知栏控制，无额外唤醒锁）
- 世界时钟使用 Android 内置 IANA 时区数据库，支持中文子串搜索、旅行时自动显示当地时间、显示秒数与紧凑主时钟
- 正在运行的计时器或秒表通过实时状态胶囊在每个标签页保持可见
- 可选就寝模式（基于勿扰模式访问权限，始终放行闹钟）

### 微件与快捷设置磁贴

- 提供六款桌面微件：下一个闹钟、计时器、数字时钟、模拟时钟、秒表、快速计时器
- 每个微件均可独立选择主题，或跟随壁纸动态取色
- 提供「下一个闹钟」与「快速计时器」快捷设置磁贴

### 双设计体系、液态玻璃与体验

- **Miuix（默认，HyperOS 风格）**：原生大标题可折叠顶栏、圆角分组卡片、原生滚轮选择弹窗与自绘等线宽矢量图标，支持浅色、深色、纯黑（AMOLED）以及独立的动态取色开关（**默认关闭**）
- **液态玻璃（仅 Miuix 且 Android 13 / API 33+）**：默认关闭，按需开启。基于 `Kyant0/AndroidLiquidGlass` 三层折射光学栈驱动悬浮底部导航栏（支持轻点与连续横向拖拽液滴滑移）、实时状态胶囊与 FAB；遵循「减弱动态效果」并严防反馈自采样（响铃界面始终禁用模糊以保障可读性）
- **Material 3 Expressive**：可在「设置 -> 外观」中随时切换回 MD3 风格，独立保留动态取色（默认开启）、紧凑密度、形状按钮与减弱动态效果设置
- 优化 Android 预测性返回动画（边缘锚点缩放、阻尼位移与圆角过渡，悬浮底栏保持固定不缩小）
- 默认采用简约时钟图标，并在「设置 -> 外观」中保留花形图标切换
- 支持应用内独立语言设置：默认简体中文（`values/` 与 `values-zh/`）与英文（`values-en/`），可在「设置 -> 语言」中随时切换

### 与其他应用协同与备份

- 完整实现 Android 标准的 `AlarmClock` Intent，语音助手与自动化应用可像调用系统时钟一样设置闹钟和计时器（深链 scheme 为 `betterclock://`）
- 闹钟、计时器、世界时钟、设置、规则模板、手动节假日覆盖与全局规则程序可导出为 `betterclock-backup-v1.json`（当前格式版本 **v4**，兼容导入 v1-v3，详见 [`docs/BACKUP.md`](docs/BACKUP.md)）
- 开源协议、隐私政策与更新日志均在应用内纯本地离线查看

## 从源码构建

```sh
git clone --recurse-submodules https://github.com/COLDESTBOW30654/BetterClock.git
cd BetterClock
./gradlew assembleDebug
```

`floret-kit` 是作为 Gradle 复合构建从源码编译的子模块，因此克隆时必须带上 `--recurse-submodules`。请设置 `ANDROID_HOME` 环境变量，或在（已 gitignore 的）`local.properties` / `floret-kit/local.properties` 中写入 `sdk.dir=...`。测试与 lint 说明见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 分支与发布

日常开发在本地 `dev` 分支进行（无需每次推送远端）。当递增后的正式版 `versionName`（`X.Y.Z`）与严格 `+1` 递增的 `versionCode` 推送到 `main` 分支时，[`.github/workflows/release.yml`](.github/workflows/release.yml) 会自动在 JDK 25 下执行校验、单元测试、R8 构建，签名后自动创建 `vX.Y.Z` 标签与 GitHub Release（附带 `universal` 与 `arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64` 分架构 APK、`.sha256`、`SHA256SUMS.txt`、`release-meta.json` 与 `mapping.txt`，并在正文直接展示完整 SHA-256 哈希表）；如需对外发布测试版（`X.Y.Z-dev.N`），可在 Actions 页面通过 `workflow_dispatch` 手动触发 Pre-release。详见 [发布手册](docs/RELEASING.md)。

## 文档

- [贡献指南](CONTRIBUTING.md)：开发工作流、构建方式与架构审查规则
- [设计方案](docs/PLAN.md)：规格说明与设计背后的考量
- [路线图](docs/ROADMAP.md)：已完成功能与后续计划
- [架构文档](docs/ARCHITECTURE.md)：代码分层与实现细节
- [备份格式](docs/BACKUP.md)：JSON 导出格式说明（v4）
- [发布手册](docs/RELEASING.md)：发布流程说明
- [隐私政策](docs/PRIVACY.md)：隐私说明原文
- [来源清单](docs/PROVENANCE.md)：上游与第三方资产及协议清单
- [更新日志](CHANGELOG.md)：各版本与未发布变更记录

## 参与贡献

欢迎在本仓库的 [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues) 提交 Bug 报告、想法与补丁。编写代码前请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 多语言（i18n）

本项目以简体中文为默认与回退语言：

- `app/src/main/res/values/`：简体中文（默认回退）
- `app/src/main/res/values-zh/`：简体中文（避免 `[zh-CN, en-US]` 双语系统列表误命中英文）
- `app/src/main/res/values-en/`：英文（English）

新增或修改文案后请运行 `python3 scripts/check_translations.py` 校验一致性。

## 隐私

本应用不包含任何分析统计、追踪、广告、崩溃上报 SDK 或第三方追踪服务，所有闹钟、计时器、世界时钟与自定义规则始终保存在本机应用私有（及支持解锁前响铃的设备保护）存储中。

网络请求范围严格限定于用户主动发起或明确启用的节假日与调休静态 JSON 同步（默认 `NateScarlet/holiday-cn` 或自定义 HTTPS 源）与版本更新检查（仅传输常规 HTTP 请求信息，不附带任何闹钟、计时器、标签或设备画像数据）；可选运行时权限 `READ_CALENDAR` 仅在手动勾选系统日历导入假期快照时申请，快照仅存于本机设备保护数据库中。崩溃报告仅保存于本机，除非你手动复制到 GitHub Issues 提交。

完整说明见 [`docs/PRIVACY.md`](docs/PRIVACY.md)。

## 开源协议

本项目（及整体派生作品）依据 [GNU General Public License v3.0 (GPLv3)](LICENSE) 协议分发。

本项目派生自 Jean-Luc Makiola 开发的 [`makiolaj/clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula/)（原项目采用 MIT 协议，完整文本与版权声明保留于 [`licenses/MIT.txt`](licenses/MIT.txt)）。第三方资源与子模块协议详见 [`docs/PROVENANCE.md`](docs/PROVENANCE.md)。
