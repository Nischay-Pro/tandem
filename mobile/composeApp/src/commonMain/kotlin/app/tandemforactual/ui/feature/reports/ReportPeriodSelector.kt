@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.design.buttons.PeriodStepper
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.report_range_1y
import app.tandemforactual.ui.generated.resources.report_range_3m
import app.tandemforactual.ui.generated.resources.report_range_3y
import app.tandemforactual.ui.generated.resources.report_range_6m
import app.tandemforactual.ui.generated.resources.report_range_all
import app.tandemforactual.ui.generated.resources.report_range_last_year
import app.tandemforactual.ui.generated.resources.report_range_month
import app.tandemforactual.ui.generated.resources.report_range_year_to_date
import app.tandemforactual.ui.generated.resources.reports_next_end_month
import app.tandemforactual.ui.generated.resources.reports_previous_end_month
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One row of pills picks a single month or a run of months, with the month or range it covers stepped underneath. */
@Composable
internal fun ReportPeriodSelector(
    monthId: String,
    mode: ReportPeriodMode,
    rangePreset: ReportRangePreset,
    availableMonthIds: List<String>,
    currentPeriod: String,
    onMonthChange: (String) -> Unit,
    onPeriodChange: (ReportPeriodMode, ReportRangePreset) -> Unit,
) {
    SurfaceCard {
        Column(
            Modifier.padding(vertical = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            FilterPills(
                reportRangeOptions(includeMonth = true, includeCalendarYears = true),
                if (mode == ReportPeriodMode.MONTH) null else rangePreset,
                { choice -> onPeriodChange(if (choice == null) ReportPeriodMode.MONTH else ReportPeriodMode.RANGE, choice ?: rangePreset) },
                contentPadding = PaddingValues(horizontal = TandemSpacing.large),
            )
            Column(Modifier.padding(horizontal = TandemSpacing.large)) {
                ReportPeriodStepper(monthId, mode, rangePreset, availableMonthIds, currentPeriod, onMonthChange)
            }
        }
    }
}

@Composable
private fun ReportPeriodStepper(
    monthId: String,
    mode: ReportPeriodMode,
    rangePreset: ReportRangePreset,
    availableMonthIds: List<String>,
    currentPeriod: String,
    onMonthChange: (String) -> Unit,
) {
    val window = createReportWindow(monthId, mode, rangePreset, platformTodayIsoDate(), availableMonthIds, currentPeriod)
    val step = { by: Int -> shiftReportMonthId(monthId, by)?.let(onMonthChange) }
    when {
        mode == ReportPeriodMode.MONTH -> {
            PeriodStepper(
                reportMonthLabel(monthId),
                stringResource(Res.string.date_picker_previous_month),
                stringResource(Res.string.date_picker_next_month),
                { step(-1) },
                { step(1) },
            )
        }

        rangePreset.monthCount == null -> {
            window?.let {
                Text(
                    reportMonthRangeLabel(it.startMonthId, it.endMonthId),
                    Modifier.fillMaxWidth(),
                    color = tandemPalette.muted,
                    style = TandemTextStyles.caption,
                    textAlign = TextAlign.Center,
                )
            }
        }

        else -> {
            PeriodStepper(
                window?.let { reportMonthRangeLabel(it.startMonthId, it.endMonthId) } ?: reportMonthLabel(monthId),
                stringResource(Res.string.reports_previous_end_month),
                stringResource(Res.string.reports_next_end_month),
                { step(-1) },
                { step(1) },
            )
        }
    }
}

/** The net worth range: a run of months up to now, or all of the budget's history. */
@Composable
internal fun NetWorthRangePills(
    selected: ReportRangePreset,
    onSelect: (ReportRangePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterPills(
        reportRangeOptions(includeMonth = false, includeCalendarYears = false),
        selected,
        { choice -> choice?.let(onSelect) },
        modifier,
    )
}

@Composable
private fun reportRangeOptions(
    includeMonth: Boolean,
    includeCalendarYears: Boolean,
): List<Pair<ReportRangePreset?, String>> {
    val month: Pair<ReportRangePreset?, String> = null to stringResource(Res.string.report_range_month)
    val presets = ReportRangePreset.entries.filter { includeCalendarYears || !it.isCalendarYear }
    return listOfNotNull(month.takeIf { includeMonth }) + presets.map { it to stringResource(it.shortLabel) }
}

private val ReportRangePreset.isCalendarYear: Boolean
    get() = this == ReportRangePreset.YEAR_TO_DATE || this == ReportRangePreset.LAST_YEAR

private val ReportRangePreset.shortLabel: StringResource
    get() =
        when (this) {
            ReportRangePreset.LAST_3_MONTHS -> Res.string.report_range_3m
            ReportRangePreset.LAST_6_MONTHS -> Res.string.report_range_6m
            ReportRangePreset.LAST_12_MONTHS -> Res.string.report_range_1y
            ReportRangePreset.LAST_3_YEARS -> Res.string.report_range_3y
            ReportRangePreset.ALL_TIME -> Res.string.report_range_all
            ReportRangePreset.YEAR_TO_DATE -> Res.string.report_range_year_to_date
            ReportRangePreset.LAST_YEAR -> Res.string.report_range_last_year
        }
