@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.FieldErrorMessage
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_fact_budget_size
import app.tandemforactual.ui.generated.resources.backup_fact_extras
import app.tandemforactual.ui.generated.resources.backup_fact_file
import app.tandemforactual.ui.generated.resources.backup_fact_made_on
import app.tandemforactual.ui.generated.resources.backup_fact_not_named
import app.tandemforactual.ui.generated.resources.backup_not_encrypted
import app.tandemforactual.ui.generated.resources.backup_restore_as_new
import app.tandemforactual.ui.generated.resources.backup_restore_as_new_action
import app.tandemforactual.ui.generated.resources.backup_restore_as_new_detail
import app.tandemforactual.ui.generated.resources.backup_restore_extras_action
import app.tandemforactual.ui.generated.resources.backup_restore_extras_only
import app.tandemforactual.ui.generated.resources.backup_restore_extras_only_detail
import app.tandemforactual.ui.generated.resources.backup_restore_no_local_replace
import app.tandemforactual.ui.generated.resources.backup_restore_title
import app.tandemforactual.ui.generated.resources.backup_size_kb
import app.tandemforactual.ui.generated.resources.backup_size_mb
import app.tandemforactual.ui.generated.resources.nav_budget
import app.tandemforactual.ui.generated.resources.setup_budget_encryption_password
import app.tandemforactual.ui.generated.resources.setup_encrypted
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Shows what an opened backup holds and where it can go, and restores it only when its button is pressed. */
@Composable
internal fun RestoreBackupSheet(
    flow: BackupFlow,
    currentBudget: String,
) {
    val pending = flow.pendingRestore
    val shown = remember { arrayOfNulls<OpenedBackup.Contents>(1) }
    if (pending != null) shown[0] = pending
    var password by remember(pending) { mutableStateOf("") }
    TandemChoiceDialog(visible = pending != null, onDismissRequest = flow::cancelRestore) {
        val backup = shown[0] ?: return@TandemChoiceDialog
        val newBudget = flow.restoreTarget == RestoreTarget.NEW_BUDGET && backup.database != null
        val canRestore = !(newBudget && flow.needsBudgetPassword && password.isEmpty())
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(Res.string.backup_restore_title),
                    onClose = flow::cancelRestore,
                    enabled = !flow.restoring,
                    leadingIcon = Lucide.ArchiveRestore,
                )
            },
            actions = {
                BodyText(flow.restoreMessage(backup).resolve())
                TandemActionButton(
                    stringResource(if (newBudget) Res.string.backup_restore_as_new_action else Res.string.backup_restore_extras_action),
                    if (newBudget) TandemActionButtonTone.PRIMARY else TandemActionButtonTone.DESTRUCTIVE,
                    Modifier.fillMaxWidth(),
                    enabled = canRestore,
                    loading = flow.restoring,
                ) { flow.confirmRestore(password) }
            },
        ) {
            BackupFacts(backup, flow.openedWithPassphrase)
            if (backup.database != null) {
                ChoiceRow(
                    stringResource(Res.string.backup_restore_as_new),
                    stringResource(Res.string.backup_restore_as_new_detail),
                    selected = flow.restoreTarget == RestoreTarget.NEW_BUDGET,
                ) { if (!flow.restoring) flow.restoreTarget = RestoreTarget.NEW_BUDGET }
            }
            if (backup.extras.isNotEmpty()) {
                ChoiceRow(
                    stringResource(Res.string.backup_restore_extras_only),
                    stringResource(Res.string.backup_restore_extras_only_detail, currentBudget),
                    selected = flow.restoreTarget == RestoreTarget.EXTRAS_ONLY,
                ) { if (!flow.restoring) flow.restoreTarget = RestoreTarget.EXTRAS_ONLY }
            }
            if (backup.database != null) {
                BodyText(stringResource(Res.string.backup_restore_no_local_replace))
            }
            if (newBudget && flow.needsBudgetPassword) {
                TextFieldCard(
                    stringResource(Res.string.setup_budget_encryption_password),
                    password,
                    { password = it },
                    TextFieldOptions(isSecret = true, onSubmit = { if (canRestore && !flow.restoring) flow.confirmRestore(password) }),
                )
            }
            FieldErrorMessage(flow.restoreError?.resolve())
        }
    }
}

@Composable
private fun BackupFacts(
    backup: OpenedBackup.Contents,
    encryptedFile: Boolean,
) {
    val made = backup.createdOn?.let(::formatLiveDate) ?: backup.exportedAt?.let(::platformFormatDateAtEpochMilliseconds)
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        backup.database?.let {
            Fact(stringResource(Res.string.nav_budget), backup.budgetName ?: stringResource(Res.string.backup_fact_not_named))
            Fact(stringResource(Res.string.backup_fact_budget_size), fileSize(it.size).resolve())
        }
        made?.let { Fact(stringResource(Res.string.backup_fact_made_on), it) }
        Fact(stringResource(Res.string.backup_fact_extras), formatInteger(backup.extras.size))
        Fact(
            stringResource(Res.string.backup_fact_file),
            stringResource(if (encryptedFile) Res.string.setup_encrypted else Res.string.backup_not_encrypted),
        )
    }
}

@Composable
private fun Fact(
    label: String,
    value: String,
) {
    val palette = tandemPalette
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        Text(label, Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.body)
        Text(value, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
    }
}

/** A file size in KB below a megabyte, otherwise in MB to one decimal place. */
internal fun fileSize(bytes: Int): UiText {
    if (bytes < MEGABYTE) return uiText(Res.string.backup_size_kb, formatInteger((bytes + KILOBYTE - 1) / KILOBYTE))
    val tenths = bytes.toLong() * 10 / MEGABYTE
    return uiText(Res.string.backup_size_mb, "${tenths / 10}.${tenths % 10}")
}

private const val KILOBYTE = 1024
private const val MEGABYTE = 1024 * 1024
