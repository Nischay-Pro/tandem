@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.MAX_BULK_ADJUST_PERCENT
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.queuedMonthSummary
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.activityMinor
import app.tandemforactual.ui.core.state.assignedMinor
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.objects
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.waitingActivityFor
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.wholePercentSpec
import app.tandemforactual.ui.feature.budget.BudgetMonthsView
import app.tandemforactual.ui.feature.budget.grid.BudgetGridData
import app.tandemforactual.ui.feature.budget.grid.BulkFill
import app.tandemforactual.ui.feature.budget.grid.BulkFillSaver
import app.tandemforactual.ui.feature.budget.grid.BulkHistory
import app.tandemforactual.ui.feature.budget.grid.EditedCellsSaver
import app.tandemforactual.ui.feature.budget.grid.GridKey
import app.tandemforactual.ui.feature.budget.grid.MonthFigures
import app.tandemforactual.ui.feature.budget.grid.bulkAmount
import app.tandemforactual.ui.feature.budget.grid.bulkHistoryMonths
import app.tandemforactual.ui.feature.budget.grid.bulkTarget
import app.tandemforactual.ui.feature.budget.grid.gridChanges
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_adjust_by_percent
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.budget_fill_cells
import app.tandemforactual.ui.generated.resources.budget_grid_bulk_cell
import app.tandemforactual.ui.generated.resources.budget_grid_fill
import app.tandemforactual.ui.generated.resources.budget_grid_select_cells
import app.tandemforactual.ui.generated.resources.budget_grid_unchanged
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Fills the selected cells from one rule, with every new amount shown and editable before anything is saved. */
@Composable
internal fun BudgetGridBulkSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    months: BudgetMonthsView,
    data: BudgetGridData,
) {
    val grid = months.grid
    val open = grid.bulkOpen
    val cells =
        remember(open, data) {
            grid
                .range(data)
                ?.cells()
                .orEmpty()
                .filter { data.key(it) != null }
        }
    val keys = cells.mapNotNull(data::key)
    val history by rememberBulkHistory(state, mobileSession, keys.map { it.monthId }.toSet(), open)
    var fill by rememberSaveable(open, saver = BulkFillSaver.forBudget(state.selectedBudgetId)) { mutableStateOf(BulkFill.SET) }
    var amountText by rememberSaveable(open) { mutableStateOf("") }
    var percentText by rememberSaveable(open) { mutableStateOf("") }
    val editedSaver = EditedCellsSaver.forBudget(state.selectedBudgetId)
    val edited = rememberSaveable(open, fill, saver = editedSaver) { mutableStateMapOf<GridKey, String>() }

    fun proposed(key: GridKey): Long? =
        data.amounts(key)?.budgeted?.let { current ->
            bulkAmount(fill, key, current, state.parseAmountMinorUnits(amountText), percentText.toLongOrNull() ?: 0L, history)
        }

    fun close() {
        grid.bulkOpen = false
    }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = open, onDismissRequest = ::close, onDismissed = {}) {
            SheetCard(
                maxWidth = 560.dp,
                header = {
                    TandemModalHeader(
                        title = pluralStringResource(Res.plurals.budget_fill_cells, keys.size, keys.size),
                        onClose = ::close,
                    )
                },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.budget_grid_fill),
                        onClick = {
                            if (!keypad.commit()) return@SheetActions
                            val targets =
                                cells.zip(keys).map { (cell, key) ->
                                    cell to bulkTarget(edited[key], { state.parseAmountMinorUnits(it) }) { proposed(key) }
                                }
                            grid.apply(gridChanges(targets, data::budgeted), data, months.gridIo)
                            close()
                        },
                        enabled = !state.readOnlyMode && history.loaded,
                        icon = Lucide.Check,
                    )
                },
            ) {
                BulkFillChoice(fill) {
                    keypad.close()
                    fill = it
                }
                BulkFillAmount(state, fill, amountText, percentText, { amountText = it }) { percentText = it }
                BulkCellInputs(state, months, data, keys, edited, ::proposed)
            }
        }
    }
}

@Composable
private fun BulkFillAmount(
    state: AppState,
    fill: BulkFill,
    amountText: String,
    percentText: String,
    onAmountChange: (String) -> Unit,
    onPercentChange: (String) -> Unit,
) {
    if (fill == BulkFill.SET) {
        AmountTextField(state.budgetDisplaySettings, "bulk.amount", stringResource(Res.string.budget_amount), amountText, onAmountChange)
    } else {
        FormNumberField(
            "bulk.percent",
            stringResource(Res.string.budget_adjust_by_percent),
            wholePercentSpec(MAX_BULK_ADJUST_PERCENT),
            percentText.ifEmpty { null },
            { onPercentChange(it.orEmpty()) },
        )
    }
}

@Composable
private fun BulkCellInputs(
    state: AppState,
    months: BudgetMonthsView,
    data: BudgetGridData,
    keys: List<GridKey>,
    edited: MutableMap<GridKey, String>,
    proposed: (GridKey) -> Long?,
) {
    keys.forEach { key ->
        val name = months.category(key.monthId, key.categoryId)?.name ?: return@forEach
        val now = data.amounts(key)?.budgeted ?: 0L
        AmountTextField(
            state.budgetDisplaySettings,
            "bulk.${key.monthId}.${key.categoryId}",
            stringResource(Res.string.budget_grid_bulk_cell, name, reportMonthLabel(key.monthId), state.formatAmount(now)),
            edited[key] ?: proposed(key)?.let { state.formatAmount(it) }.orEmpty(),
            { edited[key] = it },
            placeholder = stringResource(Res.string.budget_grid_unchanged),
        )
    }
    if (keys.isEmpty()) BodyText(stringResource(Res.string.budget_grid_select_cells))
}

@Composable
private fun BulkFillChoice(
    fill: BulkFill,
    onChoose: (BulkFill) -> Unit,
) {
    BulkFill.entries.chunked(FILLS_PER_ROW).forEach { row ->
        SegmentedSelector(row.map { stringResource(it.label) to (it == fill) }) { onChoose(row[it]) }
    }
}

/**
 * What each category budgeted and its activity in the months a fill over [targets] reads, with edits and transactions
 * still waiting, and the month each category first had a budget or activity, read once the sheet opens.
 */
@Composable
private fun rememberBulkHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
    targets: Set<String>,
    open: Boolean,
): State<BulkHistory> {
    val currentMonth = monthIdOf(rememberTodayIsoDate())
    return produceState(BulkHistory(currentMonth = currentMonth, loaded = false), open, targets, currentMonth) {
        val repository = mobileSession.repository
        if (!open || repository == null) return@produceState
        val wanted = bulkHistoryMonths(targets, currentMonth)
        val budgetId = state.selectedBudgetId
        val records = repository.observeRecords(budgetId, BUDGET_MONTH_RECORD).first()
        val categories = mobileSession.categoryRecords
        val groups = mobileSession.categoryGroupRecords
        val queue = mobileSession.budgetQueue
        val activity = mobileSession.waitingActivityFor(budgetId)
        value =
            withContext(Dispatchers.Default) {
                val figures =
                    records
                        .filter { it.recordId in wanted }
                        .flatMap { record ->
                            val month = queue.queuedMonthSummary(budgetId, record, categories, groups, records, activity)
                            month?.groups.orEmpty().flatMap { it.categories }.map { category ->
                                GridKey(category.id, record.recordId) to MonthFigures(category.assignedMinor, category.activityMinor)
                            }
                        }.toMap()
                BulkHistory(figures, firstActivity(records, figures, activity), currentMonth)
            }
    }
}

/** The first month each category was budgeted or had activity, synced, waiting or among [figures]. */
private fun firstActivity(
    records: List<BudgetRecordEntity>,
    figures: Map<GridKey, MonthFigures>,
    activity: WaitingActivity,
): Map<String, String> {
    val synced =
        records.flatMap { record ->
            record
                .recordBody()
                ?.let(::categoryFigures)
                .orEmpty()
                .filter { (_, month) -> month.budgeted != 0L || month.activity != 0L }
                .map { (id, _) -> id to record.recordId }
        }
    val shown = figures.filterValues { it.budgeted != 0L || it.activity != 0L }.keys.map { it.categoryId to it.monthId }
    val waiting = activity.months.flatMap { (month, amounts) -> amounts.filterValues { it != 0L }.keys.map { it to month } }
    return (synced + shown + waiting).groupBy({ it.first }, { it.second }).mapValues { (_, months) -> months.min() }
}

private fun categoryFigures(month: JsonObject): List<Pair<String, MonthFigures>> =
    month.objects(CATEGORY_GROUPS_FIELD).flatMap { it.objects(CATEGORIES_FIELD) }.mapNotNull { category ->
        category.stringValue(ID_FIELD)?.let { it to MonthFigures(category.assignedMinor(), category.activityMinor()) }
    }

private const val FILLS_PER_ROW = 3
