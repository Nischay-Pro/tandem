package app.tandemforactual.ui

import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.data.planning.UnpackedDatabase
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.BackupFlow
import kotlin.io.path.createTempFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

/** A backup flow over an open budget, for the tests of what it restores. */
internal abstract class PlanningBackupFlowTest {
    protected val home =
        AppState().apply {
            selectedBudgetId = "b1"
            selectedBudget = "Home"
        }

    protected fun flow(
        session: TandemMobileSession,
        scope: CoroutineScope,
        reports: MutableList<Pair<UiText, InlineMessageKind>>,
        uploads: Boolean = false,
        unpack: suspend (OpenedBackup.Contents, String?, (String) -> Unit) -> UnpackedDatabase = { backup, passphrase, made ->
            BackupArchive
                .unpackDatabase(checkNotNull(backup.backupPath), passphrase, BackupIntake.temporaryDirectory, backup.databaseSize)
                .also { if (it is UnpackedDatabase.Ready) made(it.path) }
        },
        held: HeldBackup = session.pickedBackup,
        restoreBudget: suspend (
            OpenedBackup.Contents,
            String,
            String,
            String?,
        ) -> RestoredBudget = { _, _, _, _ -> error("Not restoring a budget") },
    ) = BackupFlow(
        home,
        session,
        scope,
        BackupEncryption(
            BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore()),
            false,
        ),
        { _, _, _ -> },
        {
            reports += it
        },
        lasting = scope,
        restoreBudget = { backup, database, name, password, onUpload ->
            if (uploads) onUpload()
            restoreBudget(backup, database, name, password)
        },
        unpackDatabase = unpack,
        held = held,
    )

    /** A pick of [bytes], which the file picker would have copied to a file. */
    protected fun BackupFlow.onPicked(bytes: ByteArray?) =
        onPicked(
            if (bytes == null) {
                PickedBackup.Unreadable
            } else {
                PickedBackup.Copied(createTempFile(suffix = ".backup").toFile().apply { writeBytes(bytes) }.path)
            },
        )

    protected suspend fun BackupFlow.settle() {
        while (restoring || opening) delay(5)
    }
}
