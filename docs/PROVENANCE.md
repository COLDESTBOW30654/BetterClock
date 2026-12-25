# 来源与协议清单（Provenance）

**语言**：简体中文 | [English](en/PROVENANCE.md)

本清单记录仓库内包含的上游与第三方内容及其各自适用的开源协议。本分支所做的修改及整体派生/组合作品依据 GNU General Public License v3.0（[`../LICENSE`](../LICENSE)）分发，未修改的上游与第三方组件仍保留其原有协议。关于本文件存在的原因及增补规则，见 `PLAN.md` §11。

| 路径 | 内容说明 | 来源 | 协议 |
|---|---|---|---|
| 未修改的上游 Clockula 文件 | 原始 Clockula 应用代码与文档 | Jean-Luc Makiola 的 [`clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula) | MIT，© 2026 Jean-Luc Makiola（[`../licenses/MIT.txt`](../licenses/MIT.txt)） |
| `floret-kit`（子模块） | 共享 UI 与基础支持库 | Jean-Luc Makiola 的 [`floret-kit`](https://codeberg.org/jlmakiola/floret-kit) | MIT，© 2026 Jean-Luc Makiola（`../floret-kit/LICENSE`） |
| `floret-kit/floret-core`（嵌套子模块） | 共享核心库（`dav/` 下内置 `dav4jvm` 2.2.1） | [`floret-core`](https://codeberg.org/jlmakiola/floret-core) | Apache-2.0（`../floret-kit/floret-core/LICENSE`，详见 `NOTICE`）；`dav/` 为 MPL-2.0（`../floret-kit/floret-core/dav/LICENSE`） |
| `app/src/main/res/raw/timer_expire.ogg` | 铃声选择器中提供的“计时结束”提示音 | AOSP DeskClock [`res/raw/timer_expire.ogg`](https://android.googlesource.com/platform/packages/apps/DeskClock/+/refs/heads/main/res/raw/timer_expire.ogg)，未修改 | Apache-2.0，© The Android Open Source Project（[`../licenses/Apache-2.0.txt`](../licenses/Apache-2.0.txt)） |
| `top.yukonga.miuix.kmp:miuix-{ui,preference,icons}`（`0.9.4`） | Miuix（HyperOS 风格）界面组件库（Gradle 依赖） | [`compose-miuix-ui/miuix`](https://github.com/compose-miuix-ui/miuix) | Apache-2.0（[`../licenses/Apache-2.0.txt`](../licenses/Apache-2.0.txt)） |
| `io.github.kyant0:backdrop`（`2.0.1`） | Liquid Glass 液态玻璃折射/模糊组件库（Gradle 依赖） | [`Kyant0/AndroidLiquidGlass`](https://github.com/Kyant0/AndroidLiquidGlass) | Apache-2.0（[`../licenses/Apache-2.0.txt`](../licenses/Apache-2.0.txt)） |
| `io.github.kyant0:shapes`（`1.2.1`） | 连续曲率胶囊形状库（`backdrop` 同源运行时依赖，显式声明以供编译期调用 `Capsule()`） | [`Kyant0/Capsule`](https://github.com/Kyant0/Capsule) | Apache-2.0（[`../licenses/Apache-2.0.txt`](../licenses/Apache-2.0.txt)） |
| `app/src/main/assets/holidays/*.json` | 2025–2027 年中国法定节假日与调休离线数据 | [`NateScarlet/holiday-cn`](https://github.com/NateScarlet/holiday-cn)（据国务院办公厅放假通知整理） | MIT |
| `ChineseLunarCalendar.kt` | 纯 Kotlin 离线公历/农历互转（含闰月）与二十四节气计算 | 自研实现（依据 GB/T 33661-2017 与 Meeus 天文算法公式，无外部依赖） | GPL-3.0-or-later（[`../LICENSE`](../LICENSE)） |

## 备注

- **`timer_expire.ogg`**：Google 时钟及 AOSP DeskClock 分支（如 [BlackyHawky/Clock](https://github.com/BlackyHawky/Clock)）使用的默认计时器结束提示音。该音频内置于应用中，并非系统铃声，`RingtoneManager` 不会列出它。仓库中的副本与 AOSP 原文件字节级一致（SHA-256 `a82f24b8…a95a2a`）。
