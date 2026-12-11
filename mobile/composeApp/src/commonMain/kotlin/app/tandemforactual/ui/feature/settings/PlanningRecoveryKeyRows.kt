@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.RecoveryKeyEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.SaveRecoveryKeyRow
import app.tandemforactual.ui.core.ui.SaveRecoveryKeySheet
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_row_detail
import app.tandemforactual.ui.generated.resources.recovery_key_start_over_unfinished
import app.tandemforactual.ui.generated.resources.recovery_key_title
import app.tandemforactual.ui.generated.resources.recovery_key_unchecked
import app.tandemforactual.ui.generated.resources.recovery_key_wrong
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The planning recovery key for a budget without Actual encryption: the key itself, a reminder until it's saved, and a
 * way to start over when planning sync needs a key no device has any more.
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
    var showingRecoveryKey by remember { mutableStateOf(false) }
    var showingSave by remember { mutableStateOf(false) }
    var keyVersion by remember { mutableStateOf(0) }
    var entry by remember(budgetId) { mutableStateOf<RecoveryKeyEntry?>(null) }
    var unfinishedAt by remember(budgetId) { mutableStateOf<Int?>(null) }
    val recoveryKey =
        remember(budgetId, showingRecoveryKey, startOver.showingNewKey, keyVersion) {
            formatRecoveryKey(planning.keyring.recoveryKey(budgetId))
        }
    val saved = remember(budgetId, startOver.showingNewKey, keyVersion) { planning.keyring.recoveryKeySaved(budgetId) }
    ListRow(
        stringResource(Res.string.recovery_key_title),
        stringResource(Res.string.recovery_key_row_detail),
        leading = RowLeading.Icon(Lucide.KeyRound),
        onClick = { showingRecoveryKey = true },
    )
    if (!saved) {
        DividerLine()
        SaveRecoveryKeyRow { showingSave = true }
    }
    val problem =
        when {
            unfinishedAt == planning.keyStatus.syncs -> Res.string.recovery_key_start_over_unfinished
            entry == RecoveryKeyEntry.WRONG -> Res.string.recovery_key_wrong
            entry == RecoveryKeyEntry.UNCHECKED -> Res.string.recovery_key_unchecked
            else -> null
        }
    if (problem != null) {
        DividerLine()
        InlineMessage(
            stringResource(problem),
            InlineMessageKind.WARNING,
            Modifier.padding(TandemSpacing.large),
            onDismiss = {
                entry = null
                unfinishedAt = null
            },
        )
    }
    if (startOver.offered && !state.readOnlyMode) {
        DividerLine()
        PlanningStartOverAction(startOver)
    }
    RecoveryKeySheet(
        showingRecoveryKey,
        recoveryKey,
        onUseKey = { key ->
            scope.launch {
                entry = planning.useRecoveryKey(budgetId, key)
                unfinishedAt = null
                keyVersion++
            }
            showingRecoveryKey = false
        },
        onReplaceKey = {
            scope.launch {
                if (planning.replacePlanningKey(budgetId)) keyVersion++
                entry = null
                unfinishedAt = planning.keyStatus.syncs.takeIf { planning.keyring.pendingStartOver(budgetId) != null }
            }
        },
        canReplace = !state.readOnlyMode,
        onDismiss = { showingRecoveryKey = false },
    )
    SaveRecoveryKeySheet(
        showingSave || startOver.showingNewKey,
        recoveryKey,
        onSaved = {
            planning.keyring.markRecoveryKeySaved(budgetId)
            keyVersion++
            showingSave = false
            startOver.showingNewKey = false
        },
        onDismiss = {
            showingSave = false
            startOver.showingNewKey = false
        },
    )
}
