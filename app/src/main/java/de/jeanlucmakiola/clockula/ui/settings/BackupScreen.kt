package de.jeanlucmakiola.clockula.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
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
import de.jeanlucmakiola.clockula.data.backup.BackupProblem
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.Position
import kotlinx.coroutines.launch

/**
 * Export writes a fresh `clockula-backup-v1.json` into a folder the user
 * picks; import reads one back after an explicit confirmation, since it
 * **replaces** every alarm, timer and world clock rather than merging
 * (`docs/BACKUP.md`).
 */
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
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
            scope.launch { snackbarHost.showSnackbar(message) }
        }
    }

    CollapsingScaffold(
        title = stringResource(R.string.settings_backup_title),
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHost) { Snackbar(it) } },
    ) {
        GroupedSectionHeader(stringResource(R.string.settings_backup_section))
        GroupedRow(
            title = stringResource(R.string.settings_backup_export),
            summary = stringResource(R.string.settings_backup_export_summary),
            position = Position.Top,
            leading = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
            dimmed = busy,
            onClick = { if (!busy) pickExportFolder.launch(null) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_backup_import),
            summary = stringResource(R.string.settings_backup_import_summary),
            position = Position.Bottom,
            leading = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
            dimmed = busy,
            onClick = { if (!busy) pickImportFile.launch(arrayOf("application/json", "*/*")) },
        )

        if (busy) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = GroupedListInset, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator()
            }
        }
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(stringResource(R.string.settings_backup_import_confirm_title)) },
            text = { Text(stringResource(R.string.settings_backup_import_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onImportFilePicked(uri)
                        pendingImportUri = null
                    },
                ) {
                    Text(stringResource(R.string.settings_backup_import_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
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
