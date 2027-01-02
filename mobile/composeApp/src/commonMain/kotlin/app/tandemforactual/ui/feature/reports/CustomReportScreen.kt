@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportInterval
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.ReportSort
import app.tandemforactual.data.planning.ReportSpecialRow
import app.tandemforactual.data.planning.offers
import app.tandemforactual.data.planning.sortOffered
import app.tandemforactual.data.planning.sortedForReport
import app.tandemforactual.data.planning.withGrouping
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.rememberBudgetRelease
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.tags.rememberBudgetTags
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.CountingNotes
import app.tandemforactual.ui.core.ui.UnsavedChangesGuard
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_show
import app.tandemforactual.ui.generated.resources.reports_custom_nothing_matches
import app.tandemforactual.ui.generated.resources.reports_custom_nothing_matches_detail
import app.tandemforactual.ui.generated.resources.reports_delete
import app.tandemforactual.ui.generated.resources.reports_delete_message
import app.tandemforactual.ui.generated.resources.reports_delete_title
import app.tandemforactual.ui.generated.resources.reports_group_by
import app.tandemforactual.ui.generated.resources.reports_interval
import app.tandemforactual.ui.generated.resources.reports_period
import app.tandemforactual.ui.generated.resources.reports_row_transfers
import app.tandemforactual.ui.generated.resources.reports_row_uncategorized_off_budget
import app.tandemforactual.ui.generated.resources.reports_row_untagged
import app.tandemforactual.ui.generated.resources.reports_sort_by
import app.tandemforactual.ui.generated.resources.reports_tags_unsaved
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Builds a report from a period, a grouping and filters, shows it as a chart and a table, and saves it by name. */
@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun CustomReportScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val submit = rememberSubmitOnce()
    val budgetId = state.selectedBudgetId
    val saved = mobileSession.planning.customReports.firstOrNull { it.id == state.selectedCustomReportId }
    var justSaved by remember { mutableStateOf<CustomReport?>(null) }
    val read = mobileSession.planning.planningRead
    val restored = remember { state.formSnapshots.take(CUSTOM_REPORT_FORM, state.selectedBudgetId)?.let(RestoredReport::decode) }
    val baseline = customReportDraft(state.selectedCustomReportId, saved, justSaved)
    var draft by remember(state.selectedCustomReportId, read) {
        mutableStateOf(restored.draftOr(state.selectedCustomReportId, saved, baseline).takeIf { read || saved == null } ?: baseline)
    }
    CustomReportRestoreEffect(state, mobileSession, draft, baseline, read && restored.changedElsewhere(state.selectedCustomReportId, saved))
    ClosedWhenSubmitted(state, mobileSession, NEW_REPORT_FORM) { draft = baseline }
    UnsavedChangesGuard(state, AppRoute.CUSTOM_REPORT, draft != baseline)
    var naming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<ReportFilterKind?>(null) }
    val names = mobileSession.rememberReportNames(state.selectedBudgetId)
    val result = rememberCustomReportResult(state, mobileSession, draft, names)
    val release = rememberBudgetRelease(mobileSession, budgetId)
    PageColumn(verticalSpacing = TandemSpacing.large) {
        ReportControls(state, draft, release, names, { draft = it }, { picking = it })
        CustomReportOutcome(state, navigation, draft, names, draft.notice(draft.customDatesValid(), release), result)
        CustomReportActions(saved, draft, onDelete = { confirmDelete = true }) {
            if (saved == null) {
                naming = true
            } else {
                submit.attempt { mobileSession.keepReport(state.selectedBudgetId, draft) }
            }
        }
    }
    val defaultName = draft.defaultName().resolve()
    val suggestedName = draft.name.ifBlank { defaultName }
    ReportNameSheet(naming, suggestedName, { naming = false }) { name ->
        val report = draft.copy(id = draft.id.ifBlank { Uuid.random().toString() }, name = name)
        submit.attempt {
            if (!state.submitting(NEW_REPORT_FORM) { mobileSession.keepReport(state.selectedBudgetId, report) }) return@attempt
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
                if (mobileSession.finishing(budgetId) { mobileSession.planning.deleteCustomReport(it, saved.id) }) {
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
    names: ReportNames,
): CustomReportResult? {
    val inputs = rememberCustomReportInputs(state, mobileSession)
    val today = platformTodayIsoDate()
    val customValid = draft.customDatesValid()
    return remember(draft, inputs, today, customValid) {
        inputs?.takeIf { customValid && draft.runsOn(it.release) }?.let {
            runInPeriods(
                draft,
                it.transactions,
                it.counting,
                today,
                it.release,
                it.extras,
            ).sortedForReport(draft) { grouping, row -> names.row(grouping, row) }
        }
    }
}

@Composable
private fun TandemMobileSession.rememberReportNames(budgetId: String): ReportNames {
    val records = rememberRecordNames()
    val tags by rememberBudgetTags(this, budgetId)
    val own =
        mapOf(
            ReportSpecialRow.UNTAGGED to stringResource(Res.string.reports_row_untagged),
            ReportSpecialRow.UNCATEGORIZED to records.fallbacks.uncategorized,
            ReportSpecialRow.TRANSFERS to stringResource(Res.string.reports_row_transfers),
            ReportSpecialRow.OFF_BUDGET to stringResource(Res.string.bank_off_budget),
            ReportSpecialRow.UNCATEGORIZED_AND_OFF_BUDGET to stringResource(Res.string.reports_row_uncategorized_off_budget),
        )
    return remember(records, categoryGroupRecords, own, tags) {
        ReportNames(
            records,
            categoryGroupRecords.mapNotNull { r -> r.recordName()?.let { r.recordId to it } }.toMap(),
            own,
            tags.filterNot { it.hidden }.associate { it.id to it.name },
        )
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

/** Whether a by-tag [result] has no tag to list, so every row is untagged until tags are saved. */
internal fun CustomReport.needsSavedTagsHint(result: CustomReportResult): Boolean =
    grouping == ReportGrouping.TAG && result.tagScope.isEmpty()

@Composable
private fun CustomReportOutcome(
    state: AppState,
    navigation: AppNavigation,
    draft: CustomReport,
    names: ReportNames,
    notice: StringResource?,
    result: CustomReportResult?,
) {
    if (notice == null) {
        LoadingContent(
            LoadState.of(result) { it.count == 0 },
            empty = {
                EmptyStateCard(
                    stringResource(Res.string.reports_custom_nothing_matches),
                    stringResource(Res.string.reports_custom_nothing_matches_detail),
                )
            },
        ) {
            ReportResult(state, navigation, draft, it, names)
            if (draft.needsSavedTagsHint(it)) {
                InlineMessage(stringResource(Res.string.reports_tags_unsaved), InlineMessageKind.INFO)
            }
            CountingNotes(state, null, it.unconverted)
        }
    } else {
        InlineMessage(stringResource(notice), InlineMessageKind.INFO)
    }
}

/** Lets the person pick which accounts, categories or payees a custom report includes. */
@Composable
private fun ReportFilterChoiceSheet(
    kind: ReportFilterKind,
    names: ReportNames,
    draft: CustomReport,
    onDismiss: () -> Unit,
    onDraftChange: (CustomReport) -> Unit,
) {
    val options = names.options(kind, kind.selected(draft))
    ChoiceSheet(
        stringResource(kind.title),
        options,
        kind.selected(draft).toSet(),
        onDismiss,
        kind.search,
    ) { chosen ->
        onDraftChange(kind.apply(draft, options.map { it.first }.filter { it in chosen }))
        onDismiss()
    }
}

@Composable
private fun ReportControls(
    state: AppState,
    draft: CustomReport,
    release: ActualRelease,
    names: ReportNames,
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
            ReportGraphPills(draft, onChange)
            ControlLabel(stringResource(Res.string.bank_show))
            WrappingFilterPills(
                ReportBalance.entries.filter(draft::offers).map { it to stringResource(it.label) },
                draft.balanceType,
                { onChange(draft.withBalance(it)) },
                modifier = Modifier.padding(horizontal = TandemSpacing.large),
            )
            ControlLabel(stringResource(Res.string.reports_group_by))
            WrappingFilterPills(
                ReportGrouping.entries.filter(draft::offers).map { it to stringResource(it.label) },
                draft.grouping,
                { onChange(draft.withGrouping(it)) },
                modifier = Modifier.padding(horizontal = TandemSpacing.large),
            )
            ControlLabel(stringResource(Res.string.reports_period))
            WrappingFilterPills(
                ReportRange.entries.filter(draft.interval::offers).map { it to stringResource(it.label) },
                draft.range,
                { onChange(draft.copy(range = it)) },
                modifier = Modifier.padding(horizontal = TandemSpacing.large),
            )
            if (draft.range == ReportRange.CUSTOM) CustomRangeFields(draft, onChange)
            IncludeCurrentMonthToggle(draft, release, onChange)
            ControlLabel(stringResource(Res.string.reports_interval))
            WrappingFilterPills(
                ReportInterval.entries
                    .filter { it.offeredOn(release) && draft.balanceType.offers(it) }
                    .map { it to stringResource(it.label) },
                draft.interval,
                { onChange(draft.withInterval(it)) },
                modifier = Modifier.padding(horizontal = TandemSpacing.large),
            )
            if (draft.sortOffered) {
                ControlLabel(stringResource(Res.string.reports_sort_by))
                WrappingFilterPills(
                    ReportSort.entries.map { it to stringResource(it.label) },
                    draft.sortBy,
                    { onChange(draft.copy(sortBy = it)) },
                    modifier = Modifier.padding(horizontal = TandemSpacing.large),
                )
            }
            ReportFilterRows(draft, names, onPick)
            ReportMatchPills(draft, onChange)
            ReportOptionToggles(draft, onChange)
            ReportViewToggles(state, draft, onChange)
        }
    }
}

/** One row per filter kind, summarising what the report includes. */
@Composable
private fun ReportFilterRows(
    draft: CustomReport,
    names: ReportNames,
    onPick: (ReportFilterKind) -> Unit,
) {
    val palette = tandemPalette
    Column {
        ReportFilterKind.entries.filter { it.offered(draft) }.forEach { kind ->
            DividerLine()
            val chosen = kind.selected(draft)
            ListRow(
                stringResource(kind.title),
                when {
                    chosen.isEmpty() -> {
                        stringResource(kind.all)
                    }

                    chosen.size <= 2 -> {
                        chosen.joinToString { names.picked(kind, it) }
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
    navigation: AppNavigation,
    report: CustomReport,
    result: CustomReportResult,
    names: ReportNames,
) {
    ReportHeadline(state, report, result)
    CustomReportGraph(state, navigation, report, result, names)
}

private const val NEW_REPORT_FORM = "custom-report-new"

private suspend fun TandemMobileSession.keepReport(
    budgetId: String,
    report: CustomReport,
): Boolean = finishing(budgetId) { budget -> planning.saveCustomReport(budget, report) }
