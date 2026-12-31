@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_learn_categories
import app.tandemforactual.ui.generated.resources.rules_learn_categories_detail
import app.tandemforactual.ui.generated.resources.rules_learn_categories_loading
import app.tandemforactual.ui.generated.resources.rules_learn_categories_offline
import app.tandemforactual.ui.generated.resources.rules_payee_learns
import app.tandemforactual.ui.generated.resources.session_learning_save_failed
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The budget-wide switch for learning a payee's category; until Actual has answered it keeps its place, off, and says why. */
@Composable
internal fun CategoryLearningCard(
    on: Boolean?,
    failed: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SurfaceCard {
        if (on == null) {
            WaitingLearningRow(stringResource(Res.string.rules_learn_categories), failed)
        } else {
            ToggleRow(
                stringResource(Res.string.rules_learn_categories),
                stringResource(Res.string.rules_learn_categories_detail),
                checked = on,
                enabled = enabled,
                onChange = onChange,
            )
        }
    }
}

/** One payee's switch, left out while learning is off for the whole budget and waiting off until Actual has answered. */
@Composable
internal fun PayeeLearningCard(
    learns: Boolean?,
    budgetLearns: Boolean?,
    failed: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    if (budgetLearns == false) return
    SurfaceCard {
        if (learns == null || budgetLearns == null) {
            WaitingLearningRow(stringResource(Res.string.rules_payee_learns), failed)
        } else {
            ToggleRow(stringResource(Res.string.rules_payee_learns), checked = learns, enabled = enabled, onChange = onChange)
        }
    }
}

@Composable
private fun WaitingLearningRow(
    title: String,
    failed: Boolean,
) {
    val why = stringResource(if (failed) Res.string.rules_learn_categories_offline else Res.string.rules_learn_categories_loading)
    ToggleRow(title, why, checked = false, enabled = false) {}
}

@Composable
internal fun PayeeLearning(
    payeeId: String,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val scope = rememberCoroutineScope()
    ReadAgainAfterSync(budgetId, payeeId, mobileSession.localSyncState?.lastSyncedAtEpochMs) {
        mobileSession.learning.loadPayee(budgetId, payeeId, password)
    }
    PayeeLearningCard(
        mobileSession.learning.payeeLearns(budgetId, payeeId),
        mobileSession.learning.enabledForBudget(budgetId),
        mobileSession.learning.failedToLoad(budgetId, payeeId) || mobileSession.learning.failedToLoad(budgetId),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
    ) { on ->
        scope.launch {
            mobileSession.finishingEdit(budgetId, Res.string.session_learning_save_failed) { budget ->
                mobileSession.learning.setPayee(budget, payeeId, on, password)
            }
        }
    }
}

@Composable
internal fun BudgetCategoryLearning(
    on: Boolean?,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val failed = mobileSession.learning.failedToLoad(state.selectedBudgetId)
    val enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    CategoryLearningCard(on, failed, enabled) { chosen ->
        val budgetId = state.selectedBudgetId
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        scope.launch {
            mobileSession.finishingEdit(budgetId, Res.string.session_learning_save_failed) { budget ->
                mobileSession.learning.setEnabled(budget, chosen, password)
            }
        }
    }
}

@Composable
internal fun LoadCategoryLearning(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    ReadAgainAfterSync(state.selectedBudgetId, null, mobileSession.localSyncState?.lastSyncedAtEpochMs) {
        mobileSession.learning.load(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() })
    }
}

/** Reads a switch when the page opens and again after each finished sync, which is when a lost connection has come back. */
@Composable
internal fun ReadAgainAfterSync(
    budgetId: String,
    payeeId: String?,
    syncedAtEpochMs: Long?,
    read: suspend () -> Unit,
) {
    LaunchedEffect(budgetId, payeeId, syncedAtEpochMs) { read() }
}
