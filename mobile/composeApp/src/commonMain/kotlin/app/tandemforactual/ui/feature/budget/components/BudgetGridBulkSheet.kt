@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.queuedMonthSummary
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.waitingActivityFor
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.MoneyAmountInput
import app.tandemforactual.ui.feature.budget.BudgetMonthsView
import app.tandemforactual.ui.feature.budget.grid.BudgetGridData
import app.tandemforactual.ui.feature.budget.grid.BulkFill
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
    var fill by remember(open) { mutableStateOf(BulkFill.SET) }
    var amountText by remember(open) { mutableStateOf("") }
    var percentText by remember(open) { mutableStateOf("") }
    val edited = remember(open, fill) { mutableStateMapOf<GridKey, String>() }
    val percent = percentText.trim().toLongOrNull() ?: 0L
    val amount = state.parseAmountMinorUnits(amountText)

    fun proposed(key: GridKey): Long? =
        data.amounts(key)?.budgeted?.let { current -> bulkAmount(fill, key, current, amount, percent) { history[it] } }

    fun close() {
        grid.bulkOpen = false
    }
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
                TandemActionButton(
                    stringResource(Res.string.budget_grid_fill),
                    TandemActionButtonTone.PRIMARY,
                    icon = Lucide.Check,
                    enabled = !state.readOnlyMode,
                ) {
                    val targets =
                        cells.zip(keys).map { (cell, key) ->
                            cell to bulkTarget(edited[key], { state.parseAmountMinorUnits(it) }) { proposed(key) }
                        }
                    grid.apply(gridChanges(targets, data::budgeted), data, months.gridIo)
                    close()
                }
            },
        ) {
            BulkFillChoice(fill) { fill = it }
            if (fill == BulkFill.SET) {
                MoneyAmountInput(stringResource(Res.string.budget_amount), amountText, state.formatAmount(0), { amountText = it })
            } else {
                MoneyAmountInput(
                    stringResource(Res.string.budget_adjust_by_percent),
                    percentText,
                    "0",
                    { percentText = it },
                    fractionDigits = 0,
                )
            }
            BulkCellInputs(state, months, data, keys, edited, ::proposed)
        }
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
        MoneyAmountInput(
            stringResource(Res.string.budget_grid_bulk_cell, name, reportMonthLabel(key.monthId), state.formatAmount(now)),
            edited[key] ?: proposed(key)?.let { state.formatAmount(it) }.orEmpty(),
            stringResource(Res.string.budget_grid_unchanged),
            { edited[key] = it },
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

/** What each category budgeted and spent in the year before the months being filled, read once the sheet opens. */
@Composable
private fun rememberBulkHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
    targets: Set<String>,
    open: Boolean,
) = produceState<Map<GridKey, MonthFigures>>(emptyMap(), open, targets) {
    val repository = mobileSession.repository
    if (!open || repository == null) return@produceState
    val wanted = bulkHistoryMonths(targets)
    val budgetId = state.selectedBudgetId
    val records = repository.observeRecords(budgetId, BUDGET_MONTH_RECORD).first()
    val categories = mobileSession.categoryRecords
    val groups = mobileSession.categoryGroupRecords
    val queue = mobileSession.budgetQueue
    val activity = mobileSession.waitingActivityFor(budgetId)
    value =
        withContext(Dispatchers.Default) {
            records
                .filter { it.recordId in wanted }
                .flatMap { record ->
                    val month =
                        queue.queuedMonthSummary(budgetId, record, categories, groups, records, activity) ?: return@flatMap emptyList()
                    month.groups.flatMap { it.categories }.map { category ->
                        GridKey(category.id, record.recordId) to
                            MonthFigures(category.assignedMinor, (-category.activityMinor).coerceAtLeast(0))
                    }
                }.toMap()
        }
}

private const val FILLS_PER_ROW = 3
