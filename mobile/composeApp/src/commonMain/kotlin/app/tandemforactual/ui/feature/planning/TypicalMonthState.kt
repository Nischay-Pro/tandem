package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.firstFlowDate
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.data.planning.TypicalMonthSource
import app.tandemforactual.data.planning.TypicalMonths
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.selectedSpendingPeriod
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_typical_average
import app.tandemforactual.ui.generated.resources.planning_typical_from_month
import app.tandemforactual.ui.generated.resources.planning_typical_last_month
import app.tandemforactual.ui.generated.resources.planning_typical_so_far

/** The chosen month's income and spending, or a recent average when it isn't over yet; null until counting is built. */
@Composable
internal fun rememberTypicalMonth(
    state: AppState,
    mobileSession: TandemMobileSession,
): TypicalMonth? {
    val counting = rememberAppCounting(state, mobileSession)
    val today = platformTodayIsoDate()
    val chosen = state.selectedSpendingPeriod(today)
    return remember(counting, chosen, today) { counting?.typicalMonth(chosen, today) }
}

/** [chosenMonthId]'s typical month, each month counted over its own period. */
internal fun AppCounting.typicalMonth(
    chosenMonthId: String,
    today: String,
): TypicalMonth =
    TypicalMonths.of(
        { monthId -> flows(window(monthId, today)) },
        book.firstFlowDate()?.let(monthStart::monthOf),
        chosenMonthId,
        monthStart.monthOf(today),
    )

/** [others] and the currencies this typical month left out for want of a rate, each named once. */
internal fun TypicalMonth.missingRates(others: List<String>): List<String> =
    (others + unconverted.keys).filter { it.isNotBlank() }.distinct().sorted()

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
