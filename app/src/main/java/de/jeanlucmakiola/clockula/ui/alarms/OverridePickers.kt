package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.floret.components.OptionPicker

/**
 * The five per-alarm overrides, each edited through a picker whose first option
 * is "App default".
 *
 * A stored value is *ternary* — absent, or a choice that happens to be `false`
 * or `0` — and a `Switch` cannot say "I have not chosen": toggling one would
 * silently turn "follows your default" into "explicitly on", with no way back
 * (M5 D16). Every option offered is inside `ClockPrefs`' own clamps, so
 * nothing chosen here can be clamped away on the next read.
 */
internal object OverrideOptions {
    val Vibrate: List<Boolean?> = listOf(null, true, false)

    val VolumeRampSeconds: List<Int?> = listOf(null, 0, 5, 15, 30, 60)

    val SnoozeMinutes: List<Int?> = listOf(null, 1, 5, 9, 10, 15, 20, 30)

    val SnoozeLimit: List<Int?> = listOf(null, 0, 1, 2, 3, 5, 10)

    val DismissChallenges: List<DismissChallenge?> =
        listOf(null, DismissChallenge.NONE, DismissChallenge.MATH, DismissChallenge.HOLD)
}

/** "App default (10 minutes)" while inherited, so the inheritance is visible in the row. */
@Composable
internal fun overrideSummary(inherited: Boolean, value: String): String =
    if (inherited) stringResource(R.string.override_app_default_value, value) else value

@Composable
internal fun vibrateText(on: Boolean): String =
    stringResource(if (on) R.string.value_on else R.string.value_off)

@Composable
internal fun volumeRampText(seconds: Int): String = if (seconds == 0) {
    stringResource(R.string.volume_ramp_none)
} else {
    pluralStringResource(R.plurals.volume_ramp_seconds, seconds, seconds)
}

@Composable
internal fun snoozeMinutesText(minutes: Int): String =
    pluralStringResource(R.plurals.snooze_minutes, minutes, minutes)

/** Zero is "No snoozing", never "unlimited": "0 means infinite" is a trap. */
@Composable
internal fun snoozeLimitText(limit: Int): String = if (limit == 0) {
    stringResource(R.string.snooze_limit_none)
} else {
    pluralStringResource(R.plurals.snooze_limit_times, limit, limit)
}

@Composable
internal fun challengeText(challenge: DismissChallenge): String = stringResource(
    when (challenge) {
        DismissChallenge.NONE -> R.string.challenge_none
        DismissChallenge.MATH -> R.string.challenge_math
        DismissChallenge.HOLD -> R.string.challenge_hold
    },
)

/** [SilenceAfter.NEVER] is "Never" in words, never "0 minutes". */
@Composable
internal fun silenceAfterText(minutes: Int): String = if (minutes == SilenceAfter.NEVER) {
    stringResource(R.string.silence_after_never)
} else {
    pluralStringResource(R.plurals.silence_after_minutes, minutes, minutes)
}

/**
 * "Silence after" is app-wide only (#17): no alarm or timer overrides it, so
 * this picker has no "App default" rung. A stored value no choice matches (a
 * backup can carry any minute up to the hard stop) is offered too, in its
 * place, so the picker always shows what is selected and can put it back.
 */
@Composable
internal fun SilenceAfterPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val finite = (SilenceAfter.CHOICES + selected).filter { it != SilenceAfter.NEVER }.distinct().sorted()
    OptionPicker(
        title = stringResource(R.string.settings_silence_after),
        options = finite + SilenceAfter.NEVER,
        selected = selected,
        label = { silenceAfterText(it) },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun VibratePicker(
    stored: Boolean?,
    default: Boolean,
    onSelect: (Boolean?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) = OverridePicker(
    title = stringResource(R.string.editor_vibrate),
    options = OverrideOptions.Vibrate,
    stored = stored,
    default = default,
    text = { vibrateText(it) },
    onSelect = onSelect,
    onDismiss = onDismiss,
    includeAppDefault = includeAppDefault,
)

@Composable
internal fun VolumeRampPicker(
    stored: Int?,
    default: Int,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) = OverridePicker(
    title = stringResource(R.string.editor_volume_ramp),
    options = OverrideOptions.VolumeRampSeconds,
    stored = stored,
    default = default,
    text = { volumeRampText(it) },
    onSelect = onSelect,
    onDismiss = onDismiss,
    includeAppDefault = includeAppDefault,
)

@Composable
internal fun SnoozeLengthPicker(
    stored: Int?,
    default: Int,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) = OverridePicker(
    title = stringResource(R.string.editor_snooze_length),
    options = OverrideOptions.SnoozeMinutes,
    stored = stored,
    default = default,
    text = { snoozeMinutesText(it) },
    onSelect = onSelect,
    onDismiss = onDismiss,
    includeAppDefault = includeAppDefault,
)

@Composable
internal fun SnoozeLimitPicker(
    stored: Int?,
    default: Int,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) = OverridePicker(
    title = stringResource(R.string.editor_snooze_limit),
    options = OverrideOptions.SnoozeLimit,
    stored = stored,
    default = default,
    text = { snoozeLimitText(it) },
    onSelect = onSelect,
    onDismiss = onDismiss,
    includeAppDefault = includeAppDefault,
)

@Composable
internal fun DismissChallengePicker(
    stored: DismissChallenge?,
    default: DismissChallenge,
    onSelect: (DismissChallenge?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) = OverridePicker(
    title = stringResource(R.string.editor_dismiss_challenge),
    options = OverrideOptions.DismissChallenges,
    stored = stored,
    default = default,
    text = { challengeText(it) },
    onSelect = onSelect,
    onDismiss = onDismiss,
    includeAppDefault = includeAppDefault,
)

/**
 * One shape for all five: the "App default" rung names what the default
 * currently is, so choosing to inherit is not choosing blind.
 *
 * [includeAppDefault] drops that rung for a caller with no higher-level
 * default to inherit from — the settings screen (M10), which edits the
 * default itself rather than an override of it. `stored` is then never null
 * in practice (there is nothing to fall back to), so the options list is
 * simply `options` without its leading `null`.
 */
@Composable
private fun <T : Any> OverridePicker(
    title: String,
    options: List<T?>,
    stored: T?,
    default: T,
    text: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    onDismiss: () -> Unit,
    includeAppDefault: Boolean = true,
) {
    OptionPicker(
        title = title,
        options = if (includeAppDefault) options else options.filterNotNull(),
        selected = stored,
        label = { option ->
            if (option == null) {
                stringResource(R.string.override_app_default_value, text(default))
            } else {
                text(option)
            }
        },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}
