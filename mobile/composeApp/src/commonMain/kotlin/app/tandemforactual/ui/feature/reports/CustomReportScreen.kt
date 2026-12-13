@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportFlow
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.ui.core.MAX_REPORT_CHART_ROWS
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.incomeCategoryIds
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.UnsavedChangesGuard
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.bank_show
import app.tandemforactual.ui.generated.resources.reports_chart
import app.tandemforactual.ui.generated.resources.reports_custom_enter_dates
import app.tandemforactual.ui.generated.resources.reports_custom_more_in_table
import app.tandemforactual.ui.generated.resources.reports_custom_nothing_matches
import app.tandemforactual.ui.generated.resources.reports_custom_nothing_matches_detail
import app.tandemforactual.ui.generated.resources.reports_custom_summary
import app.tandemforactual.ui.generated.resources.reports_delete
import app.tandemforactual.ui.generated.resources.reports_delete_message
import app.tandemforactual.ui.generated.resources.reports_delete_title
import app.tandemforactual.ui.generated.resources.reports_each_month_from
import app.tandemforactual.ui.generated.resources.reports_each_period_from
import app.tandemforactual.ui.generated.resources.reports_group_by
import app.tandemforactual.ui.generated.resources.reports_interval
import app.tandemforactual.ui.generated.resources.reports_largest_first
import app.tandemforactual.ui.generated.resources.reports_noun_account
import app.tandemforactual.ui.generated.resources.reports_noun_category
import app.tandemforactual.ui.generated.resources.reports_noun_payee
import app.tandemforactual.ui.generated.resources.reports_period
import app.tandemforactual.ui.generated.resources.session_dot_pair
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val MIN_TREND_MONTHS = 3

/** Builds a report from a period, a grouping and filters, shows it as a chart and a table, and saves it by name. */
@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun CustomReportScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val submit = rememberSubmitOnce()
    val saved = mobileSession.planning.customReports.firstOrNull { it.id == state.selectedCustomReportId }
    var justSaved by remember { mutableStateOf<CustomReport?>(null) }
    var draft by remember(state.selectedCustomReportId) {
        mutableStateOf(customReportDraft(state.selectedCustomReportId, saved, justSaved))
    }
    val baseline = customReportDraft(state.selectedCustomReportId, saved, justSaved)
    UnsavedChangesGuard(state, AppRoute.CUSTOM_REPORT, draft != baseline)
    var naming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<ReportFilterKind?>(null) }
    val names = mobileSession.rememberRecordNames()
    val customValid = draft.customDatesValid()
    val result = rememberCustomReportResult(state, mobileSession, draft)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        ReportControls(draft, names, { draft = it }, { picking = it })
        CustomReportOutcome(state, draft, names, customValid, result)
        CustomReportActions(saved, draft, onDelete = { confirmDelete = true }) {
            if (saved == null) {
                naming = true
            } else {
                submit.attempt { mobileSession.planning.saveCustomReport(state.selectedBudgetId, draft) }
            }
        }
    }
    val defaultName = draft.defaultName().resolve()
    val suggestedName = draft.name.ifBlank { defaultName }
    ReportNameSheet(naming, suggestedName, { naming = false }) { name ->
        val report = draft.copy(id = draft.id.ifBlank { Uuid.random().toString() }, name = name)
        submit.attempt {
            if (!mobileSession.planning.saveCustomReport(state.selectedBudgetId, report)) return@attempt
            justSaved = report
            draft = report
            state.selectedCustomReportId = report.id
            state.selectedCustomReportName = report.name
            naming = false
        }
    }
    picking?.let { kind ->
        ReportFilterChoiceSheet(kind, names, draft, { picking = null }) { draft = it }
    }
    if (confirmDelete && saved != null) {
        DeleteReportDialog(saved, onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            submit.attempt {
                if (mobileSession.planning.deleteCustomReport(state.selectedBudgetId, saved.id)) {
                    state.unsavedChangesRoute = null
                    navigation.back()
                }
            }
        }
    }
}

@Composable
private fun rememberCustomReportResult(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: CustomReport,
): CustomReportResult? {
    val converter = mobileSession.budgetCurrencyConverter(state)
    val records = rememberBudgetTransactions(state, mobileSession)
    val transactions = remember(records, converter) { records?.let { converter.transactionsInBudgetCurrency(it) } }
    val income = remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords) { mobileSession.incomeCategoryIds() }
    val today = platformTodayIsoDate()
    val customValid = draft.customDatesValid()
    val monthStart = state.monthStart
    return remember(draft, transactions, income, today, customValid, monthStart) {
        if (customValid) transactions?.let { runInPeriods(draft, it, income, today, monthStart) } else null
    }
}

@Composable
private fun DeleteReportDialog(
    saved: CustomReport,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        stringResource(Res.string.reports_delete_title, saved.name),
        stringResource(Res.string.reports_delete_message),
        stringResource(Res.string.reports_delete),
        stringResource(Res.string.accounts_cancel),
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun CustomReportOutcome(
    state: AppState,
    draft: CustomReport,
    names: RecordNames,
    customValid: Boolean,
    result: CustomReportResult?,
) {
    if (customValid) {
        LoadingContent(
            LoadState.of(result) { it.count == 0 },
            empty = {
                EmptyStateCard(
                    stringResource(Res.string.reports_custom_nothing_matches),
                    stringResource(Res.string.reports_custom_nothing_matches_detail),
                )
            },
        ) { ReportResult(state, draft, it, names) }
    } else {
        InlineMessage(stringResource(Res.string.reports_custom_enter_dates), InlineMessageKind.INFO)
    }
}

/** Lets the person pick which accounts, categories or payees a custom report includes. */
@Composable
private fun ReportFilterChoiceSheet(
    kind: ReportFilterKind,
    names: RecordNames,
    draft: CustomReport,
    onDismiss: () -> Unit,
    onDraftChange: (CustomReport) -> Unit,
) {
    val options =
        when (kind) {
            ReportFilterKind.ACCOUNTS -> names.accounts
            ReportFilterKind.CATEGORIES -> names.categories
            ReportFilterKind.PAYEES -> names.payees
        }.entries
            .sortedBy { it.value.lowercase() }
            .map { it.key to it.value }
    ChoiceSheet(stringResource(kind.title), options, kind.selected(draft).toSet(), onDismiss) { chosen ->
        onDraftChange(kind.apply(draft, options.map { it.first }.filter { it in chosen }))
        onDismiss()
    }
}

@Composable
private fun ReportControls(
    draft: CustomReport,
    names: RecordNames,
    onChange: (CustomReport) -> Unit,
    onPick: (ReportFilterKind) -> Unit,
) {
    SurfaceCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = TandemSpacing.large)
                .animateContentSize(tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS)),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            ControlLabel(stringResource(Res.string.bank_show))
            FilterPills(
                ReportFlow.entries.map { it to stringResource(it.label) },
                draft.flow,
                { onChange(draft.copy(flow = it)) },
                contentPadding = PaddingValues(horizontal = TandemSpacing.large),
            )
            ControlLabel(stringResource(Res.string.reports_group_by))
            FilterPills(
                ReportGrouping.entries.map { it to stringResource(it.label) },
                draft.grouping,
                { onChange(draft.copy(grouping = it)) },
                contentPadding = PaddingValues(horizontal = TandemSpacing.large),
            )
            ControlLabel(stringResource(Res.string.reports_period))
            FilterPills(
                ReportRange.entries.map { it to stringResource(it.label) },
                draft.range,
                { onChange(draft.copy(range = it)) },
                contentPadding = PaddingValues(horizontal = TandemSpacing.large),
            )
            if (draft.range == ReportRange.CUSTOM) CustomRangeFields(draft, onChange)
            ControlLabel(stringResource(Res.string.reports_interval))
            FilterPills(
                ReportInterval.entries.map { it to stringResource(it.label) },
                draft.interval,
                { onChange(draft.copy(interval = it)) },
                contentPadding = PaddingValues(horizontal = TandemSpacing.large),
            )
            ReportFilterRows(draft, names, onPick)
        }
    }
}

/** One row per filter kind, summarising what the report includes. */
@Composable
private fun ReportFilterRows(
    draft: CustomReport,
    names: RecordNames,
    onPick: (ReportFilterKind) -> Unit,
) {
    val palette = tandemPalette
    Column {
        ReportFilterKind.entries.forEach { kind ->
            DividerLine()
            val chosen = kind.selected(draft)
            ListRow(
                stringResource(kind.title),
                when {
                    chosen.isEmpty() -> {
                        stringResource(kind.all)
                    }

                    chosen.size <= 2 -> {
                        chosen.joinToString {
                            when (kind) {
                                ReportFilterKind.ACCOUNTS -> names.group(ReportGrouping.ACCOUNT, it)
                                ReportFilterKind.CATEGORIES -> names.category(it)
                                ReportFilterKind.PAYEES -> names.group(ReportGrouping.PAYEE, it)
                            }
                        }
                    }

                    else -> {
                        pluralStringResource(kind.chosenCount, chosen.size, chosen.size)
                    }
                },
                leading = RowLeading.None,
                options = ListRowOptions(dense = true, trailingColor = palette.muted),
                onClick = { onPick(kind) },
            )
        }
    }
}

@Composable
private fun ReportResult(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: RecordNames,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(
                Res.string.session_dot_pair,
                stringResource(report.flow.label),
                "${formatLiveDate(result.from)} – ${formatLiveDate(result.to)}",
            ),
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            state.maskedCurrency(result.totalMinor),
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
            style = tabularTextStyle,
        )
        Text(
            pluralStringResource(
                Res.plurals.reports_custom_summary,
                result.count,
                result.count,
                result.rows.size,
                groupNoun(report.grouping, result.rows.size),
            ),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
    if (report.interval == ReportInterval.NONE) {
        if (result.months.size >= MIN_TREND_MONTHS) {
            CustomReportTrend(
                state,
                report,
                result.months.map { reportMonthLabelShort(it.first) to it.second },
                result.from,
                Res.string.reports_each_month_from,
            )
        }
        CustomReportGroups(state, report, result, names)
        ReportTable(state, report, result, names)
    } else {
        val labels = result.intervals.map { reportIntervalLabel(report.interval, it).resolve() }
        if (result.intervals.size >= 2) {
            CustomReportTrend(state, report, labels.zip(result.intervalTotals), result.from, Res.string.reports_each_period_from)
        }
        CustomReportIntervalTrend(state, report, result, names, groupNoun(report.grouping))
        CustomReportIntervalTable(state, report, result, names)
    }
}

@Composable
private fun CustomReportGroups(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    names: RecordNames,
) {
    val palette = tandemPalette
    SectionCard(stringResource(Res.string.reports_chart), stringResource(Res.string.reports_largest_first, groupNoun(report.grouping))) {
        val top = result.rows.take(MAX_REPORT_CHART_ROWS)
        val largest = top.maxOf { kotlin.math.abs(it.totalMinor) }.coerceAtLeast(1)
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            top.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            names.group(report.grouping, row.key),
                            Modifier.weight(1f).padding(end = TandemSpacing.small),
                            color = palette.text,
                            fontSize = TandemTypography.compactBody,
                        )
                        Text(
                            state.maskedCurrency(row.totalMinor),
                            color = palette.text,
                            fontSize = TandemTypography.compactBody,
                            style = tabularTextStyle,
                        )
                    }
                    ProgressBar(
                        kotlin.math.abs(row.totalMinor).toFloat() / largest,
                        if (row.totalMinor < 0) palette.negative else palette.accent,
                    )
                }
            }
            if (result.rows.size > top.size) {
                Text(
                    stringResource(Res.string.reports_custom_more_in_table, result.rows.size - top.size),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

@Composable
private fun groupNoun(
    grouping: ReportGrouping,
    count: Int = 2,
): String =
    when (grouping) {
        ReportGrouping.CATEGORY -> pluralStringResource(Res.plurals.reports_noun_category, count)
        ReportGrouping.PAYEE -> pluralStringResource(Res.plurals.reports_noun_payee, count)
        ReportGrouping.ACCOUNT -> pluralStringResource(Res.plurals.reports_noun_account, count)
    }
