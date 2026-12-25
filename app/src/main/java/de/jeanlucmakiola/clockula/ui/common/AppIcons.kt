package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Alarm
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Location
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Redo
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Stopwatch
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Timer
import top.yukonga.miuix.kmp.icon.extended.Translate
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.icon.extended.Update
import top.yukonga.miuix.kmp.icon.extended.UploadCloud
import top.yukonga.miuix.kmp.icon.extended.WorldClock

/**
 * 统一图标门面：
 * - `Miuix` 模式全部使用 `MiuixIcons`（选中态 `Demibold`、常规态 `Regular`）及等线宽 HyperOS 自绘矢量 Drawable，
 *   确保零 Material Icons 混入。
 * - `MD3` 模式沿用原有 `Icons.Rounded` / `Icons.Outlined` / `Icons.Filled`。
 */
internal object AppIcons {

    @Composable
    private fun isMiuix(): Boolean = LocalDesignStyle.current == DesignStyle.MIUIX

    @Composable
    fun add(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Add else Icons.Rounded.Add

    @Composable
    fun alarm(selected: Boolean = true): ImageVector = if (isMiuix()) {
        if (selected) MiuixIcons.Demibold.Alarm else MiuixIcons.Regular.Alarm
    } else {
        if (selected) Icons.Rounded.Alarm else Icons.Outlined.Alarm
    }

    @Composable
    fun alarmSettings(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Alarm else Icons.Filled.Alarm

    @Composable
    fun alarmOff(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_alarm_off)
    } else {
        Icons.Rounded.AlarmOff
    }

    @Composable
    fun arrowBack(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Back else Icons.AutoMirrored.Rounded.ArrowBack

    @Composable
    fun arrowDown(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_arrow_down)
    } else {
        Icons.Rounded.ArrowDownward
    }

    @Composable
    fun arrowUp(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_arrow_up)
    } else {
        Icons.Rounded.ArrowUpward
    }

    @Composable
    fun backspace(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_backspace)
    } else {
        Icons.Rounded.Backspace
    }

    @Composable
    fun backup(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Backup else Icons.Filled.Backup

    @Composable
    fun bedtime(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_bedtime)
    } else {
        Icons.Filled.Bedtime
    }

    @Composable
    fun bugReport(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_bug_report)
    } else {
        Icons.Filled.BugReport
    }

    @Composable
    fun calendarMonth(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_calendar_month)
    } else {
        Icons.Rounded.CalendarMonth
    }

    @Composable
    fun check(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Ok else Icons.Rounded.Check

    @Composable
    fun checkCircle(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_check_circle)
    } else {
        Icons.Rounded.CheckCircle
    }

    @Composable
    fun chevronRight(): ImageVector = if (isMiuix()) {
        MiuixIcons.Regular.ChevronForward
    } else {
        Icons.AutoMirrored.Rounded.KeyboardArrowRight
    }

    @Composable
    fun chevronRightCompact(): ImageVector = if (isMiuix()) {
        MiuixIcons.Regular.ChevronForward
    } else {
        Icons.Rounded.ChevronRight
    }

    @Composable
    fun close(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Close else Icons.Rounded.Close

    @Composable
    fun cloudDownload(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Download else Icons.Rounded.CloudDownload

    @Composable
    fun cloudUpload(): ImageVector = if (isMiuix()) MiuixIcons.Regular.UploadCloud else Icons.Rounded.CloudUpload

    @Composable
    fun copy(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Copy else Icons.Rounded.ContentCopy

    @Composable
    fun delete(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Delete else Icons.Rounded.Delete

    @Composable
    fun deleteOutline(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Delete else Icons.Outlined.Delete

    @Composable
    fun doNotDisturb(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_do_not_disturb)
    } else {
        Icons.Rounded.DoNotDisturbOn
    }

    @Composable
    fun dragHandle(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_drag_handle)
    } else {
        Icons.Rounded.DragHandle
    }

    @Composable
    fun edit(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Edit else Icons.Rounded.Edit

    @Composable
    fun error(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_error)
    } else {
        Icons.Rounded.Error
    }

    @Composable
    fun gavel(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_gavel)
    } else {
        Icons.Filled.Gavel
    }

    @Composable
    fun healthSafety(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_health_safety)
    } else {
        Icons.Filled.HealthAndSafety
    }

    @Composable
    fun history(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Recent else Icons.Filled.History

    @Composable
    fun home(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Home else Icons.Rounded.Home

    @Composable
    fun language(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Translate else Icons.Filled.Language

    @Composable
    fun link(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Link else Icons.Rounded.Link

    @Composable
    fun location(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Location else Icons.Rounded.NearMe

    @Composable
    fun moreVert(): ImageVector = if (isMiuix()) MiuixIcons.Regular.More else Icons.Rounded.MoreVert

    @Composable
    fun output(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_output)
    } else {
        Icons.Rounded.Output
    }

    @Composable
    fun palette(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Theme else Icons.Filled.Palette

    @Composable
    fun pause(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Pause else Icons.Rounded.Pause

    @Composable
    fun play(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Play else Icons.Rounded.PlayArrow

    @Composable
    fun privacyTip(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_privacy_tip)
    } else {
        Icons.Filled.PrivacyTip
    }

    @Composable
    fun redo(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Redo else Icons.Rounded.Redo

    @Composable
    fun search(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Search else Icons.Rounded.Search

    @Composable
    fun settings(selected: Boolean = false): ImageVector = if (isMiuix()) {
        if (selected) MiuixIcons.Demibold.Settings else MiuixIcons.Regular.Settings
    } else {
        if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    }

    @Composable
    fun stop(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_stop)
    } else {
        Icons.Rounded.Stop
    }

    @Composable
    fun stopwatch(selected: Boolean = true): ImageVector = if (isMiuix()) {
        if (selected) MiuixIcons.Demibold.Stopwatch else MiuixIcons.Regular.Stopwatch
    } else {
        if (selected) Icons.Rounded.Timer else Icons.Outlined.Timer
    }

    @Composable
    fun sync(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Refresh else Icons.Rounded.Sync

    @Composable
    fun systemUpdate(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Update else Icons.Filled.SystemUpdate

    @Composable
    fun timer(selected: Boolean = true): ImageVector = if (isMiuix()) {
        if (selected) MiuixIcons.Demibold.Timer else MiuixIcons.Regular.Timer
    } else {
        if (selected) Icons.Rounded.HourglassEmpty else Icons.Outlined.HourglassEmpty
    }

    @Composable
    fun timerSettings(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Timer else Icons.Filled.Timer

    @Composable
    fun undo(): ImageVector = if (isMiuix()) MiuixIcons.Regular.Undo else Icons.Rounded.Undo

    @Composable
    fun warning(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_warning)
    } else {
        Icons.Rounded.Warning
    }

    @Composable
    fun worldClock(selected: Boolean = true): ImageVector = if (isMiuix()) {
        if (selected) MiuixIcons.Demibold.WorldClock else MiuixIcons.Regular.WorldClock
    } else {
        if (selected) Icons.Rounded.Public else Icons.Outlined.Public
    }

    @Composable
    fun worldClockSettings(): ImageVector = if (isMiuix()) MiuixIcons.Regular.WorldClock else Icons.Filled.Public

    @Composable
    fun ruleBlocks(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_rule_blocks)
    } else {
        Icons.Rounded.Extension
    }

    @Composable
    fun canvas2d(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_canvas_2d)
    } else {
        Icons.Rounded.ViewQuilt
    }

    @Composable
    fun sandbox(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_sandbox)
    } else {
        Icons.Rounded.Science
    }

    @Composable
    fun variable(): ImageVector = if (isMiuix()) {
        ImageVector.vectorResource(R.drawable.ic_miuix_variable)
    } else {
        Icons.Rounded.DataObject
    }
}
