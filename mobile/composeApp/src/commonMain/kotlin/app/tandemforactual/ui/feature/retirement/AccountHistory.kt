package app.tandemforactual.ui.feature.retirement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState

/**
 * The linked accounts' transactions, and each account's first transaction date with its starting balance. [startDates] is
 * null while they load or when they couldn't load.
 */
internal data class AccountHistory(
    val movements: Map<String, List<AccountMovement>>,
    val startDates: Map<String, String>?,
)

/** Loads [profiles]' linked accounts' history for the selected budget, again when the accounts change. */
@Composable
internal fun rememberAccountHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
    profiles: List<RetirementProfile>,
): AccountHistory {
    var history by remember(state.selectedBudgetId) { mutableStateOf(AccountHistory(emptyMap(), null)) }
    val accountIds = profiles.flatMap { it.accountIds }.distinct()
    LaunchedEffect(state.selectedBudgetId, accountIds) {
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        history = history.copy(startDates = null)
        val loaded = mobileSession.insights.tryLoadAccountMovements(state.selectedBudgetId, accountIds, password)
        val dates = loaded?.let { mobileSession.insights.tryLoadAccountStartDates(state.selectedBudgetId, accountIds, password) }
        history = AccountHistory(loaded.orEmpty(), dates)
    }
    return history
}
