@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.CSV_MIME_TYPE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.rememberFileSharer
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.RestoreProgress
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_copying_progress
import app.tandemforactual.ui.generated.resources.backup_intro
import app.tandemforactual.ui.generated.resources.backup_restore_from_file
import app.tandemforactual.ui.generated.resources.backup_restore_from_file_detail
import app.tandemforactual.ui.generated.resources.backup_restore_running
import app.tandemforactual.ui.generated.resources.backup_restore_section
import app.tandemforactual.ui.generated.resources.export_csv_action
import app.tandemforactual.ui.generated.resources.export_csv_detail
import app.tandemforactual.ui.generated.resources.export_csv_row
import app.tandemforactual.ui.generated.resources.export_csv_row_detail
import app.tandemforactual.ui.generated.resources.export_csv_title
import app.tandemforactual.ui.generated.resources.export_failed
import app.tandemforactual.ui.generated.resources.export_section
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Backs up the budget with its Tandem extras, now or on a schedule, restores from a backup, and exports CSV. */
@Composable
internal fun ExportScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    openBudget: (BudgetCatalogItem) -> Unit,
) {
    val share = rememberFileSharer()
    var message by remember { mutableStateOf<Pair<UiText, InlineMessageKind>?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val encryption = rememberBackupEncryption(LocalBackupSecrets.current, state.selectedBudgetEncrypted)
    val backup = rememberBackupFlow(state, mobileSession, encryption, share, { message = it }, openBudget)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        InlineMessage(stringResource(Res.string.backup_intro), InlineMessageKind.INFO)
        message?.let { (text, kind) -> InlineMessage(text.resolve(), kind, onDismiss = { message = null }) }
        BackupNowCard(state, encryption, backup.backingUp, backup::backUpNow)
        AutomaticBackupsSection(state, mobileSession.preferencesStore, encryption)
        BackupEncryptionSection(encryption)
        SectionCard(stringResource(Res.string.backup_restore_section)) {
            val busy = backup.opening || backup.copying != null || mobileSession.pickedBackup.restoring != null
            ListRow(
                stringResource(Res.string.backup_restore_from_file),
                stringResource(Res.string.backup_restore_from_file_detail),
                leading = RowLeading.Icon(Lucide.ArchiveRestore),
                onClick = backup.pick.takeUnless { busy },
                trailingContent =
                    if (backup.opening) {
                        { TandemLoadingIndicator(Modifier.size(TandemIconSize.small), tandemPalette.accent, 2.dp) }
                    } else {
                        null
                    },
            )
            mobileSession.pickedBackup.restoring?.let { RestoringRow(it) }
            backup.copying?.let { copying ->
                BackupCopyingRow(copying) {
                    copying.cancelled = true
                    backup.copying = null
                }
            }
        }
        SectionCard(stringResource(Res.string.export_section)) {
            ListRow(
                stringResource(Res.string.export_csv_row),
                stringResource(Res.string.export_csv_row_detail),
                leading = RowLeading.Icon(Lucide.FileSpreadsheet),
                onClick = { exporting = true },
            )
        }
    }
    ExportCsvDialog(exporting, state, mobileSession, share, onDone = { exporting = false }) { message = it }
    BackupPassphraseDialog(backup.askingPassphrase, backup.error, backup.opening, backup.passphraseAgain, backup::dismiss, backup::submit)
    RestoreBackupSheet(backup, state.selectedBudget)
}

@Composable
internal fun RestoringRow(progress: RestoreProgress) {
    ListRow(
        stringResource(Res.string.backup_restore_running),
        leading = RowLeading.Icon(Lucide.ArchiveRestore),
        subtitleContent =
            progress.total.takeIf { it > 0 }?.let { total ->
                {
                    RowProgress(
                        stringResource(Res.string.backup_copying_progress, formatInteger(progress.saved), formatInteger(total)),
                        progress.saved.toFloat() / total,
                    )
                }
            },
        trailingContent =
            if (progress.total == 0) {
                { TandemLoadingIndicator(Modifier.size(TandemIconSize.small), tandemPalette.accent, 2.dp) }
            } else {
                null
            },
    )
}

/** Picks a period and shares its transactions as a CSV file. */
@Composable
private fun ExportCsvDialog(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    share: (String, String, ByteArray) -> Unit,
    onDone: () -> Unit,
    report: (Pair<UiText, InlineMessageKind>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var range by rememberSaveable { mutableStateOf(ExportRange.YEAR) }
    var working by remember { mutableStateOf(false) }
    val today = platformTodayIsoDate()
    TandemChoiceDialog(visible = visible, onDismissRequest = onDone) {
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.export_csv_title), onClose = onDone)
            },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.export_csv_action),
                    onClick = {
                        val (from, to) = exportRangeDates(range, today)
                        working = true
                        scope.launch {
                            val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                            val csv = mobileSession.insights.exportTransactions(state.selectedBudgetId, from, to, password)
                            working = false
                            onDone()
                            csv
                                .onSuccess {
                                    share(
                                        exportFileName(state.selectedBudget, range, today),
                                        CSV_MIME_TYPE,
                                        it.encodeToByteArray(),
                                    )
                                }.onFailure { report(csvExportFailure(it) to InlineMessageKind.ERROR) }
                        }
                    },
                    loading = working,
                )
            },
        ) {
            BodyText(stringResource(Res.string.export_csv_detail))
            WrappingFilterPills(ExportRange.entries.map { it to stringResource(it.label) }, range, { range = it })
        }
    }
}

private fun csvExportFailure(error: Throwable): UiText = backupFailure(error, uiText(Res.string.export_failed))
