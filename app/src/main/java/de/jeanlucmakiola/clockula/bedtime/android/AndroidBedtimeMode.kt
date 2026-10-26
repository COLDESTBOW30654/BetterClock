package de.jeanlucmakiola.clockula.bedtime.android

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.Condition
import android.service.notification.ZenDeviceEffects
import android.service.notification.ZenPolicy
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.bedtime.BedtimeMode
import de.jeanlucmakiola.clockula.bedtime.InstallOutcome
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clockula's one automatic zen rule. On Android 15 and later it is a mode in
 * Settings › Modes, typed as a time schedule, under Clockula's name and icon,
 * carrying the screen effects the user picked. On Android 10 to 14 it is a
 * plain Do Not Disturb schedule rule.
 *
 * Digital Wellbeing's own Bedtime mode is off limits: the platform refuses
 * `TYPE_BEDTIME` from any package but the system's wellbeing app, and no app
 * can read its schedule. This is a separate mode next to it.
 *
 * **Alarms always get through.** The rule's [ZenPolicy] allows alarms (and
 * media, for a sleep sound) and leaves everything else to the device's own Do
 * Not Disturb defaults. A rule needs an owner service or a configuration
 * activity; [MainActivity] is the latter, and it opens the bedtime screen when
 * Settings opens it for the rule. It is already exported, so no new
 * component is exposed for this.
 *
 * Nothing is stored about the rule. [NotificationManager.getAutomaticZenRules]
 * lists only this app's own rules, and the condition id tells Clockula's apart,
 * so a reinstall, a cleared app or a restore onto another device finds or
 * recreates it without a stale id. Every call is guarded: a revoked access or
 * an OEM quirk costs the mode, never the caller.
 */
@Singleton
class AndroidBedtimeMode @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BedtimeMode {

    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    private val conditionId: Uri = Uri.Builder()
        .scheme(Condition.SCHEME)
        .authority(context.packageName)
        .appendPath("bedtime")
        .build()

    override val supportsEffects: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    override fun hasAccess(): Boolean = guarded(false) { manager.isNotificationPolicyAccessGranted }

    override fun install(settings: BedtimeSettings, refresh: Boolean): InstallOutcome =
        guarded(InstallOutcome.FAILED) {
            val ours = ownRules()
            // Only ever one. A second (two passes racing on another process,
            // say) is removed rather than left to fight the first.
            ours.keys.drop(1).forEach(manager::removeAutomaticZenRule)
            val existing = ours.entries.firstOrNull()
            if (existing == null) {
                manager.addAutomaticZenRule(rule(settings, enabled = true))
                return@guarded InstallOutcome.CREATED
            }
            if (refresh) {
                // Keeps what the user set for the rule in Settings: its on/off
                // switch (a change here must not re-enable a rule they
                // disabled) and who may interrupt, which Android 10 to 14
                // would otherwise overwrite. Android 15 keeps both itself.
                manager.updateAutomaticZenRule(
                    existing.key,
                    rule(settings, enabled = existing.value.isEnabled, kept = existing.value.zenPolicy),
                )
                return@guarded InstallOutcome.UPDATED
            }
            InstallOutcome.UNCHANGED
        }

    override fun setActive(active: Boolean): Boolean =
        guarded(false) {
            val id = ownRules().keys.firstOrNull() ?: return@guarded false
            val state = if (active) Condition.STATE_TRUE else Condition.STATE_FALSE
            val summary = context.getString(R.string.bedtime_mode_name)
            val condition = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // A schedule's own transition, so Android 15 keeps a user's manual
                // override of the mode until the schedule's next one.
                Condition(conditionId, summary, state, Condition.SOURCE_SCHEDULE)
            } else {
                Condition(conditionId, summary, state)
            }
            manager.setAutomaticZenRuleState(id, condition)
            true
        }

    override fun uninstall(): Boolean =
        guarded(false) {
            ownRules().keys.forEach(manager::removeAutomaticZenRule)
            true
        }

    override fun ruleId(): String? = guarded(null) { ownRules().keys.firstOrNull() }

    private fun ownRules(): Map<String, AutomaticZenRule> =
        manager.automaticZenRules.filterValues { it.conditionId == conditionId }

    /**
     * [kept] is the existing rule's policy, reused as long as it lets alarms
     * through: a user's edit in Settings survives, and an edit that blocked
     * alarms is the one thing replaced.
     */
    private fun rule(settings: BedtimeSettings, enabled: Boolean, kept: ZenPolicy? = null): AutomaticZenRule {
        val name = context.getString(R.string.bedtime_mode_name)
        val configuration = ComponentName(context, MainActivity::class.java)
        val policy = kept?.takeIf { it.priorityCategoryAlarms == ZenPolicy.STATE_ALLOW }
            ?: ZenPolicy.Builder()
                .allowAlarms(true)
                .allowMedia(true)
                .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            modeRule(name, configuration, policy, settings, enabled)
        } else {
            AutomaticZenRule(
                name,
                null,
                configuration,
                conditionId,
                policy,
                NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                enabled,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun modeRule(
        name: String,
        configuration: ComponentName,
        policy: ZenPolicy,
        settings: BedtimeSettings,
        enabled: Boolean,
    ): AutomaticZenRule = AutomaticZenRule.Builder(name, conditionId)
        .setType(AutomaticZenRule.TYPE_SCHEDULE_TIME)
        .setConfigurationActivity(configuration)
        .setZenPolicy(policy)
        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        .setDeviceEffects(
            ZenDeviceEffects.Builder()
                .setShouldDisplayGrayscale(settings.effects.grayscale)
                .setShouldDimWallpaper(settings.effects.dimWallpaper)
                .setShouldUseNightMode(settings.effects.darkTheme)
                .setShouldSuppressAmbientDisplay(settings.effects.hideAlwaysOnDisplay)
                .build(),
        )
        .setTriggerDescription(
            context.getString(
                R.string.bedtime_mode_trigger,
                formatTime(settings.bedtime),
                formatTime(settings.wakeTime),
            ),
        )
        .setIconResId(R.drawable.ic_bedtime)
        .setManualInvocationAllowed(true)
        .setEnabled(enabled)
        .build()

    private fun formatTime(time: TimeOfDay): String = formatBedtimeTime(context, LocalTime.of(time.hour, time.minute))

    private inline fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (_: RuntimeException) {
        fallback
    }
}
