# 时钟（BetterClock）备份格式

**语言**：简体中文 | [English](en/BACKUP.md)

`betterclock-backup-v1.json` 是时钟（BetterClock）自身数据的有文档规范、带版本号的 JSON 导出格式，通过 SAF 写入用户选定的文件夹并从中读取（见 `docs/PLAN.md` §7）。本文件是该 schema 的唯一权威来源；编解码器（`data/backup/BackupDto.kt`、`BackupCodec.kt`）严格按本文规范实现。信封字段（`format`、`version`、`exportedAt`）以及格式名、版本范围、文件大小和字节顺序标记（BOM）规则由共享备份格式模块统一约束。该文件通过单次流式解析直接解码为时钟应用自身的类，并支持将数字写成字符串的形式。

## 顶层结构

```json
{
  "format": "betterclock-backup",
  "version": 4,
  "exportedAt": 1700000000000,
  "alarms": [ … ],
  "timers": [ … ],
  "worldClocks": [ … ],
  "settings": { … },
  "repeat_templates": [ … ],
  "holiday_overrides": [ … ]
}
```

- `format`：必须严格等于 `"betterclock-backup"`。旧的 `"clockula-backup"` 备份文件**不受支持**，导入时会被直接拒绝。
- `version`：导出时为 `4`。导入支持 `1`、`2`、`3` 和 `4`；任何其他值都会拒绝整个文件，因为时钟不会去猜测尚未实现的 schema。版本 2 新增了闹钟的 `scheduled_date`、`pause_start` 和 `pause_end`；版本 3 新增了闹钟的 `repeat_rule_json`（智能工作日/休息日与积木自定义规则）、`repeat_templates`（规则模板列表）、`holiday_overrides`（仅含手动节假日/补班覆盖）以及节假日同步设置项（`holiday_sync_url`、`holiday_auto_sync`、`holiday_off_keywords`、`holiday_work_keywords`，不含绑定设备的系统日历 ID）；版本 4 新增了闹钟的 `use_global_rules` 与 `disabled_by_global_rule`，以及设置项中的 `miuix_dynamic_color` 与 `global_alarm_program_json`（总闹钟高级自定义程序，独立分享格式为 `betterclock-rule` v1）。文件名仍保留为 `betterclock-backup-v1.json`，以便现有的备份文件夹继续正常工作。
- `exportedAt`：Unix 纪元毫秒时间戳，仅供参考（导入时不会重新写入）。
- 忽略开头的字节顺序标记（BOM，例如编辑器重新保存文件时可能引入）。

## 解析规则

- **在任意层级均容忍未知字段。** 旧版或新版客户端多出的字段会被忽略，绝不会报错。
- **对已知字段严格校验。** 本 schema 定义的字段（`format`、`version`、闹钟的 `hour`/`minute` 或日期、世界时钟的 `zone_id`、计时器的 `duration_millis`）若值格式错误，会附带具体原因拒绝**整个文件**。不会出现部分导入的情况。
- 设置项的值（稍后提醒分钟数、音量渐强等）在解析时**不做**范围校验；它们会经过 `ClockPrefs`/`SettingsPrefs` 每次写入时已有的相同限幅（clamp）逻辑，因此来自未来更宽松版本的值会被收束到最近的有效值，而不会导致导入失败。
- 闹钟自身的 `snooze_minutes`、`snooze_limit` 和 `volume_ramp_seconds` 会在解析时按其所覆盖的默认设置相同的范围进行限幅，计时器的 `duration_millis` 会限幅到设置范围（1 秒至 24 小时）。Room 本身没有限幅逻辑，因此在此处处理。
- 若缺少 `default_timer_vibrate`（来自计时器尚无独立振动设置时期的文件），会用 `default_vibrate` 作为替代恢复：这与导出该文件的安装实例中计时器的振动行为一致。若缺少 `default_timer_volume_ramp_seconds`，则恢复为 0，即当时计时器响铃的设置。
- 若缺少 `timer_presets`，则保留内置预设。空列表表示用户删除了全部预设，导入时会按空列表处理。
- 若缺少 `quick_tile_duration_millis`（来自快捷设置磁贴出现之前的文件），或其值超出快速计时器的 1 秒至 59:59 范围，则保留快速计时器磁贴的默认值 5 分钟——这与快速计时器小组件读取自身存储时长的方式一致。
- 若枚举字段包含本版本无法识别的名称（例如未来版本的 `dismiss_challenge` 或 `theme_mode`），会退回到该字段的默认值，与 `AlarmMapper` 处理损坏的 Room 行时采用的宽容读取策略相同，而不会导致导入失败。
- 导入和导出均限制为 8 MiB。导入还会拒绝超过 10,000 个闹钟、10,000 个计时器、1,000 个世界时钟、过长的标签或铃声 URI，以及超过 1,000 个计时器预设的文件。这些限制可防止所选文档耗尽内存或创建不切实际数量的数据库行。

## 导入语义

导入会**替换全部状态**：现有的闹钟、计时器和世界时钟都会被删除并按文件内容重建，文件携带的每一项设置都会覆盖当前值。这不是合并操作，备份界面在用户确认前也会明确提示。设置在一个 DataStore 事务中写入；三张 Room 表在一个数据库事务中替换。表变更期间，正在运行的响铃和计时器服务会暂停。如果数据库替换失败，原有数据行会保留，先前的设置会被恢复，响铃和计时器注册也会重新恢复。无论成功还是失败，之后都会重新协调调度状态。导入的计时器始终以空闲（idle）状态开始。

导出会在移除旧备份之前先写入一个完整的临时文档。如果文档提供方拒绝最终的重命名操作，该完整的临时文档会保留在所选文件夹中，应用会报告失败并显示其文件名。

每个导入的闹钟和计时器都会获得**新的 id 和新的时间戳**。备份不包含 id 以及 `created_at`/`updated_at`，因为它们属于本地数据库信息，而非可移植数据。

## 闹钟

`alarms` 的每行对应一个对象，仅包含配置：

| 字段 | 类型 | 说明 |
|---|---|---|
| `hour` | Int | 0..23。超出范围会拒绝整个文件。 |
| `minute` | Int | 0..59。超出范围会拒绝整个文件。 |
| `label` | String | |
| `enabled` | Boolean | |
| `repeat_days` | Int | 7 位掩码（`RepeatDays`）；第 *n* 位对应 ISO 星期 *n+1*。 |
| `skip_next_occurrence` | Boolean | |
| `ringtone_uri` | String? | 按原样导出。见下文“铃声 URI”。 |
| `vibrate` | Boolean? | `null` = 继承应用默认设置。 |
| `snooze_minutes` | Int? | `null` = 继承。 |
| `snooze_limit` | Int? | `null` = 继承。 |
| `volume_ramp_seconds` | Int? | `null` = 继承。 |
| `dismiss_challenge` | String? | `NONE`/`MATH`/`HOLD`，或 `null` = 继承。 |
| `delete_after_use` | Boolean | 通过契约接口创建的临时闹钟。 |
| `scheduled_date` | String? | v2。一次性闹钟响铃的 ISO-8601 本地日期（`2026-10-28`）。对重复闹钟会被忽略。 |
| `pause_start` | String? | v2。重复闹钟暂停期的首日（ISO-8601）。对一次性闹钟会被忽略。 |
| `pause_end` | String? | v2。暂停期的最后一日（含当天）。与 `pause_start` 同时存在或同时缺失。 |
| `repeat_rule_json` | String? | v3。智能工作日/休息日或积木自定义规则 JSON（`RepeatRuleCodec` v2，兼容读取 v1）。 |
| `use_global_rules` | Boolean | v4。是否应用总闹钟高级规则，缺少时默认 `true`。 |
| `disabled_by_global_rule` | String? | v4。若闹钟曾被全局规则停用，记录对应规则名称；手动重新开启后清除。 |

无法解析的日期、超出 2000-01-01..9999-12-31 范围的日期、只有单端日期的暂停期，或结束早于开始的暂停期，都会像超出范围的 `hour` 一样拒绝整个文件。重复闹钟上的日期或一次性闹钟上的暂停期无论是否合法，都会被直接忽略而不予读取，这与编辑器的处理方式一致。

**不导出：** `alarm_states` 响铃状态表（稍后提醒/响铃中/已处理实例等记账信息）。它属于易失的设备本地状态而非配置，`docs/ARCHITECTURE.md` §4/§6 明确规定该表绝不能出现在备份中。

## 计时器

`timers` 的每行对应一个对象，仅包含配置：

| 字段 | 类型 | 说明 |
|---|---|---|
| `label` | String | |
| `duration_millis` | Long | ≥ 0。负数会拒绝整个文件。 |
| `ringtone_uri` | String? | |
| `sort_order` | Int | |
| `delete_after_use` | Boolean | |

**不导出：** `state`、`remaining`、单调时钟（elapsed-realtime）锚点，或 `ends_at_wall_clock`。计时器的运行状态在另一台设备上或重启后没有意义（`docs/PLAN.md` §5）。每个导入的计时器都会落在 `IDLE` 状态，且 `remaining` 等于 `duration`。

## 世界时钟

| 字段 | 类型 | 说明 |
|---|---|---|
| `zone_id` | String | 必须是*导出*设备的 IANA tzdata 所识别的时区 ID（`Zones.isValid`）。无效 ID 会拒绝整个文件。 |
| `label` | String? | |
| `sort_order` | Int | |

## 设置

```json
"settings": {
  "theme_mode": "SYSTEM",
  "dynamic_color": true,
  "default_snooze_minutes": 10,
  "default_snooze_limit": 3,
  "default_vibrate": true,
  "default_volume_ramp_seconds": 15,
  "default_alarm_ringtone_uri": null,
  "default_timer_ringtone_uri": null,
  "default_timer_vibrate": false,
  "default_timer_volume_ramp_seconds": 0,
  "default_dismiss_challenge": "NONE",
  "home_zone_id": null,
  "default_alarm_silence_after_minutes": 10,
  "default_timer_silence_after_minutes": 10,
  "volume_buttons_while_ringing": "CONTROL_VOLUME",
  "world_clock_show_seconds": false,
  "world_clock_compact_home": false,
  "automatic_local_clock": true,
  "timer_presets": [60000, 120000, 180000, 300000, 600000, 900000, 1800000, 3600000],
  "bedtime": {
    "enabled": false,
    "bedtime_minutes": 1350,
    "wake_minutes": 420,
    "days": 127,
    "reminder_minutes": 0,
    "grayscale": true,
    "dim_wallpaper": true,
    "dark_theme": true,
    "hide_always_on_display": false
  },
  "quick_tile_duration_millis": 300000,
  "week_start": "AUTO",
  "layout_density": "COMFORTABLE",
  "action_style": "ICONS",
  "reduce_motion": false,
  "timer_input": "KEYPAD",
  "design_style": "MIUIX",
  "liquid_glass": false,
  "miuix_dynamic_color": false,
  "global_alarm_program_json": null
}
```

`bedtime` 是可选启用的就寝时间计划（issue #1）。其时间字段表示距离本地午夜的分钟数，`days` 是与闹钟 `repeat_days` 相同的 7 位掩码（表示就寝计划适用的夜晚，以当晚的星期命名），`reminder_minutes` 为 0 表示不提醒。不包含 `bedtime` 的文件（即该功能出现之前生成的任何文件）会保留设备当前的就寝时间设置不变——这是文件未提及时，恢复操作唯一不会覆盖的设置。与其他设置一样，其字段会被限幅而非拒绝：时间限幅到一天之内，提醒限幅到 0–120 分钟，`days` 为 0（界面本身不允许此值）时收束为每晚。设备创建的勿扰模式规则 ID 不属于备份内容；导入设备会自行创建（`docs/ARCHITECTURE.md` §18）。

字段名镜像自 `ClockPrefs`/`SettingsPrefs` 自身在磁盘上的键名。较旧的备份文件可能包含已移除的 `screen_saver_style`、`screen_saver_night_mode` 或 `default_timer_duration_millis`；导入时会像其他未知字段一样被安全忽略。`design_style` 取值为 `MIUIX` 或 `MD3`（缺少或无法识别时回退为 `MIUIX`），`liquid_glass` 为布尔值（缺少时回退为 `false`），`miuix_dynamic_color` 控制 Miuix 模式下是否启用动态取色（缺少时回退为 `false`，与 MD3 的 `dynamic_color` 相互独立），`global_alarm_program_json` 保存总闹钟高级自定义规则程序 JSON（`null` 表示空程序）。`volume_buttons_while_ringing` 取值为 `CONTROL_VOLUME`/`SNOOZE`/`DISMISS`/`NOTHING` 之一；缺少该字段的文件（即该设置出现之前生成的任何备份）或包含本版本无法识别的名称时，会恢复为 `CONTROL_VOLUME`，即导出设备当时的行为。

`default_alarm_silence_after_minutes` 和 `default_timer_silence_after_minutes` 表示响铃中的闹钟或已结束的计时器在自动停止前会持续多久：单位为整分钟，`0` 表示“从不”（不过仍会在一小时后停止）。缺少这两个字段的旧文件导入时设为 `10`，即它们原本所对应的值。60 或更大的值会读作 0“从不”（反正最多也就响那么久）；负数会读作默认值 10。

`world_clock_show_seconds` 出现之前的文件在导入时会将其恢复为默认关闭状态。它随设置一同导出/导入，但不属于时钟默认值：没有任何闹钟或计时器的继承行为依赖它。`world_clock_compact_home`（#29）同理，缺少该字段的文件会将其恢复为关闭。缺少 `automatic_local_clock` 的文件（该功能出现之前生成）会将其恢复为默认值 `true`。

`week_start` 表示每周的第一天（#30）：取值为跟随系统语言环境的 `AUTO`，或 `MONDAY` 到 `SUNDAY` 的星期名称。缺少该字段、值为本版本无法识别的名称或为 `null` 时，会恢复为 `AUTO`。

`layout_density`（`COMFORTABLE` 或 `COMPACT`）、`action_style`（`ICONS` 或 `SHAPES`）和 `reduce_motion` 是应用的外观选项偏好键。缺少这些字段或值为本版本无法识别的名称时，会恢复为默认值：舒适、图标、开启动画。

`timer_input` 表示输入计时器时长的方式（#31）：`KEYPAD` 或 `FIELDS`（通过设备键盘分别输入时、分、秒）。缺少该字段或值为本版本无法识别的名称时，会恢复为 `KEYPAD`。

所有数值/时长字段均在*应用*时使用与现有偏好设置 setter 相同的范围和编码进行限幅，而绝不在解析阶段限幅。

## 铃声 URI

严格按存储原样导出（通常为 `content://` URI）。导入时该 URI 会原封不动地写回；如果*导入*设备在响铃或试听时无法解析它，则会沿用应用其他地方已有的铃声解析回退机制（回退到设备默认铃声）。备份路径本身不对此做特殊处理。
