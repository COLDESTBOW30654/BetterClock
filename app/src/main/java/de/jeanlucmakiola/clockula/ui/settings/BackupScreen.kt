package de.jeanlucmakiola.clockula.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveBusyIndicator
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.backup.BackupProblem
import de.jeanlucmakiola.floret.components.Position
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHost as MiuixSnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState as MiuixSnackbarHostState

@Composable
fun BackupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    val miuixSnackbarHost = remember { MiuixSnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingImportUri by rememberSaveable { mutableStateOf<String?>(null) }

    val pickExportFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> viewModel.onExportFolderPicked(uri?.toString()) }

    val pickImportFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) pendingImportUri = uri.toString() }

    val exportSucceeded = stringResource(R.string.settings_backup_export_succeeded)
    val exportFailed = stringResource(R.string.settings_backup_export_failed)
    val importSucceeded = stringResource(R.string.settings_backup_import_succeeded)
    val importFailed = BackupProblem.entries.associateWith { stringResource(it.messageRes()) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                BackupEvent.ExportSucceeded -> exportSucceeded
                BackupEvent.ExportFailed -> exportFailed
                BackupEvent.ImportSucceeded -> importSucceeded
                is BackupEvent.ImportFailed -> importFailed.getValue(event.problem)
            }
            scope.launch {
                if (isMiuix) miuixSnackbarHost.showSnackbar(message) else snackbarHost.showSnackbar(message)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AdaptiveSubScaffold(
            title = stringResource(R.string.settings_backup_title),
            onBack = onBack,
        ) {
            AdaptiveSectionHeader(stringResource(R.string.settings_backup_section))
            AdaptiveGroupCard {
                AdaptiveRow(
                    title = stringResource(R.string.settings_backup_export),
                    summary = stringResource(R.string.settings_backup_export_summary),
                    position = Position.Top,
                    leading = {
                        Box(Modifier.padding(end = 12.dp)) {
                            AdaptiveIcon(AppIcons.cloudUpload(), contentDescription = null)
                        }
                    },
                    dimmed = busy,
                    showArrow = true,
                    onClick = { if (!busy) pickExportFolder.launch(null) },
                )
                AdaptiveRow(
                    title = stringResource(R.string.settings_backup_import),
                    summary = stringResource(R.string.settings_backup_import_summary),
                    position = Position.Bottom,
                    leading = {
                        Box(Modifier.padding(end = 12.dp)) {
                            AdaptiveIcon(AppIcons.cloudDownload(), contentDescription = null)
                        }
                    },
                    dimmed = busy,
                    showArrow = true,
                    onClick = { if (!busy) pickImportFile.launch(arrayOf("application/json", "*/*")) },
                )
            }

            if (busy) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdaptiveBusyIndicator()
                }
            }
        }

        if (isMiuix) {
            MiuixSnackbarHost(
                state = miuixSnackbarHost,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
            )
        } else {
            SnackbarHost(
                hostState = snackbarHost,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
            ) { Snackbar(it) }
        }
    }

    pendingImportUri?.let { uri ->
        AdaptiveDialog(
            show = true,
            title = stringResource(R.string.settings_backup_import_confirm_title),
            summary = stringResource(R.string.settings_backup_import_confirm_message),
            onDismissRequest = { pendingImportUri = null },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(R.string.settings_backup_import_confirm_action),
                    primary = true,
                    onClick = {
                        viewModel.onImportFilePicked(uri)
                        pendingImportUri = null
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { pendingImportUri = null },
                )
            },
        )
    }
}

private fun BackupProblem.messageRes(): Int = when (this) {
    BackupProblem.NOT_A_BACKUP -> R.string.settings_backup_import_failed_not_backup
    BackupProblem.NEWER_VERSION -> R.string.settings_backup_import_failed_newer
    BackupProblem.INVALID_DATA -> R.string.settings_backup_import_failed_invalid
    BackupProblem.TOO_LARGE -> R.string.settings_backup_import_failed_too_large
    BackupProblem.UNREADABLE -> R.string.settings_backup_import_failed_unreadable
    BackupProblem.NOT_APPLIED -> R.string.settings_backup_import_failed
}
