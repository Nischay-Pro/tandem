package app.tandemforactual.ui.core.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.tandemforactual.data.actual.ShortMonths

/** What the budget [budgetId] does in a month too short for a date, as its dates are stored; skipping while its release is unknown. */
@Composable
internal fun rememberShortMonths(
    mobileSession: TandemMobileSession,
    budgetId: String,
): ShortMonths {
    val rules by mobileSession.apiClient.shortMonthsByBudget.collectAsState()
    return rules[budgetId] ?: ShortMonths.SKIP
}
