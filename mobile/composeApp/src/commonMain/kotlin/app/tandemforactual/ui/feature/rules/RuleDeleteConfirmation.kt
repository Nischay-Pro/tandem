@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.deleteBudgetRule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import kotlinx.coroutines.launch

/** Asks before deleting the rule, then deletes it and calls [onDeleted]. */
@Composable
internal fun DeleteRuleConfirmation(
    state: AppState,
    mobileSession: TandemMobileSession,
    ruleId: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.RULE, ruleId)
    DeleteRuleDialog(busy, usage, onDismiss = onDismiss) {
        scope.launch {
            val password = state.encryptedPassword.takeIf { it.isNotBlank() }
            val deleted = mobileSession.budgetEdits.deleteBudgetRule(state.selectedBudgetId, ruleId, password)
            onDismiss()
            if (deleted) onDeleted()
        }
    }
}
