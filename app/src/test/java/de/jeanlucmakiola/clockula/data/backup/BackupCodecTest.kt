package de.jeanlucmakiola.clockula.data.backup

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.backup.BackupAlarm
import de.jeanlucmakiola.clockula.domain.backup.BackupContent
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.backup.BackupTimer
import de.jeanlucmakiola.clockula.domain.backup.BackupWorldClock
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.backup.BackupProblem
import de.jeanlucmakiola.floret.backup.BackupResult
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class BackupCodecTest {

    private fun sampleContent(): BackupContent = BackupContent(
        exportedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
        alarms = listOf(
            BackupAlarm(
                time = TimeOfDay(7, 30),
                label = "Gym",
                enabled = true,
                repeatDays = RepeatDays.WEEKDAYS,
                skipNextOccurrence = true,
                ringtoneUri = "content://media/42",
                vibrate = false,
                snoozeMinutes = 7,
                snoozeLimit = 2,
                volumeRampSeconds = 30,
                dismissChallenge = DismissChallenge.MATH,
                deleteAfterUse = false,
            ),
        ),
        timers = listOf(
            BackupTimer(
                label = "Pasta",
                duration = 5.minutes,
                ringtoneUri = "content://media/7",
                sortOrder = 3,
                deleteAfterUse = false,
            ),
        ),
        worldClocks = listOf(
            BackupWorldClock(zoneId = "Europe/Berlin", label = "Home", sortOrder = 2),
        ),
        settings = BackupSettings(
            themeMode = ThemeMode.DARK,
            dynamicColor = false,
            defaults = ClockDefaults(
                snoozeMinutes = 9,
                snoozeLimit = 4,
                vibrate = false,
                volumeRampSeconds = 20,
                alarmRingtoneUri = "content://media/1",
                timerRingtoneUri = "content://media/2",
                // Unlike the alarms' own, so a codec that crossed them is caught.
                timerVibrate = true,
                timerVolumeRampSeconds = 10,
                dismissChallenge = DismissChallenge.HOLD,
                homeZoneId = "America/New_York",
                alarmSilenceAfterMinutes = 25,
                timerSilenceAfterMinutes = SilenceAfter.NEVER,
                volumeButtons = VolumeButtonAction.SNOOZE,
                automaticLocalClock = false,
            ),
            timerPresets = listOf(1.minutes, 2.minutes, 10.minutes),
            worldClockSeconds = true,
            compactHomeClock = true,
            quickTileDuration = 3.minutes,
            weekStart = WeekStartPref.Day(DayOfWeek.SATURDAY),
            // Every one off its default, so a codec that dropped one is caught.
            density = LayoutDensity.COMPACT,
            actionStyle = ActionStyle.SHAPES,
            reduceMotion = true,
            timerInput = TimerInput.FIELDS,
            designStyle = DesignStyle.MD3,
            liquidGlass = true,
            miuixDynamicColor = true,
            globalAlarmProgramJson = """{"v":1,"enabled":true,"variables":[],"statements":[]}""",
            bedtime = BedtimeSettings(
                enabled = true,
                bedtime = TimeOfDay(23, 15),
                wakeTime = TimeOfDay(6, 45),
                days = RepeatDays.WEEKDAYS,
                reminderMinutes = 30,
                effects = BedtimeEffects(
                    grayscale = false,
                    dimWallpaper = true,
                    darkTheme = false,
                    hideAlwaysOnDisplay = true,
                ),
            ),
        ),
    )

    @Test
    fun `round trip is identical`() {
        val original = sampleContent()
        val decoded = BackupCodec.decode(BackupCodec.encode(original))
        assertThat(decoded).isEqualTo(BackupResult.Success(original))
    }

    @Test
    fun `round trip of an empty backup is identical`() {
        val original = BackupContent(
            exportedAt = Instant.fromEpochMilliseconds(0L),
            alarms = emptyList(),
            timers = emptyList(),
            worldClocks = emptyList(),
            settings = BackupSettings(
                themeMode = ThemeMode.SYSTEM,
                dynamicColor = true,
                defaults = ClockDefaults(),
                timerPresets = emptyList(),
                worldClockSeconds = false,
            ),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(original))
        assertThat(decoded).isEqualTo(BackupResult.Success(original))
    }

    @Test
    fun `an unknown top-level field is ignored`() {
        val decoded = BackupCodec.decode(minimalDocument("""  "unknownTopLevelField": 123,"""))
        assertThat(decoded).isInstanceOf(BackupResult.Success::class.java)
    }

    @Test
    fun `an unknown nested field is ignored`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [ { "hour": 7, "minute": 0, "somethingElse": true } ],
              "timers": [],
              "worldClocks": [],
              "settings": { "someFutureSetting": "x" }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(json)
        assertThat(decoded).isInstanceOf(BackupResult.Success::class.java)
    }

    @Test
    fun `an older file with the retired default timer duration still imports`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [],
              "timers": [],
              "worldClocks": [],
              "settings": { "default_snooze_minutes": 7, "default_timer_duration_millis": 600000 }
            }
        """.trimIndent()

        val decoded = BackupCodec.decode(json)

        assertThat(decoded).isInstanceOf(BackupResult.Success::class.java)
        val defaults = (decoded as BackupResult.Success).value.settings.defaults
        // Timers vibrated by the alarm default then, which defaults to on.
        assertThat(defaults).isEqualTo(ClockDefaults(snoozeMinutes = 7, timerVibrate = true))
    }

    @Test
    fun `a file from before timers had their own vibration restores the alarm default for them`() {
        val on = BackupCodec.decode(settingsOnly(""""default_vibrate": true"""))
        val off = BackupCodec.decode(settingsOnly(""""default_vibrate": false"""))

        assertThat(on.defaults().timerVibrate).isTrue()
        assertThat(off.defaults().timerVibrate).isFalse()
    }

    @Test
    fun `a file from before timers could ramp restores an unramped timer ring`() {
        val decoded = BackupCodec.decode(settingsOnly(""""default_volume_ramp_seconds": 30"""))

        assertThat(decoded.defaults().volumeRampSeconds).isEqualTo(30)
        assertThat(decoded.defaults().timerVolumeRampSeconds).isEqualTo(0)
    }

    @Test
    fun `the timers' own vibration wins over the alarm default when the file has both`() {
        val decoded = BackupCodec.decode(settingsOnly(""""default_vibrate": true, "default_timer_vibrate": false"""))

        assertThat(decoded.defaults().vibrate).isTrue()
        assertThat(decoded.defaults().timerVibrate).isFalse()
    }

    @Test
    fun `a file from before the week start setting follows the locale`() {
        val decoded = BackupCodec.decode(settingsOnly(""""default_vibrate": true"""))

        assertThat((decoded as BackupResult.Success).value.settings.weekStart).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `a file without the shared appearance choices restores their defaults`() {
        val settings = (BackupCodec.decode(settingsOnly(""""theme_mode": "DARK"""")) as BackupResult.Success).value.settings

        assertThat(Triple(settings.density, settings.actionStyle, settings.reduceMotion))
            .isEqualTo(Triple(LayoutDensity.COMFORTABLE, ActionStyle.ICONS, false))
    }

    @Test
    fun `an unknown density or button style restores the default rather than rejecting the file`() {
        val json = settingsOnly(""""layout_density": "COZY", "action_style": "BLOBS"""")
        val settings = (BackupCodec.decode(json) as BackupResult.Success).value.settings

        assertThat(settings.density to settings.actionStyle).isEqualTo(LayoutDensity.COMFORTABLE to ActionStyle.ICONS)
    }

    @Test
    fun `an unknown week start follows the locale rather than rejecting the file`() {
        val decoded = BackupCodec.decode(settingsOnly(""""week_start": "FUNDAY""""))

        assertThat((decoded as BackupResult.Success).value.settings.weekStart).isEqualTo(WeekStartPref.Auto)
    }

    @Test
    fun `a null week start follows the locale rather than rejecting the file`() {
        val decoded = BackupCodec.decode(settingsOnly(""""week_start": null"""))

        assertThat((decoded as BackupResult.Success).value.settings.weekStart).isEqualTo(WeekStartPref.Auto)
    }

    private fun settingsOnly(settings: String): String =
        """{ "format": "betterclock-backup", "version": 1, "exportedAt": 0, "settings": { $settings } }"""

    private fun BackupResult<BackupContent>.defaults(): ClockDefaults = (this as BackupResult.Success).value.settings.defaults

    @Test
    fun `the retired default timer duration is no longer written`() {
        assertThat(BackupCodec.encode(sampleContent())).doesNotContain("default_timer_duration_millis")
    }

    @Test
    fun `wrong format rejects the whole file`() {
        val decoded = BackupCodec.decode(minimalDocument(format = "something-else"))
        assertThat((decoded as BackupResult.Failure).problem).isEqualTo(BackupProblem.NOT_A_BACKUP)
    }

    @Test
    fun `a quoted version and a foreign appVersion still import, as before the floret envelope`() {
        val json = minimalDocument(extraTopLevel = "\"appVersion\": 3,").replace("\"version\": 1", "\"version\": \"1\"")
        assertThat(BackupCodec.decode(json)).isInstanceOf(BackupResult.Success::class.java)
    }

    @Test
    fun `a file without an export time is not a backup`() {
        val json = minimalDocument().replace("\"exportedAt\": 0,", "")
        assertThat((BackupCodec.decode(json) as BackupResult.Failure).problem).isEqualTo(BackupProblem.NOT_A_BACKUP)
    }

    @Test
    fun `a future version rejects the whole file`() {
        val decoded = BackupCodec.decode(minimalDocument(version = 5))
        assertThat(decoded).isInstanceOf(BackupResult.Failure::class.java)
        assertThat((decoded as BackupResult.Failure).problem).isEqualTo(BackupProblem.NEWER_VERSION)
    }

    // --- v2/v3/v4: an alarm's scheduled date, pause, repeat rule and global rules ---

    @Test
    fun `a new export is version 4`() {
        assertThat(BackupCodec.encode(sampleContent())).contains("\"version\": 4")
    }

    @Test
    fun `a version 1 file still imports, with no dates on any alarm`() {
        val json = minimalDocument(version = 1).replace(
            "\"alarms\": []",
            "\"alarms\": [{\"hour\":7,\"minute\":0,\"repeat_days\":31}]",
        )
        val decoded = BackupCodec.decode(json) as BackupResult.Success
        val alarm = decoded.value.alarms.single()
        assertThat(alarm.scheduledDate).isNull()
        assertThat(alarm.pause).isNull()
    }

    @Test
    fun `a scheduled date and a pause round-trip`() {
        val base = sampleContent()
        val repeating = base.alarms.single().copy(
            pause = PauseRange(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 28)),
        )
        val oneShot = base.alarms.single().copy(
            repeatDays = RepeatDays.NONE,
            repeatRule = de.jeanlucmakiola.clockula.domain.repeat.RepeatRule.Once,
            skipNextOccurrence = false,
            scheduledDate = LocalDate.of(2026, 10, 29),
        )
        val original = base.copy(alarms = listOf(repeating, oneShot))

        val encoded = BackupCodec.encode(original)

        assertThat(encoded).contains("\"scheduled_date\": \"2026-10-29\"")
        assertThat(encoded).contains("\"pause_start\": \"2026-10-26\"")
        assertThat(BackupCodec.decode(encoded)).isEqualTo(BackupResult.Success(original))
    }

    @Test
    fun `a malformed scheduled date rejects the whole file`() {
        assertThat(BackupCodec.decode(alarmDocument("\"scheduled_date\":\"next thursday\"")))
            .isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a date outside the supported range rejects the whole file`() {
        assertThat(BackupCodec.decode(alarmDocument("\"scheduled_date\":\"1066-10-14\"")))
            .isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a pause with only one end rejects the whole file`() {
        assertThat(BackupCodec.decode(alarmDocument("\"repeat_days\":31,\"pause_start\":\"2026-10-26\"")))
            .isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a pause ending before it starts rejects the whole file`() {
        val fields = "\"repeat_days\":31,\"pause_start\":\"2026-10-28\",\"pause_end\":\"2026-10-26\""
        assertThat(BackupCodec.decode(alarmDocument(fields))).isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a date on a repeating alarm and a pause on a one-shot are dropped, as the editor would`() {
        val datedRepeating = BackupCodec.decode(
            alarmDocument("\"repeat_days\":31,\"scheduled_date\":\"2026-10-29\""),
        ) as BackupResult.Success
        val pausedOneShot = BackupCodec.decode(
            alarmDocument("\"pause_start\":\"2026-10-26\",\"pause_end\":\"2026-10-28\""),
        ) as BackupResult.Success

        assertThat(datedRepeating.value.alarms.single().scheduledDate).isNull()
        assertThat(pausedOneShot.value.alarms.single().pause).isNull()
    }

    @Test
    fun `a malformed leftover on the wrong kind of alarm is dropped, not fatal`() {
        val repeating = BackupCodec.decode(alarmDocument("\"repeat_days\":31,\"scheduled_date\":\"2026-13-01\""))
        val oneShot = BackupCodec.decode(alarmDocument("\"pause_start\":\"2026-10-26\""))

        assertThat(repeating).isInstanceOf(BackupResult.Success::class.java)
        assertThat(oneShot).isInstanceOf(BackupResult.Success::class.java)
    }

    private fun alarmDocument(fields: String): String = minimalDocument(version = 2).replace(
        "\"alarms\": []",
        "\"alarms\": [{\"hour\":7,\"minute\":0,$fields}]",
    )

    @Test
    fun `an out-of-range hour rejects the whole file`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [ { "hour": 25, "minute": 0 } ],
              "timers": [],
              "worldClocks": [],
              "settings": {}
            }
        """.trimIndent()
        assertThat((BackupCodec.decode(json) as BackupResult.Failure).problem).isEqualTo(BackupProblem.INVALID_DATA)
    }

    @Test
    fun `an out-of-range minute rejects the whole file`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [ { "hour": 7, "minute": 60 } ],
              "timers": [],
              "worldClocks": [],
              "settings": {}
            }
        """.trimIndent()
        assertThat(BackupCodec.decode(json)).isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a non-IANA zone id rejects the whole file`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [],
              "timers": [],
              "worldClocks": [ { "zone_id": "Not/AZone" } ],
              "settings": {}
            }
        """.trimIndent()
        assertThat(BackupCodec.decode(json)).isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `a negative timer duration rejects the whole file`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [],
              "timers": [ { "duration_millis": -1 } ],
              "worldClocks": [],
              "settings": {}
            }
        """.trimIndent()
        assertThat(BackupCodec.decode(json)).isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `an unrecognised dismiss challenge degrades rather than rejecting`() {
        val json = """
            {
              "format": "betterclock-backup",
              "version": 1,
              "exportedAt": 0,
              "alarms": [ { "hour": 7, "minute": 0, "dismiss_challenge": "SOME_FUTURE_CHALLENGE" } ],
              "timers": [],
              "worldClocks": [],
              "settings": {}
            }
        """.trimIndent()
        val result = BackupCodec.decode(json)
        assertThat(result).isInstanceOf(BackupResult.Success::class.java)
        val content = (result as BackupResult.Success).value
        assertThat(content.alarms.single().dismissChallenge).isEqualTo(DismissChallenge.NONE)
    }

    @Test
    fun `a file without the volume-button setting keeps the volume keys as they were`() {
        val result = BackupCodec.decode(minimalDocument())
        val defaults = (result as BackupResult.Success).value.settings.defaults
        assertThat(defaults.volumeButtons).isEqualTo(VolumeButtonAction.CONTROL_VOLUME)
    }

    @Test
    fun `an unrecognised volume-button setting degrades rather than rejecting`() {
        val json = minimalDocument().replace(
            "\"settings\": {}",
            "\"settings\": {\"volume_buttons_while_ringing\": \"SOME_FUTURE_ACTION\"}",
        )
        val result = BackupCodec.decode(json)
        val defaults = (result as BackupResult.Success).value.settings.defaults
        assertThat(defaults.volumeButtons).isEqualTo(VolumeButtonAction.CONTROL_VOLUME)
    }

    @Test
    fun `out-of-range alarm overrides are clamped to what a picker offers`() {
        val json = minimalDocument().replace(
            "\"alarms\": []",
            "\"alarms\": [{\"hour\":7,\"minute\":0,\"snooze_minutes\":0," +
                "\"snooze_limit\":-5,\"volume_ramp_seconds\":100000}]",
        )
        val alarm = (BackupCodec.decode(json) as BackupResult.Success).value.alarms.single()
        assertThat(alarm.snoozeMinutes).isEqualTo(1)
        assertThat(alarm.snoozeLimit).isEqualTo(0)
        assertThat(alarm.volumeRampSeconds).isEqualTo(60)
    }

    @Test
    fun `timer durations are clamped to the setup range`() {
        val json = minimalDocument().replace(
            "\"timers\": []",
            "\"timers\": [{\"duration_millis\":0},{\"duration_millis\":${Long.MAX_VALUE}}]",
        )
        val timers = (BackupCodec.decode(json) as BackupResult.Success).value.timers
        assertThat(timers.map { it.duration }).containsExactly(TimerPresets.MIN, TimerPresets.MAX).inOrder()
    }

    @Test
    fun `a file without timer presets keeps the built-in ones`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.timerPresets).isEqualTo(TimerPresets.BUILT_IN)
    }

    @Test
    fun `a file from before bedtime existed carries no bedtime, so restoring it keeps the current one`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.bedtime).isNull()
    }

    @Test
    fun `out-of-range bedtime values are clamped rather than rejected`() {
        val json = minimalDocument().replace(
            "\"settings\": {}",
            "\"settings\": {\"bedtime\": {\"enabled\": true, \"bedtime_minutes\": 99999, " +
                "\"wake_minutes\": -5, \"days\": 255, \"reminder_minutes\": 999}}",
        )
        val bedtime = (BackupCodec.decode(json) as BackupResult.Success).value.settings.bedtime!!
        assertThat(bedtime.enabled).isTrue()
        assertThat(bedtime.bedtime).isEqualTo(TimeOfDay(23, 59))
        assertThat(bedtime.wakeTime).isEqualTo(TimeOfDay(0, 0))
        assertThat(bedtime.days).isEqualTo(RepeatDays.EVERY_DAY)
        assertThat(bedtime.reminderMinutes).isEqualTo(120)
    }

    @Test
    fun `a file from before silence after keeps the ten minutes it was made with`() {
        val defaults = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings.defaults
        assertThat(defaults.alarmSilenceAfterMinutes).isEqualTo(10)
        assertThat(defaults.timerSilenceAfterMinutes).isEqualTo(10)
    }

    @Test
    fun `silence after is written under its documented keys`() {
        val json = BackupCodec.encode(sampleContent())
        assertThat(json).contains("\"default_alarm_silence_after_minutes\": 25")
        assertThat(json).contains("\"default_timer_silence_after_minutes\": 0")
    }

    @Test
    fun `a file from before show-seconds existed keeps it off`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.worldClockSeconds).isFalse()
    }

    @Test
    fun `show-seconds is written under its preference key`() {
        assertThat(BackupCodec.encode(sampleContent())).contains("\"world_clock_show_seconds\": true")
    }

    @Test
    fun `a file from before the compact home clock keeps it off`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.compactHomeClock).isFalse()
    }

    @Test
    fun `a file from before the timer input setting keeps the keypad`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.timerInput).isEqualTo(TimerInput.KEYPAD)
    }

    @Test
    fun `the timer input is written under its preference key`() {
        assertThat(BackupCodec.encode(sampleContent())).contains("\"timer_input\": \"FIELDS\"")
    }

    @Test
    fun `the compact home clock is written under its preference key`() {
        assertThat(BackupCodec.encode(sampleContent())).contains("\"world_clock_compact_home\": true")
    }

    @Test
    fun `a file from before the automatic local clock keeps it on`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.defaults.automaticLocalClock).isTrue()
    }

    @Test
    fun `the automatic local clock is written under its on-disk key`() {
        assertThat(BackupCodec.encode(sampleContent())).contains("\"automatic_local_clock\": false")
    }

    @Test
    fun `legacy screen saver fields are ignored rather than rejecting`() {
        val json = minimalDocument().replace(
            "\"settings\": {}",
            "\"settings\": {\"screen_saver_style\": \"ANALOG\", \"screen_saver_night_mode\": true}",
        )
        val decoded = BackupCodec.decode(json)
        assertThat(decoded).isInstanceOf(BackupResult.Success::class.java)
    }

    @Test
    fun `missing or unknown design style falls back to MIUIX with liquid glass off`() {
        val defaults = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(defaults.designStyle).isEqualTo(DesignStyle.MIUIX)
        assertThat(defaults.liquidGlass).isFalse()

        val unknown = minimalDocument().replace(
            "\"settings\": {}",
            "\"settings\": {\"design_style\": \"RETRO\", \"liquid_glass\": true}",
        )
        val settings = (BackupCodec.decode(unknown) as BackupResult.Success).value.settings
        assertThat(settings.designStyle).isEqualTo(DesignStyle.MIUIX)
        assertThat(settings.liquidGlass).isTrue()
    }

    @Test
    fun `a file without the quick tile's duration keeps its default`() {
        val settings = (BackupCodec.decode(minimalDocument()) as BackupResult.Success).value.settings
        assertThat(settings.quickTileDuration).isEqualTo(QuickTimerWidgetSettings.DEFAULT)
    }

    @Test
    fun `a quick tile duration the tile cannot start falls back to its default`() {
        val json = minimalDocument().replace("\"settings\": {}", "\"settings\": {\"quick_tile_duration_millis\": 7200000}")
        val settings = (BackupCodec.decode(json) as BackupResult.Success).value.settings
        assertThat(settings.quickTileDuration).isEqualTo(QuickTimerWidgetSettings.DEFAULT)
    }

    @Test
    fun `an empty preset list is honoured as all removed`() {
        val json = minimalDocument().replace("\"settings\": {}", "\"settings\": {\"timer_presets\": []}")
        val settings = (BackupCodec.decode(json) as BackupResult.Success).value.settings
        assertThat(settings.timerPresets).isEmpty()
    }

    @Test
    fun `garbage text fails rather than throwing`() {
        assertThat(BackupCodec.decode("not json at all")).isInstanceOf(BackupResult.Failure::class.java)
    }

    @Test
    fun `oversized document is rejected before parsing`() {
        val result = BackupCodec.decode(" ".repeat(8 * 1024 * 1024 + 1))
        assertThat((result as BackupResult.Failure).problem).isEqualTo(BackupProblem.TOO_LARGE)
    }

    @Test
    fun `oversized alarm label is rejected`() {
        val json = minimalDocument().replace(
            "\"alarms\": []",
            "\"alarms\": [{\"hour\":7,\"minute\":0,\"label\":\"${"x".repeat(64 * 1024 + 1)}\"}]",
        )
        assertThat((BackupCodec.decode(json) as BackupResult.Failure).problem).isEqualTo(BackupProblem.TOO_LARGE)
    }

    private fun minimalDocument(
        extraTopLevel: String = "",
        format: String = "betterclock-backup",
        version: Int = 1,
    ): String = """
        {
          "format": "$format",
          "version": $version,
        $extraTopLevel
          "exportedAt": 0,
          "alarms": [],
          "timers": [],
          "worldClocks": [],
          "settings": {}
        }
    """.trimIndent()
}
