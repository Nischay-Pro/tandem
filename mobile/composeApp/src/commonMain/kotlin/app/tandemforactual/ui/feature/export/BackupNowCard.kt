@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.AutomaticBackups
import app.tandemforactual.ui.core.session.automaticBackupSummary
import app.tandemforactual.ui.core.session.staleBackupNote
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.backupLog
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.rowJumpTarget
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_last
import app.tandemforactual.ui.generated.resources.backup_none_yet
import app.tandemforactual.ui.generated.resources.backup_not_encrypted
import app.tandemforactual.ui.generated.resources.backup_now
import app.tandemforactual.ui.generated.resources.session_backup_choose_folder
import app.tandemforactual.ui.generated.resources.session_backup_paused_passphrase
import app.tandemforactual.ui.generated.resources.setup_encrypted
import com.composables.icons.lucide.DatabaseBackup
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** When the last backup was made, whether backups are encrypted, any automatic backup problem, and Back up now. */
@Composable
internal fun BackupNowCard(
    state: AppState,
    encryption: BackupEncryption,
    backingUp: Boolean,
    onBackUp: () -> Unit,
) {
    SurfaceCard {
        ListRow(
            lastBackupDate(state)?.let { stringResource(Res.string.backup_last, formatLiveDate(it)) }
                ?: stringResource(Res.string.backup_none_yet),
            listOfNotNull(
                stringResource(if (encryption.on) Res.string.setup_encrypted else Res.string.backup_not_encrypted),
                automaticBackupProblem(state, encryption)?.resolve(),
                if (state.automaticBackup.enabled) {
                    staleBackupNote(state.automaticBackupResult) { formatLiveDate(platformIsoDateAtEpochMilliseconds(it)) }?.resolve()
                } else {
                    null
                },
            ).joinToString(" · "),
            leading = RowLeading.Icon(Lucide.History),
            options = ListRowOptions(showChevron = false),
        )
        TandemActionButton(
            stringResource(Res.string.backup_now),
            TandemActionButtonTone.PRIMARY,
            Modifier
                .rowJumpTarget(stringResource(Res.string.backup_now))
                .fillMaxWidth()
                .padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.large),
            icon = Lucide.DatabaseBackup,
            loading = backingUp,
            onClick = onBackUp,
        )
    }
}

/** The newer of the last Back up now and the last automatic backup, as an ISO date. */
internal fun lastBackupDate(state: AppState): String? =
    listOfNotNull(state.backupLog.sharedOn, state.automaticBackupLastRun?.let(::platformIsoDateAtEpochMilliseconds)).maxOrNull()

/** Why automatic backups aren't running or what they're waiting for, in a few words, or null while they're fine or off. */
internal fun automaticBackupProblem(
    state: AppState,
    encryption: BackupEncryption,
): UiText? {
    val settings = state.automaticBackup
    val result = state.automaticBackupResult
    return when {
        !settings.enabled -> {
            null
        }

        AutomaticBackups.needsPassphrase(encryption.budgetEncrypted, encryption.hasPassphrase) -> {
            uiText(Res.string.session_backup_paused_passphrase)
        }

        settings.folder == null && settings.webDavUrl == null -> {
            uiText(Res.string.session_backup_choose_folder)
        }

        result?.problem != null || result?.waiting?.isNotEmpty() == true -> {
            automaticBackupSummary(settings, null, result)
        }

        else -> {
            null
        }
    }
}
