@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportMode
import app.tandemforactual.data.planning.ReportOptions
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.labelsOffered
import app.tandemforactual.data.planning.legendOffered
import app.tandemforactual.data.planning.trendLinesOffered
import app.tandemforactual.data.planning.withGraph
import app.tandemforactual.data.planning.withMode
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SideBySideOrStacked
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.reports_delete
import app.tandemforactual.ui.generated.resources.reports_from
import app.tandemforactual.ui.generated.resources.reports_graph
import app.tandemforactual.ui.generated.resources.reports_include_current_month
import app.tandemforactual.ui.generated.resources.reports_include_current_period
import app.tandemforactual.ui.generated.resources.reports_match
import app.tandemforactual.ui.generated.resources.reports_match_all
import app.tandemforactual.ui.generated.resources.reports_match_any
import app.tandemforactual.ui.generated.resources.reports_mode
import app.tandemforactual.ui.generated.resources.reports_save_changes
import app.tandemforactual.ui.generated.resources.reports_save_report
import app.tandemforactual.ui.generated.resources.reports_saved
import app.tandemforactual.ui.generated.resources.reports_show_empty_rows
import app.tandemforactual.ui.generated.resources.reports_show_hidden_categories
import app.tandemforactual.ui.generated.resources.reports_show_labels
import app.tandemforactual.ui.generated.resources.reports_show_legend
import app.tandemforactual.ui.generated.resources.reports_show_off_budget
import app.tandemforactual.ui.generated.resources.reports_show_trend_lines
import app.tandemforactual.ui.generated.resources.reports_show_uncategorized
import app.tandemforactual.ui.generated.resources.reports_to
import app.tandemforactual.ui.generated.resources.reports_trim_intervals
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** The delete and save buttons under a custom report. */
@Composable
internal fun CustomReportActions(
    saved: CustomReport?,
    draft: CustomReport,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    ActionButtonRow {
        if (saved != null) {
            TandemActionButton(
                stringResource(Res.string.reports_delete),
                TandemActionButtonTone.DESTRUCTIVE,
                icon = Lucide.Trash2,
            ) {
                onDelete()
            }
        }
        TandemActionButton(
            when {
                saved == null -> stringResource(Res.string.reports_save_report)
                saved == draft -> stringResource(Res.string.reports_saved)
                else -> stringResource(Res.string.reports_save_changes)
            },
            TandemActionButtonTone.PRIMARY,
            icon = Lucide.Save,
            enabled = saved != draft,
        ) {
            onSave()
        }
    }
}

/** The from and to date fields shown for a custom period. */
@Composable
internal fun CustomRangeFields(
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    SideBySideOrStacked(
        listOf(
            { box ->
                Column(box) {
                    DateField(
                        stringResource(Res.string.reports_from),
                        draft.startDate?.ifBlank { null },
                        stringResource(Res.string.date_picker_choose_date),
                    ) { onChange(draft.copy(startDate = it)) }
                }
            },
            { box ->
                Column(box) {
                    DateField(
                        stringResource(Res.string.reports_to),
                        draft.endDate?.ifBlank { null },
                        stringResource(Res.string.date_picker_choose_date),
                    ) { onChange(draft.copy(endDate = it)) }
                }
            },
        ),
        Modifier.padding(horizontal = TandemSpacing.large),
    )
}

/**
 * Actual's switch for whether the month or week still running is part of the period, changeable only for "Last week"
 * and "Last N months".
 */
@Composable
internal fun IncludeCurrentMonthToggle(
    draft: CustomReport,
    release: ActualRelease,
    onChange: (CustomReport) -> Unit,
) {
    // Actual switches it off for "Last month", which from 27.1 it no longer changes.
    val off = draft.range == ReportRange.LAST_MONTH && release.lastMonthEndsLastMonth
    ToggleRow(
        stringResource(
            if (draft.range.shortPeriod) Res.string.reports_include_current_period else Res.string.reports_include_current_month,
        ),
        checked = draft.options.includeCurrentInterval && !off,
        enabled = draft.includeCurrentEditable,
    ) {
        onChange(draft.copy(options = draft.options.copy(includeCurrentInterval = it)))
    }
}

/**
 * Actual's display options: empty rows, off-budget accounts, hidden categories, money with no category and empty
 * intervals at either end.
 */
@Composable
internal fun ReportOptionToggles(
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    val options = draft.options

    fun set(changed: ReportOptions) = onChange(draft.copy(options = changed))
    Column {
        DividerLine()
        ToggleRow(stringResource(Res.string.reports_show_empty_rows), checked = options.showEmpty) { set(options.copy(showEmpty = it)) }
        ToggleRow(stringResource(Res.string.reports_show_off_budget), checked = options.showOffBudget) {
            set(options.copy(showOffBudget = it))
        }
        ToggleRow(stringResource(Res.string.reports_show_hidden_categories), checked = options.showHiddenCategories) {
            set(options.copy(showHiddenCategories = it))
        }
        ToggleRow(stringResource(Res.string.reports_show_uncategorized), checked = options.showUncategorized) {
            set(options.copy(showUncategorized = it))
        }
        ToggleRow(stringResource(Res.string.reports_trim_intervals), checked = options.trimIntervals) {
            set(options.copy(trimIntervals = it))
        }
    }
}

/**
 * Whether a row must match every filter or any one, offered once two kinds of filter are kept, as Actual shows its
 * filter bar. Budgeted hides account and payee filters but keeps them, and with "any" they still let every category
 * row show, so the choice stays.
 */
@Composable
internal fun ReportMatchPills(
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    if (listOf(draft.accountIds, draft.categoryIds, draft.payeeIds).count { it.isNotEmpty() } < 2) return
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        ControlLabel(stringResource(Res.string.reports_match))
        WrappingFilterPills(
            listOf(false to stringResource(Res.string.reports_match_all), true to stringResource(Res.string.reports_match_any)),
            draft.matchAny,
            { onChange(draft.copy(matchAny = it)) },
            modifier = Modifier.padding(horizontal = TandemSpacing.large),
        )
    }
}

@Composable
internal fun ControlLabel(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = TandemSpacing.large),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
    )
}

internal fun String?.isIsoDate() = this != null && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(this)

/** Actual's mode and graph choices: each mode offers its own graphs, and a change keeps the rest of the report valid. */
@Composable
internal fun ReportGraphPills(
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    ControlLabel(stringResource(Res.string.reports_mode))
    WrappingFilterPills(
        ReportMode.entries.map { it to stringResource(it.label) },
        draft.mode,
        { onChange(draft.withMode(it)) },
        modifier = Modifier.padding(horizontal = TandemSpacing.large),
    )
    ControlLabel(stringResource(Res.string.reports_graph))
    WrappingFilterPills(
        draft.mode.graphs.map { it to stringResource(it.label) },
        draft.graph,
        { onChange(draft.withGraph(it)) },
        modifier = Modifier.padding(horizontal = TandemSpacing.large),
    )
}

/**
 * Actual's legend, labels and trend line switches. The legend and labels are kept on this device for the budget, and as
 * in Actual a graph without them turns them off; trend lines are saved with the report and drawn on a line graph.
 */
@Composable
internal fun ReportViewToggles(
    state: AppState,
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    LaunchedEffect(state.selectedBudgetId, draft.mode, draft.graph) {
        if (!draft.legendOffered) state.setReportView(ReportView.LEGEND, false)
        if (!draft.labelsOffered) state.setReportView(ReportView.LABELS, false)
    }
    Column {
        DividerLine()
        ToggleRow(
            stringResource(Res.string.reports_show_legend),
            checked = state.reportView(ReportView.LEGEND) && draft.legendOffered,
            enabled = draft.legendOffered,
        ) { state.setReportView(ReportView.LEGEND, it) }
        ToggleRow(
            stringResource(Res.string.reports_show_labels),
            checked = state.reportView(ReportView.LABELS) && draft.labelsOffered,
            enabled = draft.labelsOffered,
        ) { state.setReportView(ReportView.LABELS, it) }
        ToggleRow(
            stringResource(Res.string.reports_show_trend_lines),
            checked = draft.showTrendLines && draft.trendLinesOffered,
            enabled = draft.trendLinesOffered,
        ) { onChange(draft.copy(showTrendLines = it)) }
    }
}
