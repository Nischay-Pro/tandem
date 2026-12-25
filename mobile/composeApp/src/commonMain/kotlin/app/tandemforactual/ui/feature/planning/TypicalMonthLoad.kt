@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.selectedSpendingPeriod
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.loading_content_failed
import app.tandemforactual.ui.generated.resources.planning_typical_average
import app.tandemforactual.ui.generated.resources.planning_typical_from_month
import app.tandemforactual.ui.generated.resources.planning_typical_last_month
import app.tandemforactual.ui.generated.resources.planning_typical_so_far
import org.jetbrains.compose.resources.stringResource

/** The chosen month's typical month as it loads, and a way to try again after a failure. */
internal class TypicalMonthLoad(
    val state: LoadState<TypicalMonth>,
    val retry: () -> Unit,
)

/** The chosen month's income and spending, or a recent average when it isn't over yet; loading until counting is built. */
@Composable
internal fun rememberTypicalMonth(
    state: AppState,
    mobileSession: TandemMobileSession,
): TypicalMonthLoad {
    val counting = rememberAppCounting(state, mobileSession)
    val today = platformTodayIsoDate()
    val chosen = state.selectedSpendingPeriod(today)
    val (load, retry) = produceLoadState(counting, chosen, today) { it.typicalMonth(chosen, today) }
    val loaded by load
    return TypicalMonthLoad(loaded, retry)
}

/** [content] for the typical month once it is worked out, a skeleton while it loads, and the error with a retry when it failed. */
@Composable
internal fun TypicalMonthPage(
    load: TypicalMonthLoad,
    content: @Composable (TypicalMonth) -> Unit,
) {
    when (val shown = load.state) {
        is LoadState.Ready -> {
            content(shown.value)
        }

        is LoadState.Error -> {
            PageColumn(verticalSpacing = TandemSpacing.large) {
                ErrorState(stringResource(Res.string.loading_content_failed), load.retry)
            }
        }

        else -> {
            PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() }
        }
    }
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
