@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.PlanningKeyReplacement
import app.tandemforactual.ui.core.session.planning.PlanningStartOverState
import app.tandemforactual.ui.core.session.planning.RecoveryKeyEntry
import app.tandemforactual.ui.core.session.planning.planningKeyFollowsActual
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.RecoveryKeyRequest
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.RecoveryKeyEntryActions
import app.tandemforactual.ui.core.ui.RecoveryKeyQrSheet
import app.tandemforactual.ui.core.ui.SaveRecoveryKeyRow
import app.tandemforactual.ui.core.ui.SaveRecoveryKeySheet
import app.tandemforactual.ui.core.ui.ScanRecoveryKeySheet
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_needed
import app.tandemforactual.ui.generated.resources.recovery_key_qr_show
import app.tandemforactual.ui.generated.resources.recovery_key_qr_show_detail
import app.tandemforactual.ui.generated.resources.recovery_key_replace_budget_not_open
import app.tandemforactual.ui.generated.resources.recovery_key_replace_changed
import app.tandemforactual.ui.generated.resources.recovery_key_replace_failed
import app.tandemforactual.ui.generated.resources.recovery_key_replace_folder
import app.tandemforactual.ui.generated.resources.recovery_key_replace_follows_actual
import app.tandemforactual.ui.generated.resources.recovery_key_replace_not_current
import app.tandemforactual.ui.generated.resources.recovery_key_replace_not_shared
import app.tandemforactual.ui.generated.resources.recovery_key_replace_sync_off
import app.tandemforactual.ui.generated.resources.recovery_key_row_detail
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_unfinished
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.recovery_key_unchecked
import app.tandemforactual.ui.generated.resources.recovery_key_used
import app.tandemforactual.ui.generated.resources.recovery_key_wrong
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.QrCode
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Which of the page's sheets is open; one at a time. */
private enum class RecoveryKeySheetShown { KEY, SAVE, QR, SCAN }

/**
 * The planning recovery key for a budget without Actual encryption: the key itself, as text or a QR code, a reminder
 * until it's saved, ways to take another device's key by scanning or typing, and a way to start over when planning sync
 * needs a key no device has any more.
 */
@Composable
internal fun PlanningRecoveryKeyRows(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val planning = mobileSession.planning
    val scope = rememberCoroutineScope()
    val startOver = rememberPlanningStartOver(mobileSession, budgetId)
    var sheet by remember { mutableStateOf<RecoveryKeySheetShown?>(null) }
    var keyVersion by remember { mutableStateOf(0) }
    val outcome = remember(budgetId) { RecoveryKeyOutcomeState() }
    val needsKey = planning.syncStatus == PlanningSyncStatus.NEEDS_RECOVERY_KEY
    RecoveryKeyRequests(state) { sheet = it }
    val recoveryKey =
        remember(budgetId, sheet, startOver.showingNewKey, keyVersion) { formatRecoveryKey(planning.keyring.recoveryKey(budgetId)) }
    val recoveryKeyVersions by planning.keyring.recoveryKeyVersions.collectAsState()
    val saved =
        remember(budgetId, startOver.showingNewKey, keyVersion, recoveryKeyVersions[budgetId]) {
            planning.keyring.recoveryKeySaved(budgetId)
        }
    val useKey: (ByteArray) -> Unit = { key ->
        sheet = null
        scope.launch {
            outcome.entry =
                mobileSession.finishing(budgetId, failed = { it != RecoveryKeyEntry.USED }) { planning.useRecoveryKey(it, key) }
            outcome.unfinished = false
            outcome.replacement = null
            keyVersion++
        }
    }
    if (needsKey) NeededKeyActions { sheet = it }
    RecoveryKeyListRows(needsKey, saved) { sheet = it }
    RecoveryKeyOutcome(planning.keyring, budgetId, outcome)
    if (startOver.offered && !state.readOnlyMode) {
        DividerLine()
        PlanningStartOverAction(startOver)
    }
    val openWithActualKey by planning.budgetsOpenWithActualKey.collectAsState()
    RecoveryKeySheet(
        sheet == RecoveryKeySheetShown.KEY,
        recoveryKey,
        onUseKey = useKey,
        onScan = { sheet = RecoveryKeySheetShown.SCAN },
        onReplaceKey = {
            sheet = null
            scope.launch {
                val replaced = mobileSession.replaceKey(budgetId)
                if (replaced == PlanningKeyReplacement.REPLACED) keyVersion++
                outcome.entry = null
                outcome.replacement = replaced
                outcome.unfinished = planning.keyring.pendingStartOver(budgetId) != null
            }
        },
        canReplace = !state.readOnlyMode && !state.selectedBudgetEncrypted && !planningKeyFollowsActual(budgetId, openWithActualKey),
        appLockOn = state.biometricLockEnabled,
        onDismiss = { sheet = null },
    )
    PairingSheets(sheet, budgetId, planning.keyring, state.biometricLockEnabled, useKey) { sheet = it }
    SaveKeySheet(planning.keyring, budgetId, recoveryKey, startOver, sheet == RecoveryKeySheetShown.SAVE, state.biometricLockEnabled) {
        keyVersion++
        sheet = null
    }
}

private class RecoveryKeyOutcomeState {
    var entry by mutableStateOf<RecoveryKeyEntry?>(null)
    var unfinished by mutableStateOf(false)
    var replacement by mutableStateOf<PlanningKeyReplacement?>(null)
}

/** What came of using or replacing a key, while a start over it began is still unfinished. */
@Composable
private fun RecoveryKeyOutcome(
    keyring: PlanningKeyring,
    budgetId: String,
    outcome: RecoveryKeyOutcomeState,
) {
    val startOverMarkVersions by keyring.startOverMarkVersions.collectAsState()
    val stillPending =
        remember(budgetId, outcome.unfinished, startOverMarkVersions[budgetId]) {
            outcome.unfinished && keyring.pendingStartOver(budgetId) != null
        }
    RecoveryKeyProblem(outcome.entry, stillPending, outcome.replacement) {
        outcome.entry = null
        outcome.unfinished = false
        outcome.replacement = null
    }
}

/** Opens the sheet a notice asked for, once. */
@Composable
private fun RecoveryKeyRequests(
    state: AppState,
    onSheet: (RecoveryKeySheetShown) -> Unit,
) {
    LaunchedEffect(state.recoveryKeyRequest) {
        state.recoveryKeyRequest?.let { request ->
            onSheet(if (request == RecoveryKeyRequest.SCAN) RecoveryKeySheetShown.SCAN else RecoveryKeySheetShown.KEY)
        }
        state.recoveryKeyRequest = null
    }
}

/** Scanning or typing another device's key, while this device needs one. */
@Composable
private fun NeededKeyActions(onSheet: (RecoveryKeySheetShown) -> Unit) {
    RecoveryKeyEntryActions(
        stringResource(Res.string.recovery_key_needed),
        onScan = { onSheet(RecoveryKeySheetShown.SCAN) },
        onEnter = { onSheet(RecoveryKeySheetShown.KEY) },
    )
    DividerLine()
}

/** The QR code for adding another device, and the scanner that reads one from another device. */
@Composable
private fun PairingSheets(
    sheet: RecoveryKeySheetShown?,
    budgetId: String,
    keyring: PlanningKeyring,
    appLockOn: Boolean,
    onKey: (ByteArray) -> Unit,
    onSheet: (RecoveryKeySheetShown?) -> Unit,
) {
    RecoveryKeyQrSheet(
        sheet == RecoveryKeySheetShown.QR,
        budgetId,
        keyring,
        appLockOn = appLockOn,
        onDismiss = { onSheet(null) },
    )
    ScanRecoveryKeySheet(
        sheet == RecoveryKeySheetShown.SCAN,
        budgetId,
        onKey = onKey,
        onEnterInstead = { onSheet(RecoveryKeySheetShown.KEY) },
        onDismiss = { onSheet(null) },
    )
}

/** The key itself, a way to show it as a QR code once this device holds the shared key, and the reminder to save it. */
@Composable
private fun RecoveryKeyListRows(
    needsKey: Boolean,
    saved: Boolean,
    onOpen: (RecoveryKeySheetShown) -> Unit,
) {
    ListRow(
        stringResource(Res.string.recovery_key_title),
        stringResource(Res.string.recovery_key_row_detail),
        leading = RowLeading.Icon(Lucide.KeyRound),
        onClick = { onOpen(RecoveryKeySheetShown.KEY) },
    )
    if (!needsKey) {
        DividerLine()
        ListRow(
            stringResource(Res.string.recovery_key_qr_show),
            stringResource(Res.string.recovery_key_qr_show_detail),
            leading = RowLeading.Icon(Lucide.QrCode),
            onClick = { onOpen(RecoveryKeySheetShown.QR) },
        )
    }
    if (!saved && !needsKey) {
        DividerLine()
        SaveRecoveryKeyRow { onOpen(RecoveryKeySheetShown.SAVE) }
    }
}

@Composable
private fun RecoveryKeyProblem(
    entry: RecoveryKeyEntry?,
    unfinished: Boolean,
    replacement: PlanningKeyReplacement?,
    onDismiss: () -> Unit,
) {
    val problem =
        when {
            unfinished -> Res.string.recovery_key_start_over_unfinished
            entry == RecoveryKeyEntry.USED -> Res.string.recovery_key_used
            entry == RecoveryKeyEntry.WRONG -> Res.string.recovery_key_wrong
            entry == RecoveryKeyEntry.UNCHECKED -> Res.string.recovery_key_unchecked
            else -> replacement?.let(::replacementProblem)
        }
    if (problem != null) {
        DividerLine()
        InlineMessage(
            stringResource(problem),
            if (problem == Res.string.recovery_key_used) InlineMessageKind.SUCCESS else InlineMessageKind.WARNING,
            Modifier.padding(TandemSpacing.large),
            onDismiss = onDismiss,
        )
    }
}

/** Why replacing the key changed nothing; read-only and an unfinished start over say so elsewhere. */
private fun replacementProblem(outcome: PlanningKeyReplacement): StringResource? =
    when (outcome) {
        PlanningKeyReplacement.BUDGET_NOT_OPEN -> Res.string.recovery_key_replace_budget_not_open

        PlanningKeyReplacement.FOLLOWS_ACTUAL_KEY -> Res.string.recovery_key_replace_follows_actual

        PlanningKeyReplacement.SYNC_OFF -> Res.string.recovery_key_replace_sync_off

        PlanningKeyReplacement.FOLDER_PROBLEM -> Res.string.recovery_key_replace_folder

        PlanningKeyReplacement.NOT_CURRENT_KEY -> Res.string.recovery_key_replace_not_current

        PlanningKeyReplacement.NOT_SHARED_YET -> Res.string.recovery_key_replace_not_shared

        PlanningKeyReplacement.KEY_CHANGED -> Res.string.recovery_key_replace_changed

        PlanningKeyReplacement.FAILED -> Res.string.recovery_key_replace_failed

        PlanningKeyReplacement.REPLACED,
        PlanningKeyReplacement.READ_ONLY,
        PlanningKeyReplacement.START_OVER_UNFINISHED,
        -> null
    }

@Composable
private fun SaveKeySheet(
    keyring: PlanningKeyring,
    budgetId: String,
    recoveryKey: String,
    startOver: PlanningStartOverState,
    showingSave: Boolean,
    appLockOn: Boolean,
    onClosed: () -> Unit,
) {
    SaveRecoveryKeySheet(
        showingSave || startOver.showingNewKey,
        recoveryKey,
        appLockOn,
        onSaved = {
            keyring.markRecoveryKeySaved(budgetId)
            onClosed()
            startOver.showingNewKey = false
        },
        onDismiss = {
            onClosed()
            startOver.showingNewKey = false
        },
    )
}

private suspend fun TandemMobileSession.replaceKey(budgetId: String): PlanningKeyReplacement =
    finishing(budgetId, failed = { it != PlanningKeyReplacement.REPLACED }) { budget -> planning.replacePlanningKey(budget) }
