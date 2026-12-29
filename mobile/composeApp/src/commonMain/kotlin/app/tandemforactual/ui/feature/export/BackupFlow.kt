package app.tandemforactual.ui.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.restoreBudgetAsNew
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BackupFileProblem
import app.tandemforactual.data.planning.BackupIntake
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.data.planning.UnpackedDatabase
import app.tandemforactual.ui.core.ADDRESS_UNREACHABLE_ERROR_CODE
import app.tandemforactual.ui.core.BINARY_MIME_TYPE
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.BUDGET_PASSWORD_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.NETWORK_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_EXPIRED_ERROR_CODE
import app.tandemforactual.ui.core.SIGN_IN_REQUIRED_ERROR_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.core.platform.rememberBackupFilePicker
import app.tandemforactual.ui.core.session.AutomaticBackups
import app.tandemforactual.ui.core.session.BackupProblem
import app.tandemforactual.ui.core.session.BackupProblemException
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.restorePlanningInputs
import app.tandemforactual.ui.core.state.updateBackupLog
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_budget_locked
import app.tandemforactual.ui.generated.resources.backup_damaged
import app.tandemforactual.ui.generated.resources.backup_default_budget_name
import app.tandemforactual.ui.generated.resources.backup_failed
import app.tandemforactual.ui.generated.resources.backup_file_unreadable
import app.tandemforactual.ui.generated.resources.backup_needs_passphrase
import app.tandemforactual.ui.generated.resources.backup_not_a_backup
import app.tandemforactual.ui.generated.resources.backup_not_enough_storage
import app.tandemforactual.ui.generated.resources.backup_nothing_restored
import app.tandemforactual.ui.generated.resources.backup_passphrase_unreadable
import app.tandemforactual.ui.generated.resources.backup_restore_extras_message
import app.tandemforactual.ui.generated.resources.backup_restore_failed
import app.tandemforactual.ui.generated.resources.backup_restore_new_message
import app.tandemforactual.ui.generated.resources.backup_restore_password_incorrect
import app.tandemforactual.ui.generated.resources.backup_restore_password_required
import app.tandemforactual.ui.generated.resources.backup_restore_sign_in
import app.tandemforactual.ui.generated.resources.backup_restore_unreadable
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras
import app.tandemforactual.ui.generated.resources.backup_restored_name
import app.tandemforactual.ui.generated.resources.backup_restored_without_extras
import app.tandemforactual.ui.generated.resources.backup_server_unreachable
import app.tandemforactual.ui.generated.resources.backup_signed_out
import app.tandemforactual.ui.generated.resources.backup_too_large
import app.tandemforactual.ui.generated.resources.backup_wrong_passphrase
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Restores a backup's budget under a name with its budget password, saying when its upload starts. */
internal typealias RestoreBackup =
    suspend (backup: OpenedBackup.Contents, databasePath: String, name: String, password: String?, onUpload: () -> Unit) -> RestoredBudget

/** Where a backup is restored to. */
internal enum class RestoreTarget {
    NEW_BUDGET,
    EXTRAS_ONLY,
}

/**
 * Backing up the open budget with its Tandem extras, and restoring from a backup file. A backup's budget is restored
 * as a new budget on the Actual server, as Actual's own import does, so the open budget is never overwritten.
 */
internal class BackupFlow(
    private val state: AppState,
    private val session: TandemMobileSession,
    private val scope: CoroutineScope,
    private val encryption: BackupEncryption,
    private val share: (String, String, ByteArray) -> Unit,
    private val report: (Pair<UiText, InlineMessageKind>) -> Unit,
    internal val scratchDirectory: () -> String = { session.apiClient.budgetFiles?.scratchDirectory ?: BackupIntake.temporaryDirectory },
    private val restoreBudget: RestoreBackup = { backup, databasePath, name, password, onUpload ->
        session.apiClient.restoreBudgetAsNew(databasePath, backup.metadataJson, name, password, onUpload).also {
            session.loadBudgets()
        }
    },
    private val openArchive: suspend (String, String?) -> OpenedBackup = { path, passphrase ->
        withContext(Dispatchers.Default) { BackupArchive.openFile(path, passphrase, scratchDirectory()) }
    },
    private val unpackDatabase: suspend (
        OpenedBackup.Contents,
        String?,
        (String) -> Unit,
    ) -> UnpackedDatabase = { backup, passphrase, made ->
        withContext(Dispatchers.Default) {
            BackupArchive.unpackDatabase(checkNotNull(backup.backupPath), passphrase, scratchDirectory(), backup.databaseSize).also {
                if (it is UnpackedDatabase.Ready) made(it.path)
            }
        }
    },
    private val held: HeldBackup = session.pickedBackup,
    private val build: suspend (passphrase: String?) -> ByteArray = { buildBackup(session, state, platformTodayIsoDate(), it) },
) {
    internal var openBudget: (BudgetCatalogItem) -> Unit = {}
    var backingUp by mutableStateOf(false)
        private set
    var askingPassphrase by mutableStateOf(false)
        private set
    var error by mutableStateOf<UiText?>(null)
        private set
    var pendingRestore by mutableStateOf<OpenedBackup.Contents?>(null)
        private set
    var restoreTarget by mutableStateOf(RestoreTarget.NEW_BUDGET)

    /** The name typed for a budget restored as new; null keeps the name made from the backup's own. */
    var restoreName by mutableStateOf<String?>(null)
    var restoring by mutableStateOf(false)
        private set

    /** Until the upload starts, a restore can be cancelled without leaving anything on the server. */
    var uploading by mutableStateOf(false)
        private set
    private var restoreJob: Job? = null
    var restoreError by mutableStateOf<UiText?>(null)
        private set
    var needsBudgetPassword by mutableStateOf(false)
        private set
    var openedWithPassphrase by mutableStateOf(false)
        private set
    var opening by mutableStateOf(false)
        private set

    /** Set when a kept file is opened again after the app lock, so its passphrase is asked for again. */
    var passphraseAgain by mutableStateOf(false)
        private set
    var copying by mutableStateOf<CopyingBackup?>(null)
    internal var pick: () -> Unit = {}

    /** Makes a backup and hands it to the share sheet; an encrypted budget gets a passphrase first if it has none. */
    fun backUpNow() {
        if (backingUp) return
        if (!encryption.ready) {
            encryption.askForPassphrase(::backUpNow)
            return
        }
        backingUp = true
        scope.launch {
            try {
                val passphrase =
                    runCatching { encryption.passphrase() }.getOrElse {
                        report(uiText(Res.string.backup_passphrase_unreadable) to InlineMessageKind.ERROR)
                        return@launch
                    }
                val failure = recoverExpected<Exception?>({ shareBackup(state, build(passphrase), share) }) { it }
                failure?.let { report(backupFailure(it, uiText(Res.string.backup_failed)) to InlineMessageKind.ERROR) }
            } finally {
                backingUp = false
            }
        }
    }

    /** Opens again a file kept from before the app lock took the screen away; it asks for its passphrase again if it needs one. */
    fun resume() {
        val file = held.path
        if (file != null && !opening && pendingRestore == null) {
            passphraseAgain = true
            open(file, null)
        }
    }

    fun onPicked(picked: PickedBackup) {
        if (picked == PickedBackup.Cancelled) return
        copying = null
        if (opening) {
            if (picked is PickedBackup.Copied) BackupArchive.discard(picked.path)
            return
        }
        held.forget()
        openedWithPassphrase = false
        passphraseAgain = false
        if (picked is PickedBackup.Copied) {
            held.path = picked.path
            open(picked.path, null)
        } else {
            report(backupProblemText(picked) to InlineMessageKind.ERROR)
        }
    }

    fun submit(passphrase: String) {
        val file = held.path ?: return
        if (opening) return
        open(file, passphrase)
    }

    /** Opens the file away from the main thread, since unsealing and unzipping a large backup takes a while. */
    private fun open(
        path: String,
        passphrase: String?,
    ) {
        opening = true
        scope.launch {
            try {
                val opened = openArchive(path, passphrase)
                when {
                    passphrase == null && opened == OpenedBackup.NeedsPassphrase -> {
                        error = null
                        askingPassphrase = true
                    }

                    passphrase == null -> {
                        opened(opened)
                    }

                    !askingPassphrase -> {}

                    opened == OpenedBackup.WrongPassphrase -> {
                        error = uiText(Res.string.backup_wrong_passphrase)
                    }

                    else -> {
                        askingPassphrase = false
                        error = null
                        held.passphrase = passphrase
                        openedWithPassphrase = true
                        opened(opened)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                held.forget()
                askingPassphrase = false
                report(uiText(Res.string.backup_damaged) to InlineMessageKind.ERROR)
            } finally {
                opening = false
            }
        }
    }

    fun dismiss() {
        askingPassphrase = false
        passphraseAgain = false
        error = null
        held.forget()
    }

    private fun opened(opened: OpenedBackup) {
        val contents = opened as? OpenedBackup.Contents
        if (contents?.hasDatabase != true) held.forget()
        when {
            contents == null -> {
                report(backupRejection(opened) to InlineMessageKind.ERROR)
            }

            !contents.hasDatabase && contents.extras.isEmpty() -> {
                report(describeBackup(contents, state.selectedBudgetId) to InlineMessageKind.INFO)
            }

            else -> {
                restoreTarget = if (contents.hasDatabase) RestoreTarget.NEW_BUDGET else RestoreTarget.EXTRAS_ONLY
                restoreError = null
                restoreName = null
                needsBudgetPassword = contents.budgetEncrypted
                pendingRestore = contents
            }
        }
    }

    fun cancelRestore() {
        if (uploading) return
        restoreJob?.cancel()
        held.forget()
        pendingRestore = null
        restoreError = null
        needsBudgetPassword = false
    }

    /** Restores the pending backup to [restoreTarget]; nothing changes until this is called. */
    fun confirmRestore(budgetPassword: String = "") {
        val backup = pendingRestore ?: return
        if (restoring) return
        if (state.readOnlyMode) {
            restoreError = uiText(Res.string.read_only_change_not_saved)
            return
        }
        if (restoreTarget == RestoreTarget.EXTRAS_ONLY || !backup.hasDatabase) {
            val targetBudgetId = state.selectedBudgetId
            pendingRestore = null
            held.forget()
            scope.launch {
                val count = session.restoredExtras(targetBudgetId, backup)
                if (count > 0 || backup.extras.isEmpty()) state.restorePlanningInputs(targetBudgetId, backup.planningInputs)
                report(
                    if (count == 0) {
                        uiText(Res.string.backup_nothing_restored) to InlineMessageKind.ERROR
                    } else {
                        pluralUiText(Res.plurals.backup_restored_extras, count, formatInteger(count)) to InlineMessageKind.SUCCESS
                    },
                )
            }
            return
        }
        restoring = true
        restoreError = null
        restoreJob =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val restored = restoreAsNewBudget(backup, budgetPassword) ?: return@launch
                    pendingRestore = null
                    held.forget()
                    needsBudgetPassword = false
                    val extrasRestored = session.restoreExtrasInto(restored.budgetId, backup)
                    if (extrasRestored) state.restorePlanningInputs(restored.budgetId, backup.planningInputs)
                    report(
                        if (extrasRestored) {
                            uiText(Res.string.backup_restored_as_new, restored.name) to InlineMessageKind.SUCCESS
                        } else {
                            uiText(Res.string.backup_restored_without_extras, restored.name) to InlineMessageKind.WARNING
                        },
                    )
                    openBudget(BudgetCatalogItem(restored.budgetId, restored.name, restored.encrypted))
                } finally {
                    restoring = false
                    uploading = false
                }
            }
    }

    /** The unpacked database is deleted whatever happens, also when the restore is cancelled and its path never arrives. */
    private suspend fun restoreAsNewBudget(
        backup: OpenedBackup.Contents,
        budgetPassword: String,
    ): RestoredBudget? {
        var unpackedPath: String? = null
        return try {
            when (val unpacked = unpackDatabase(backup, held.passphrase) { unpackedPath = it }) {
                is UnpackedDatabase.Ready -> {
                    val name = backup.nameFor(restoreName).load(maskNames = false)
                    restoreBudget(backup, unpacked.path, name, budgetPassword.ifEmpty { null }) { uploading = true }
                }

                is UnpackedDatabase.Failed -> {
                    restoreError = backupProblemText(unpacked.problem)
                    null
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: TandemApiException) {
            if (error.errorCode in PASSWORD_ERRORS) needsBudgetPassword = true
            restoreError = restoreFailure(error.errorCode)
            null
        } catch (_: Exception) {
            restoreError = restoreFailure(null)
            null
        } finally {
            BackupArchive.discard(unpackedPath)
        }
    }

    /** What restoring [backup] to [restoreTarget] will change, shown beside the button that does it. */
    fun restoreMessage(backup: OpenedBackup.Contents): UiText =
        if (restoreTarget == RestoreTarget.NEW_BUDGET && backup.hasDatabase) {
            uiText(Res.string.backup_restore_new_message, backup.nameFor(restoreName), state.selectedBudget)
        } else {
            uiText(Res.string.backup_restore_extras_message, state.selectedBudget)
        }

    private companion object {
        val PASSWORD_ERRORS = setOf(BUDGET_PASSWORD_REQUIRED_ERROR_CODE, BUDGET_PASSWORD_INCORRECT_ERROR_CODE)
    }
}

/** The name the restored budget gets on the server, so it isn't mistaken for the budget it came from. */
internal fun restoredName(backup: OpenedBackup.Contents): UiText =
    uiText(
        Res.string.backup_restored_name,
        backup.budgetName?.takeIf { it.isNotBlank() } ?: uiText(Res.string.backup_default_budget_name),
    )

/** The name typed for a budget restored as new, or the one made from the backup's own when none or only blanks were typed. */
private fun OpenedBackup.Contents.nameFor(typed: String?): UiText =
    typed?.trim()?.takeIf { it.isNotBlank() }?.asUiText() ?: restoredName(this)

private fun backupRejection(opened: OpenedBackup): UiText = backupProblemText((opened as? OpenedBackup.Rejected)?.problem)

private fun backupProblemText(problem: BackupFileProblem?): UiText =
    when (problem) {
        BackupFileProblem.DAMAGED -> uiText(Res.string.backup_damaged)
        BackupFileProblem.TOO_LARGE -> uiText(Res.string.backup_too_large)
        BackupFileProblem.NOT_ENOUGH_STORAGE -> uiText(Res.string.backup_not_enough_storage)
        else -> uiText(Res.string.backup_not_a_backup)
    }

private fun backupProblemText(picked: PickedBackup): UiText =
    when (picked) {
        PickedBackup.TooLarge -> uiText(Res.string.backup_too_large)
        PickedBackup.NotEnoughStorage -> uiText(Res.string.backup_not_enough_storage)
        else -> uiText(Res.string.backup_file_unreadable)
    }

private fun restoreFailure(code: String?): UiText =
    when (code) {
        BUDGET_PASSWORD_REQUIRED_ERROR_CODE -> uiText(Res.string.backup_restore_password_required)
        BUDGET_PASSWORD_INCORRECT_ERROR_CODE -> uiText(Res.string.backup_restore_password_incorrect)
        BUDGET_KEY_UNSUPPORTED_ERROR -> uiText(Res.string.session_api_budget_key_unsupported)
        "backup_unreadable" -> uiText(Res.string.backup_restore_unreadable)
        SIGN_IN_REQUIRED_ERROR_CODE, SIGN_IN_EXPIRED_ERROR_CODE -> uiText(Res.string.backup_restore_sign_in)
        else -> uiText(Res.string.backup_restore_failed)
    }

private suspend fun TandemMobileSession.restoreExtrasInto(
    budgetId: String,
    backup: OpenedBackup.Contents,
): Boolean = backup.extras.isEmpty() || restoredExtras(budgetId, backup) > 0

private suspend fun TandemMobileSession.restoredExtras(
    budgetId: String,
    backup: OpenedBackup.Contents,
): Int =
    try {
        planning.restore(budgetId, backup.extras)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        0
    }

private fun shareBackup(
    state: AppState,
    bytes: ByteArray,
    share: (String, String, ByteArray) -> Unit,
): BackupProblemException? {
    val sealed = BudgetBackupFile.isSealed(bytes)
    if (!AutomaticBackups.mayWrite(
            state.selectedBudgetEncrypted,
            sealed,
        )
    ) {
        return BackupProblemException(BackupProblem.NEEDS_PASSPHRASE)
    }
    val today = platformTodayIsoDate()
    share(
        AutomaticBackups.fileName(state.selectedBudget, state.selectedBudgetId, today, sealed),
        if (sealed) BINARY_MIME_TYPE else "application/zip",
        bytes,
    )
    state.updateBackupLog { it.copy(sharedOn = today) }
    return null
}

/** Why a backup or export couldn't be made, with the step that fixes it, or [fallback] when the cause is unknown. */
internal fun backupFailure(
    error: Throwable,
    fallback: UiText,
): UiText {
    val code = (error as? TandemApiException)?.errorCode
    return when {
        (error as? BackupProblemException)?.problem == BackupProblem.NEEDS_PASSPHRASE -> {
            uiText(Res.string.backup_needs_passphrase)
        }

        code == BUDGET_PASSWORD_REQUIRED_ERROR_CODE || code == BUDGET_PASSWORD_INCORRECT_ERROR_CODE -> {
            uiText(Res.string.backup_budget_locked)
        }

        code == BUDGET_KEY_UNSUPPORTED_ERROR -> {
            uiText(Res.string.session_api_budget_key_unsupported)
        }

        code == NETWORK_ERROR_CODE || code == ADDRESS_UNREACHABLE_ERROR_CODE -> {
            uiText(Res.string.backup_server_unreachable)
        }

        code == SIGN_IN_REQUIRED_ERROR_CODE || code == SIGN_IN_EXPIRED_ERROR_CODE || code == INVALID_DEVICE_CREDENTIAL_ERROR_CODE -> {
            uiText(Res.string.backup_signed_out)
        }

        else -> {
            fallback
        }
    }
}

@Composable
internal fun rememberBackupFlow(
    state: AppState,
    session: TandemMobileSession,
    encryption: BackupEncryption,
    share: (String, String, ByteArray) -> Unit,
    report: (Pair<UiText, InlineMessageKind>) -> Unit,
    openBudget: (BudgetCatalogItem) -> Unit,
): BackupFlow {
    val scope = rememberCoroutineScope()
    val flow = remember(state, session, encryption) { BackupFlow(state, session, scope, encryption, share, report) }
    flow.openBudget = openBudget
    LaunchedEffect(flow) { flow.resume() }
    val heldPath = session.pickedBackup.path
    LaunchedEffect(heldPath) { if (heldPath == null && flow.pendingRestore?.hasDatabase == true) flow.cancelRestore() }
    flow.pick = rememberBackupFilePicker(flow.scratchDirectory, { flow.copying = it }) { picked -> flow.onPicked(picked) }
    return flow
}
