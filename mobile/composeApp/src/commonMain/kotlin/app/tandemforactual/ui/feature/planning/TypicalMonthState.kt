package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.planning.MonthMoney
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.data.planning.TypicalMonthSource
import app.tandemforactual.data.planning.TypicalMonths
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.incomeCategoryIds
import app.tandemforactual.ui.core.state.isStartingBalancesCategory
import app.tandemforactual.ui.core.state.monthMoneyIn
import app.tandemforactual.ui.core.state.offBudgetAccountIds
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberMonthTransactions
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_typical_average
import app.tandemforactual.ui.generated.resources.planning_typical_from_month
import app.tandemforactual.ui.generated.resources.planning_typical_last_month
import app.tandemforactual.ui.generated.resources.planning_typical_so_far

/** The month's income and spending, or a recent average when the month isn't over yet. */
@Composable
internal fun rememberTypicalMonth(
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary,
): TypicalMonth {
    val records = rememberBudgetTransactions(state, mobileSession)
    val transactions = rememberMonthTransactions(state, mobileSession)
    val today = platformTodayIsoDate()
    val chosen =
        MonthMoney(
            monthMoneyIn(state, month, transactions).first.coerceAtLeast(0),
            (-month.groups.filterNot { it.isIncome }.sumOf { it.activityMinor }).coerceAtLeast(0),
        )
    val income = remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords) { mobileSession.incomeCategoryIds() }
    val offBudget = remember(mobileSession.accountRecords) { mobileSession.offBudgetAccountIds() }
    val startingBalances =
        month.groups
            .filter { it.isIncome }
            .flatMap { it.categories }
            .filter { isStartingBalancesCategory(it.name) }
            .mapTo(mutableSetOf()) { it.id }
    return remember(records, state.selectedMonthId, today, chosen, income, startingBalances, offBudget) {
        TypicalMonths.of(records.orEmpty(), state.selectedMonthId, today, chosen, income, startingBalances, offBudget)
    }
}

/** Says where [typical]'s figures come from. */
internal fun typicalMonthLabel(
    typical: TypicalMonth,
    selectedMonth: String,
): UiText =
    when (typical.source) {
        TypicalMonthSource.CHOSEN_MONTH -> {
            uiText(Res.string.planning_typical_from_month, selectedMonth)
        }

        TypicalMonthSource.RECENT_FULL_MONTHS -> {
            if (typical.fullMonths == 1) {
                uiText(Res.string.planning_typical_last_month)
            } else {
                pluralUiText(Res.plurals.planning_typical_average, typical.fullMonths, typical.fullMonths)
            }
        }

        TypicalMonthSource.MONTH_SO_FAR -> {
            uiText(Res.string.planning_typical_so_far, selectedMonth)
        }
    }
