@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.orders

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.OrderFile
import app.tandemforactual.data.orders.OrderImportResult
import app.tandemforactual.data.orders.OrderMatch
import app.tandemforactual.data.orders.OrderMatchKind
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.matchOrders
import app.tandemforactual.data.orders.readOrderFile
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.platform.rememberStatementFilePicker
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.orderConfirmingWork
import app.tandemforactual.ui.core.session.planning.importRetailOrders
import app.tandemforactual.ui.core.session.planning.removeRetailOrders
import app.tandemforactual.ui.core.session.planning.retailItemCategories
import app.tandemforactual.ui.core.session.planning.retailOrderList
import app.tandemforactual.ui.core.session.planning.retailOrderMappings
import app.tandemforactual.ui.core.session.planning.retailOrderTransactions
import app.tandemforactual.ui.core.session.planning.saveRetailOrderMapping
import app.tandemforactual.ui.core.session.planning.setRetailChargeDismissed
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retail_orders_all_done
import app.tandemforactual.ui.generated.resources.retail_orders_choose
import app.tandemforactual.ui.generated.resources.retail_orders_choose_detail
import app.tandemforactual.ui.generated.resources.retail_orders_clear_finished
import app.tandemforactual.ui.generated.resources.retail_orders_confirm_all
import app.tandemforactual.ui.generated.resources.retail_orders_empty_message
import app.tandemforactual.ui.generated.resources.retail_orders_empty_title
import app.tandemforactual.ui.generated.resources.retail_orders_import
import app.tandemforactual.ui.generated.resources.retail_orders_import_failed
import app.tandemforactual.ui.generated.resources.retail_orders_import_result
import app.tandemforactual.ui.generated.resources.retail_orders_import_too_old
import app.tandemforactual.ui.generated.resources.retail_orders_intro
import app.tandemforactual.ui.generated.resources.retail_orders_ready
import app.tandemforactual.ui.generated.resources.retail_orders_ready_detail
import app.tandemforactual.ui.generated.resources.retail_orders_set_aside
import app.tandemforactual.ui.generated.resources.retail_orders_set_aside_detail
import app.tandemforactual.ui.generated.resources.retail_orders_title
import app.tandemforactual.ui.generated.resources.retail_orders_unmatched
import app.tandemforactual.ui.generated.resources.retail_orders_unmatched_detail
import app.tandemforactual.ui.generated.resources.retail_orders_unreadable
import com.composables.icons.lucide.FileUp
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Order histories downloaded from stores, matched to the transactions that paid for them. Confident matches wait for
 * one tap, the rest for the person to choose; nothing changes in the budget until they confirm.
 */
@Composable
internal fun RetailOrdersScreen(
    state: AppState,
    session: TandemMobileSession,
    recordsKey: Any?,
    categories: () -> CategoryPickerModel,
) {
    val budgetId = state.selectedBudgetId
    val scope = rememberCoroutineScope()
    val orders by remember(budgetId) { session.retailOrderList(budgetId) }.collectAsState(emptyList())
    val mappings by remember(budgetId) { session.retailOrderMappings(budgetId) }.collectAsState(emptyList())
    val learned by remember(budgetId) { session.retailItemCategories(budgetId) }.collectAsState(emptyMap())
    var review by remember(budgetId) { mutableStateOf<OrderReview?>(null) }
    var message by remember(budgetId) { mutableStateOf<String?>(null) }
    var mapping by remember(budgetId) { mutableStateOf<OrderFile.NeedsMapping?>(null) }
    var choosing by remember(budgetId) { mutableStateOf<OrderMatch?>(null) }
    var reviewing by remember(budgetId) { mutableStateOf<OrderPick?>(null) }
    LaunchedEffect(budgetId, orders, recordsKey, session.pendingWrites) {
        val transactions = session.retailOrderTransactions(budgetId, orders)
        review = withContext(Dispatchers.Default) { OrderReview(matchOrders(orders, transactions)) }
    }
    val report: suspend (OrderImportResult?) -> Unit = { result ->
        message = result?.let { importMessage(it) } ?: getString(Res.string.retail_orders_import_failed)
    }
    val onImported: suspend (List<RetailOrder>) -> Unit = { report(session.keepOrders(budgetId, it)) }
    val pickFile =
        rememberOrderFilePicker(mappings) { read, error ->
            when (read) {
                is OrderFile.Read -> scope.launch { onImported(read.import.orders) }
                is OrderFile.NeedsMapping -> mapping = read
                else -> scope.launch { message = error?.load(maskNames = false) ?: getString(Res.string.retail_orders_unreadable) }
            }
        }
    val editable = !state.readOnlyMode
    val categoryNames = remember(session.categoryRecords) { session.categoryRecords.associate { it.recordId to it.recordName().orEmpty() } }
    val current = review
    val pick: (OrderMatch, Int) -> Unit = { match, index ->
        scope.launch { reviewing = session.orderPick(budgetId, match, match.candidates[index], learned) }
    }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        OrderImportCard(message, editable, onDismissMessage = { message = null }, onImport = pickFile)
        when {
            orders.isEmpty() -> {
                EmptyStateCard(stringResource(Res.string.retail_orders_empty_title), stringResource(Res.string.retail_orders_empty_message))
            }

            current != null -> {
                OrderReviewSection(state, session, scope, current, orders, learned) { match -> openMatch(match, pick) { choosing = it } }
            }
        }
    }
    OrderMappingSheet(mapping, onDismiss = { mapping = null }) { saved, incoming ->
        mapping = null
        scope.launch { report(session.keepMapping(budgetId, saved, incoming)) }
    }
    OrderCandidatesSheet(state, choosing, onDismiss = { choosing = null }) { match, index ->
        choosing = null
        pick(match, index)
    }
    OrderItemsSheet(state, reviewing, categoryNames, categories, onDismiss = { reviewing = null }) { confirmed ->
        reviewing = null
        scope.launch { session.confirmReviewed(budgetId, confirmed) }
    }
}

@Composable
private fun OrderReviewSection(
    state: AppState,
    session: TandemMobileSession,
    scope: CoroutineScope,
    current: OrderReview,
    orders: List<RetailOrder>,
    learned: Map<String, Map<String, String>>,
    onOpen: (OrderMatch) -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val editable = !state.readOnlyMode
    val running by session.runningWork.keys.collectAsState()
    OrderSections(state, current, editable, onOpen = onOpen) { match, key ->
        val order = match.charges.first { it.charge.key == key }.order
        scope.launch {
            session.finishing(
                budgetId,
            ) { budget -> session.setRetailChargeDismissed(budget, order, key, key !in order.dismissed) }
        }
    }
    val confirming = orderConfirmingWork(budgetId) in running
    OrderReviewActions(current, current.finished(orders), editable, confirming, onConfirmAll = {
        // The rules of the budget these orders are in, however long the writes before them take.
        val rules = session.ruleRecords
        scope.launch {
            session.finishing(budgetId) { budget ->
                session.runningWork.once(orderConfirmingWork(budget)) {
                    val picks = current.ready.map { session.orderPick(budget, it, it.candidates.first(), learned, rules) }
                    session.confirmOrderPicks(budget, picks, learn = false)
                } ?: true
            }
        }
    }) { finished -> scope.launch { session.finishing(budgetId) { budget -> session.removeRetailOrders(budget, finished) } } }
}

/** Picks a file and reads it as an order history; null when it couldn't be opened, with the reason when known. */
@Composable
private fun rememberOrderFilePicker(
    mappings: List<OrderColumnMapping>,
    onRead: (OrderFile?, UiText?) -> Unit,
): () -> Unit =
    rememberStatementFilePicker { file ->
        onRead(file.contents?.let { readOrderFile(it, mappings) }, file.errorMessage)
    }

@Composable
private fun OrderImportCard(
    message: String?,
    editable: Boolean,
    onDismissMessage: () -> Unit,
    onImport: () -> Unit,
) {
    SectionCard(stringResource(Res.string.retail_orders_title)) {
        SectionCardBody {
            InlineMessage(stringResource(Res.string.retail_orders_intro), InlineMessageKind.INFO)
            message?.let { InlineMessage(it, InlineMessageKind.INFO, onDismiss = onDismissMessage) }
            TandemActionButton(
                stringResource(Res.string.retail_orders_import),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.FileUp,
                enabled = editable,
                onClick = onImport,
            )
        }
    }
}

@Composable
private fun OrderReviewActions(
    review: OrderReview,
    finished: List<RetailOrder>,
    editable: Boolean,
    confirming: Boolean,
    onConfirmAll: () -> Unit,
    onRemoveFinished: (List<RetailOrder>) -> Unit,
) {
    if (editable && review.ready.isNotEmpty()) {
        TandemActionButton(
            stringResource(Res.string.retail_orders_confirm_all),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            loading = confirming,
            onClick = onConfirmAll,
        )
    }
    if (review.matching.matches.isEmpty()) {
        EmptyStateCard(stringResource(Res.string.retail_orders_all_done))
    }
    if (editable && finished.isNotEmpty()) {
        TandemActionButton(
            pluralStringResource(Res.plurals.retail_orders_clear_finished, finished.size, formatInteger(finished.size)),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
        ) { onRemoveFinished(finished) }
    }
}

private fun openMatch(
    match: OrderMatch,
    pick: (OrderMatch, Int) -> Unit,
    choose: (OrderMatch) -> Unit,
) {
    when {
        match.kind == OrderMatchKind.CONFIDENT -> pick(match, 0)
        match.candidates.isNotEmpty() -> choose(match)
    }
}

/** The matches by what they need: a tap to confirm, a choice, or a transaction that hasn't come in yet. */
@Composable
private fun OrderSections(
    state: AppState,
    review: OrderReview,
    editable: Boolean,
    onOpen: (OrderMatch) -> Unit,
    onToggleAside: (OrderMatch, String) -> Unit,
) {
    val open = onOpen.takeIf { editable }
    if (review.ready.isNotEmpty()) {
        SectionCard(stringResource(Res.string.retail_orders_ready), stringResource(Res.string.retail_orders_ready_detail)) {
            OrderMatchRows(state, review.ready, open, null)
        }
    }
    if (review.choose.isNotEmpty()) {
        SectionCard(stringResource(Res.string.retail_orders_choose), stringResource(Res.string.retail_orders_choose_detail)) {
            OrderMatchRows(state, review.choose, open, null)
        }
    }
    if (review.unmatched.isNotEmpty()) {
        SectionCard(stringResource(Res.string.retail_orders_unmatched), stringResource(Res.string.retail_orders_unmatched_detail)) {
            OrderMatchRows(state, review.unmatched, null, onToggleAside.takeIf { editable })
        }
    }
    val aside = review.matching.dismissed.map { OrderMatch(listOf(it), OrderMatchKind.UNMATCHED, emptyList()) }
    if (aside.isNotEmpty()) {
        SectionCard(stringResource(Res.string.retail_orders_set_aside), stringResource(Res.string.retail_orders_set_aside_detail)) {
            OrderMatchRows(state, aside, null, onToggleAside.takeIf { editable }, setAside = true)
        }
    }
}

private suspend fun importMessage(result: OrderImportResult): String {
    val counts =
        getString(
            Res.string.retail_orders_import_result,
            formatInteger(result.added),
            formatInteger(result.updated),
            formatInteger(result.unchanged),
        )
    if (result.tooOld == 0) return counts
    return counts + " " + getPluralString(Res.plurals.retail_orders_import_too_old, result.tooOld, formatInteger(result.tooOld))
}

private suspend fun TandemMobileSession.keepOrders(
    budgetId: String,
    orders: List<RetailOrder>,
): OrderImportResult? =
    finishing(budgetId, failed = {
        it == null
    }) { budget -> importRetailOrders(budget, orders, platformTodayIsoDate()) }

/** Saves how to read the file and imports what it held, as one job. */
private suspend fun TandemMobileSession.keepMapping(
    budgetId: String,
    mapping: OrderColumnMapping,
    orders: List<RetailOrder>,
): OrderImportResult? =
    finishing(budgetId, failed = { it == null }) { budget ->
        saveRetailOrderMapping(budget, mapping)
        importRetailOrders(budget, orders, platformTodayIsoDate())
    }
