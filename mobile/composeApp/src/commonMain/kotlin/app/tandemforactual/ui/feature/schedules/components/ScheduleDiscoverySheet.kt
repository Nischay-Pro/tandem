@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.markDate
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DATE_OP_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.scheduleRepeatLabel
import app.tandemforactual.ui.core.session.BudgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.rememberShortMonths
import app.tandemforactual.ui.core.session.scheduleAddingWork
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.schedules.DISCOVERY_FORM
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_discovery_approx_amount
import app.tandemforactual.ui.generated.resources.schedules_discovery_add
import app.tandemforactual.ui.generated.resources.schedules_discovery_choose
import app.tandemforactual.ui.generated.resources.schedules_discovery_failed
import app.tandemforactual.ui.generated.resources.schedules_discovery_intro
import app.tandemforactual.ui.generated.resources.schedules_discovery_next
import app.tandemforactual.ui.generated.resources.schedules_discovery_none
import app.tandemforactual.ui.generated.resources.schedules_discovery_none_detail
import app.tandemforactual.ui.generated.resources.schedules_discovery_partial
import app.tandemforactual.ui.generated.resources.schedules_recurring_title
import com.composables.icons.lucide.CalendarSearch
import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The new schedule Actual's "Find schedules" creates from a found payment: no name, linked to every payment it matches. */
internal fun DiscoveredSchedule.createFields(): JsonObject =
    buildJsonObject {
        put("discovered", true)
        put(ACCOUNT_ID_FIELD, accountId)
        put(PAYEE_ID_FIELD, payeeId)
        put(AMOUNT_OP_FIELD, if (exactAmount) IS_OPERATOR else ISAPPROX_OPERATOR)
        put(AMOUNT_MINOR_FIELD, amountMinor)
        put(DATE_FIELD, Json.parseToJsonElement(dateJson))
        put(DATE_OP_FIELD, if (exactDate) IS_OPERATOR else ISAPPROX_OPERATOR)
    }

/** Finds recurring payments, previews each one's pattern and next date, and adds the chosen ones as schedules. */
@Composable
internal fun ScheduleDiscoverySheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
    schedules: List<LiveScheduleSummary>,
    names: (DiscoveredSchedule) -> Pair<String, String>,
) {
    val listed by rememberUpdatedState(schedules)
    LaunchedEffect(discovery.attempt) {
        if (!discovery.visible) return@LaunchedEffect
        // What is still being added would be found again.
        mobileSession.runningWork.awaitEnd(scheduleAddingWork(state.selectedBudgetId))
        val found = mobileSession.insights.discoverSchedules(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() })
        discovery.failed = found == null
        discovery.results = found?.filterNot { it.isScheduledBy(listed) }
    }
    val close = { if (!mobileSession.isPerformingBudgetAction) discovery.visible = false }
    TandemTaskSheet(visible = discovery.visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(maxWidth = 560.dp, header = {
            TandemModalHeader(title = stringResource(Res.string.schedules_recurring_title), onClose = { close() })
        }) {
            val results = discovery.results
            when {
                discovery.failed -> {
                    ErrorState(
                        stringResource(Res.string.schedules_discovery_failed),
                        onRetry = { discovery.open() },
                        modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                    )
                }

                results == null -> {
                    SkeletonRows(count = 4)
                }

                results.isEmpty() -> {
                    EmptyState(
                        stringResource(Res.string.schedules_discovery_none),
                        stringResource(Res.string.schedules_discovery_none_detail),
                        modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                        icon = Lucide.CalendarSearch,
                        centered = true,
                    )
                }

                else -> {
                    DiscoveredScheduleList(state, mobileSession, discovery, results, names)
                }
            }
        }
    }
}

@Composable
private fun DiscoveredScheduleList(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
    results: List<DiscoveredSchedule>,
    names: (DiscoveredSchedule) -> Pair<String, String>,
) {
    val today = rememberTodayIsoDate()
    val shortMonths = rememberShortMonths(mobileSession, state.selectedBudgetId)
    val scope = rememberCoroutineScope()
    InlineMessage(stringResource(Res.string.schedules_discovery_intro), InlineMessageKind.INFO)
    results.withIndex().filter { it.index !in discovery.added }.forEachIndexed { row, (index, found) ->
        if (row > 0) DividerLine()
        val selected = index in discovery.selected
        val (shownPayee, shownAccount) = names(found)
        val payee = maskedName(shownPayee)
        val account = maskedName(shownAccount)
        val next = upcomingScheduleDates(shortMonths.markDate(found.dateJson), today, 1).firstOrNull()
        val amount = state.maskedCurrency(found.amountMinor)
        val amountLabel = if (found.exactAmount) amount else stringResource(Res.string.schedule_discovery_approx_amount, amount)
        ListRow(
            payee,
            listOfNotNull(
                scheduleRepeatLabel(found.dateJson).resolve(),
                account,
                next?.let { stringResource(Res.string.schedules_discovery_next, formatLiveDate(it)) },
            ).joinToString(" · "),
            amountLabel,
            leading = RowLeading.Icon(if (selected) Lucide.CircleCheck else Lucide.Circle, showsSelection = true),
            options = ListRowOptions(selected = selected, showChevron = false),
            onClick = { discovery.selected = if (selected) discovery.selected - index else discovery.selected + index },
        )
    }
    BudgetActionFeedbackMessage(mobileSession)
    val running by mobileSession.runningWork.keys.collectAsState()
    val busy = mobileSession.isPerformingBudgetAction || scheduleAddingWork(state.selectedBudgetId) in running
    val count = discovery.selected.size
    TandemActionButton(
        when (count) {
            0 -> stringResource(Res.string.schedules_discovery_choose)
            else -> pluralStringResource(Res.plurals.schedules_discovery_add, count, count)
        },
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        enabled = count > 0 && !busy,
        loading = busy,
    ) {
        scope.addSchedules(state, mobileSession, discovery)
    }
}

/** Adds the chosen schedules, finishing though the sheet is left; says how many were added if not all of them. */
private fun CoroutineScope.addSchedules(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
) {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val chosen = discovery.selected.size
    var added = 0
    val failure = { pluralUiText(Res.plurals.schedules_discovery_partial, chosen, formatInteger(added), formatInteger(chosen)) }
    launch {
        state.submitting(DISCOVERY_FORM) {
            mobileSession.finishing(budgetId, notice = failure) { budget ->
                mobileSession.runningWork.once(scheduleAddingWork(budget)) {
                    discovery.addChosen { found ->
                        val id = Uuid.random().toString()
                        mobileSession.schedules
                            .manageBudgetSchedule(budget, id, CREATE_ACTION, null, password, found.createFields())
                            .also { if (it) added++ }
                    }
                    added == chosen
                } ?: true
            }
        }
    }
}
