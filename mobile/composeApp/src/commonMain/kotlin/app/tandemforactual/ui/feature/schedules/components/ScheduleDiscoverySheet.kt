@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.data.actual.upcomingScheduleDates
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_discovery_approx_amount
import app.tandemforactual.ui.generated.resources.schedules_discovery_add
import app.tandemforactual.ui.generated.resources.schedules_discovery_choose
import app.tandemforactual.ui.generated.resources.schedules_discovery_failed
import app.tandemforactual.ui.generated.resources.schedules_discovery_next
import app.tandemforactual.ui.generated.resources.schedules_discovery_none
import app.tandemforactual.ui.generated.resources.schedules_discovery_none_detail
import app.tandemforactual.ui.generated.resources.schedules_recurring_title
import com.composables.icons.lucide.CalendarSearch
import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The recurring payments found in the budget's history and which of them to add as schedules. */
internal class ScheduleDiscoveryState {
    var visible by mutableStateOf(false)
    var results by mutableStateOf<List<DiscoveredSchedule>?>(null)
    var failed by mutableStateOf(false)
    var selected by mutableStateOf(emptySet<Int>())
    var added by mutableStateOf(emptySet<Int>())
    var attempt by mutableStateOf(0)

    fun open() {
        results = null
        failed = false
        selected = emptySet()
        added = emptySet()
        attempt += 1
        visible = true
    }

    /** Adds the chosen payments; each one added leaves the list, so trying again after a failure never adds it twice. */
    suspend fun addChosen(create: suspend (DiscoveredSchedule) -> Boolean) {
        val found = results ?: return
        val created = selected.sorted().filter { index -> found.getOrNull(index)?.let { create(it) } == true }
        selected = selected - created.toSet()
        added = added + created
        if (selected.isEmpty()) visible = false
    }
}

/** The new schedule Actual's "Find schedules" creates from a found payment: no name, linked to every payment it matches. */
internal fun DiscoveredSchedule.createFields(): JsonObject =
    buildJsonObject {
        put("discovered", true)
        put(ACCOUNT_ID_FIELD, accountId)
        put(PAYEE_ID_FIELD, payeeId)
        put(AMOUNT_OP_FIELD, if (exactAmount) IS_OPERATOR else ISAPPROX_OPERATOR)
        put(AMOUNT_MINOR_FIELD, amountMinor)
        put(DATE_FIELD, Json.parseToJsonElement(dateJson))
        put("dateOp", if (exactDate) IS_OPERATOR else ISAPPROX_OPERATOR)
    }

/** Finds recurring payments, previews each one's pattern and next date, and adds the chosen ones as schedules. */
@Composable
internal fun ScheduleDiscoverySheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    discovery: ScheduleDiscoveryState,
    names: (DiscoveredSchedule) -> Pair<String, String>,
) {
    LaunchedEffect(discovery.attempt) {
        if (!discovery.visible) return@LaunchedEffect
        val found = mobileSession.insights.discoverSchedules(state.selectedBudgetId, state.encryptedPassword.takeIf { it.isNotBlank() })
        discovery.failed = found == null
        discovery.results = found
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
    val scope = rememberCoroutineScope()
    results.withIndex().filter { it.index !in discovery.added }.forEachIndexed { row, (index, found) ->
        if (row > 0) DividerLine()
        val selected = index in discovery.selected
        val (payee, account) = names(found)
        val next = upcomingScheduleDates(found.dateJson, today, 1).firstOrNull()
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
    budgetActionFeedbackMessage(mobileSession)
    val count = discovery.selected.size
    TandemActionButton(
        when (count) {
            0 -> stringResource(Res.string.schedules_discovery_choose)
            else -> pluralStringResource(Res.plurals.schedules_discovery_add, count, count)
        },
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        enabled = count > 0 && !mobileSession.isPerformingBudgetAction,
        loading = mobileSession.isPerformingBudgetAction,
    ) {
        scope.launch {
            discovery.addChosen { found ->
                mobileSession.schedules.manageBudgetSchedule(
                    state.selectedBudgetId,
                    Uuid.random().toString(),
                    CREATE_ACTION,
                    null,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                    found.createFields(),
                )
            }
        }
    }
}
