# BetterClock — 文档目录

**语言**：简体中文 | [English](en/README.md)

BetterClock（显示名「时钟」）是一款支持 **Miuix（默认）** 与 **Material 3 Expressive** 双设计体系、智能节假日与 Scratch 3.0 积木规则引擎的 Android **时钟**应用，集闹钟、计时器、秒表与世界时钟于一体。项目简介见顶层 [`../README.md`](../README.md)。

由于时钟领域缺乏开放的系统 Provider，本应用自行管理存储。[`PLAN.md`](PLAN.md) 第一节解释了这背后的取舍，以及项目如何依然坚持开放标准。

## 文档索引

| 文档 | 内容说明 |
|---|---|
| [`PLAN.md`](PLAN.md) | **设计规格**。核心论点、锁定决策、闹钟引擎、数据模型、系统互通与设计考量（回答“为什么”）。 |
| [`ROADMAP.md`](ROADMAP.md) | **状态与待办队列**：里程碑 M0–M11 及 v1 之后的工作项。 |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | 本应用**当前**的构建方式：分层、数据接缝、闹钟引擎、依赖注入、构建工具与 Manifest。 |
| [`BACKUP.md`](BACKUP.md) | JSON 备份导出/导入格式规范（`betterclock-backup-v1.json`）。 |
| [`RELEASING.md`](RELEASING.md) | 发布流程操作手册。 |
| [`PRIVACY.md`](PRIVACY.md) | 隐私政策原文。 |
| [`PROVENANCE.md`](PROVENANCE.md) | 仓库内包含的上游/第三方代码与资产及其开源协议（`PLAN.md` §11）。 |

另见：[`../CHANGELOG.md`](../CHANGELOG.md)（Keep a Changelog 格式；各版本段落用于生成发布说明）。

## 各文档之间的分工

- **PLAN**：设计决策（相对稳定，说明“为什么”）。
- **ARCHITECTURE**：代码现状（随实现演进同步更新）。
- **ROADMAP**：动态状态层（随里程碑推进更新）。
- **RELEASING**：发布运维手册。
