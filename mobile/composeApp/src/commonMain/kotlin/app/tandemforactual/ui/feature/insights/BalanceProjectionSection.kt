@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.BalanceProjection
import app.tandemforactual.data.planning.BalanceProjections
import app.tandemforactual.data.planning.UnscheduledFlow
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.amountRangeLabels
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.isStartingBalancesCategory
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.produceLanding
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.design.charts.BandChart
import app.tandemforactual.ui.design.charts.BandChartLegend
import app.tandemforactual.ui.design.charts.ChartBand
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_projection_between
import app.tandemforactual.ui.generated.resources.insights_projection_chart
import app.tandemforactual.ui.generated.resources.insights_projection_detail
import app.tandemforactual.ui.generated.resources.insights_projection_dips_expected
import app.tandemforactual.ui.generated.resources.insights_projection_dips_possible
import app.tandemforactual.ui.generated.resources.insights_projection_expected
import app.tandemforactual.ui.generated.resources.insights_projection_in_months
import app.tandemforactual.ui.generated.resources.insights_projection_months
import app.tandemforactual.ui.generated.resources.insights_projection_no_history
import app.tandemforactual.ui.generated.resources.insights_projection_no_range
import app.tandemforactual.ui.generated.resources.insights_projection_note
import app.tandemforactual.ui.generated.resources.insights_projection_range
import app.tandemforactual.ui.generated.resources.insights_projection_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val HORIZON_MONTHS = listOf(3, 6, 12, 24)
private const val HISTORY_MONTHS = 6
private const val PLACEHOLDER_ROWS = 5

private class ProjectionModel(
    val projection: BalanceProjection,
    val flow: UnscheduledFlow,
)

/** The on-budget [accounts] in the budget's currency, for their schedules and history, their total at the end of today, and later-dated [posted] rows by date. */
internal class ProjectionStart(
    val accounts: List<LiveAccountSummary>,
    val balanceMinor: Long,
    val posted: List<Pair<String, Long>>,
)

/**
 * Projects [start] months ahead: schedules on their days plus the average month of
 * everything else, with an optimistic and a pessimistic line from how much recent months strayed from that average.
 */
@Composable
internal fun BalanceProjectionSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    start: ProjectionStart,
    schedules: List<LiveScheduleSummary>,
    converter: BudgetCurrencyConverter,
) {
    var months by rememberSaveable { mutableStateOf(6) }
    var scrub by remember(months) { mutableStateOf<Int?>(null) }
    val today = platformTodayIsoDate()
    val model = rememberProjectionModel(state, mobileSession, start, schedules, converter, today, months)
    if (model == null) {
        ProjectionPlaceholder()
        return
    }
    val projection = model.projection
    val end = ActualDates.addDays(today, projection.days.last())
    val ranges = amountRangeLabels(state, projection.pessimistic, projection.optimistic)
    SectionCard(stringResource(Res.string.insights_projection_title), stringResource(Res.string.insights_projection_detail)) {
        SectionCardBody {
            ProjectionHeadline(state, model, months, today, scrub)
            BandChart(
                projection.expected,
                listOf(ChartBand(projection.pessimistic, projection.optimistic, outlined = true)),
                pluralStringResource(Res.plurals.insights_projection_chart, months, months),
                selected = scrub,
                accessibilityPointDescription = { index ->
                    val date = formatLiveDate(ActualDates.addDays(today, projection.days[index]))
                    "$date, ${state.maskedCurrency(projection.expected[index])}, ${ranges[index]}"
                },
                edgeLabels = formatLiveDate(today) to formatLiveDate(end),
                onScrub = { scrub = it },
            )
            BandChartLegend(
                stringResource(Res.string.insights_projection_expected),
                listOf(stringResource(Res.string.insights_projection_range)),
            )
            WrappingFilterPills(
                HORIZON_MONTHS.map { it to pluralStringResource(Res.plurals.insights_projection_months, it, it) },
                months,
                { months = it },
            )
            ProjectionWarnings(state, projection)
            ProjectionNote(model.flow)
        }
    }
}

/** Holds the card's place while its figures are worked out, so what is below it doesn't move once they arrive. */
@Composable
private fun ProjectionPlaceholder() {
    SectionCard(stringResource(Res.string.insights_projection_title), stringResource(Res.string.insights_projection_detail)) {
        SkeletonRows(count = PLACEHOLDER_ROWS)
    }
}

/** The month history and the schedules over the longest horizon, worked out away from the main thread; null while loading. */
@Composable
private fun rememberProjectionModel(
    state: AppState,
    mobileSession: TandemMobileSession,
    start: ProjectionStart,
    schedules: List<LiveScheduleSummary>,
    converter: BudgetCurrencyConverter,
    today: String,
    months: Int,
): ProjectionModel? {
    val accounts = start.accounts
    val records = rememberBudgetTransactions(state, mobileSession)
    val ids = remember(accounts) { accounts.mapTo(mutableSetOf()) { it.id } }
    val skipped =
        remember(mobileSession.categoryRecords) {
            mobileSession.categoryRecords.filter { isStartingBalancesCategory(it.recordName()) }.mapTo(mutableSetOf()) { it.recordId }
        }
    val history by produceLanding<List<SearchableBudgetTransaction>, List<Long>?>(null, records, {
        null
    }, state.selectedBudgetId, ids, skipped, today, converter) { list ->
        BalanceProjections.monthlyNets(list, ids, skipped, today, HISTORY_MONTHS) { id, amount -> converter.convert(id, amount) }
    }
    val events =
        remember(schedules, accounts, today, converter) {
            val end = ActualDates.addDays(today, BalanceProjections.daysIn(HORIZON_MONTHS.last()))
            cashFlowEvents(schedules, accounts, today, end) { id, amount -> if (id == null) amount else converter.convert(id, amount) }
        }
    val balance = start.balanceMinor
    val posted = start.posted
    return remember(history, events, balance, posted, months, today) {
        history?.let { nets ->
            val yearAhead = ActualDates.addDays(today, 365)
            val scheduled = events.filter { it.overdueSince == null && it.date < yearAhead }.sumOf { it.amountMinor } / 12
            val flow = BalanceProjections.unscheduled(nets, scheduled)
            val dated = events.map { it.date to it.amountMinor } + posted
            ProjectionModel(BalanceProjections.project(balance, today, BalanceProjections.daysIn(months), dated, flow), flow)
        }
    }
}

/** The expected balance at the end of the horizon, or on the scrubbed day, and the likely range around it. */
@Composable
private fun ProjectionHeadline(
    state: AppState,
    model: ProjectionModel,
    months: Int,
    today: String,
    scrub: Int?,
) {
    val palette = tandemPalette
    val projection = model.projection
    val index = scrub ?: projection.days.lastIndex
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            if (scrub != null) {
                formatLiveDate(ActualDates.addDays(today, projection.days[index]))
            } else {
                pluralStringResource(Res.plurals.insights_projection_in_months, months, months)
            },
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            state.maskedCurrency(projection.expected[index]),
            color = if (projection.expected[index] < 0) palette.negative else palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        if (model.flow.spreadMinor > 0) {
            Text(
                stringResource(
                    Res.string.insights_projection_between,
                    state.maskedCurrency(projection.pessimistic[index]),
                    state.maskedCurrency(projection.optimistic[index]),
                ),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
        }
    }
}

/** Warns when the expected line, or failing that the pessimistic one, goes below zero. */
@Composable
private fun ProjectionWarnings(
    state: AppState,
    projection: BalanceProjection,
) {
    val expected = projection.expectedLow
    val pessimistic = projection.pessimisticLow
    when {
        expected.minor < 0 -> {
            InlineMessage(
                stringResource(
                    Res.string.insights_projection_dips_expected,
                    state.maskedCurrency(expected.minor),
                    formatLiveDate(expected.date),
                ),
                InlineMessageKind.WARNING,
            )
        }

        pessimistic.minor < 0 -> {
            InlineMessage(
                stringResource(
                    Res.string.insights_projection_dips_possible,
                    state.maskedCurrency(pessimistic.minor),
                    formatLiveDate(pessimistic.date),
                ),
                InlineMessageKind.INFO,
            )
        }
    }
}

/** Where the projection's figures come from. */
@Composable
private fun ProjectionNote(flow: UnscheduledFlow) {
    val palette = tandemPalette
    Text(
        when (flow.months) {
            0 -> stringResource(Res.string.insights_projection_no_history)
            1 -> stringResource(Res.string.insights_projection_no_range)
            else -> pluralStringResource(Res.plurals.insights_projection_note, flow.months, flow.months)
        },
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
}
