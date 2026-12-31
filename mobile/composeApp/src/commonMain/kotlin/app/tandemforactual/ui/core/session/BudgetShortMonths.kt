package app.tandemforactual.ui.core.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ShortMonths

/** What the budget [budgetId] does in a month too short for a date, as its dates are stored; skipping while its release is unknown. */
@Composable
internal fun rememberShortMonths(
    mobileSession: TandemMobileSession,
    budgetId: String,
): ShortMonths = rememberKnownRelease(mobileSession, budgetId)?.shortMonths ?: ShortMonths.SKIP

/** The Actual release whose rules the budget [budgetId] follows: its own server's, else the one last heard from. */
@Composable
internal fun rememberBudgetRelease(
    mobileSession: TandemMobileSession,
    budgetId: String,
): ActualRelease = rememberKnownRelease(mobileSession, budgetId) ?: ActualRelease.of(mobileSession.serverVersions?.actual)

@Composable
private fun rememberKnownRelease(
    mobileSession: TandemMobileSession,
    budgetId: String,
): ActualRelease? {
    val releases by mobileSession.apiClient.releaseByBudget.collectAsState()
    return releases[budgetId]
}
