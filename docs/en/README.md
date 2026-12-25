# BetterClock — documentation

**Language**: [简体中文](../README.md) | English

BetterClock (display name: Clock) is an Android **clock** app supporting **Miuix (default)** and **Material 3 Expressive**, smart holidays and a Scratch 3.0 visual rule engine: alarms, timers, stopwatch and world clock. See the top-level
[`../../README.en.md`](../../README.en.md) for the pitch.

Clock owns its storage, because there is no open provider behind
a clock. What that costs and how the open-standards commitment is honoured anyway
is the first section of [`PLAN.md`](PLAN.md).

## Index

| Doc | What it covers |
|---|---|
| [`PLAN.md`](PLAN.md) | **The spec.** Thesis, locked decisions, the alarm engine, data model, system interop, identity, pipeline, and upstream source/licence boundaries. The "why". |
| [`ROADMAP.md`](ROADMAP.md) | **Status and the work queue**: milestones M0–M11 and post-v1. What the build loop works through. |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | How the app is built **today**: layers, the data seam, the alarm engine, DI, build/tooling, manifest. Written from M2 onward. |
| [`BACKUP.md`](BACKUP.md) | JSON backup export/import schema (`betterclock-backup-v1.json`, v4). |
| [`RELEASING.md`](RELEASING.md) | How to cut a release. Written at M0 alongside the pipeline. |
| [`PRIVACY.md`](PRIVACY.md) | Source privacy policy. |
| [`PROVENANCE.md`](PROVENANCE.md) | Third-party code and assets carried in-tree, and under what licence (`PLAN.md` §11). |

Also: [`../../CHANGELOG.en.md`](../../CHANGELOG.en.md) (Keep a Changelog format; tag sections
feed the release notes).

## How the docs relate

- **PLAN** is the design decisions (stable; the "why").
- **ARCHITECTURE** is the current shape of the code (kept in sync as it grows).
- **ROADMAP** is the moving status layer (updated as milestones land).
- **RELEASING** is the operational runbook.
