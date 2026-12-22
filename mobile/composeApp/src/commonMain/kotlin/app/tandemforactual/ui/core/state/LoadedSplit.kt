package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_COLUMN
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A split as the edit form loads it: the parent transaction and a line for each part. */
internal data class LoadedSplit(
    val parent: BudgetRecordEntity,
    val lines: List<SplitLine>,
)

/**
 * The whole split that [recordId] belongs to, whether it is the parent or one of the parts, or null when it isn't
 * split. A parent Tandem created keeps Tandem's id while its parts point at Actual's, so the parent is found by the
 * parts it lists.
 */
internal fun findSplit(
    records: List<BudgetRecordEntity>,
    recordId: String,
    categoryName: (String) -> String?,
    formatAmount: (Long) -> String,
    isBudgetTransfer: (payeeId: String?) -> Boolean = { false },
): LoadedSplit? {
    fun parts(record: BudgetRecordEntity): List<JsonObject> =
        (record.recordBody()?.get(SUBTRANSACTIONS_FIELD) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val parent =
        records.firstOrNull { it.recordId == recordId && (it.isParent || it.localJson.hasSplitLines()) }
            ?: records.firstOrNull { record -> record.isParent && parts(record).any { it.id() == recordId } }
            ?: return null
    val spending = (parent.amountMinor ?: 0L) < 0
    val lines =
        parts(parent).mapIndexed { index, part ->
            val category = part.text(CATEGORY_FIELD).orEmpty()
            val amount = (part[AMOUNT_FIELD] as? JsonPrimitive)?.longOrNull ?: 0L
            SplitLine(
                key = index + 1,
                amountText = formatAmount(if (spending) -amount else amount),
                categoryId = category,
                categoryName = categoryName(category).orEmpty(),
                id = part.id(),
                notes = part.text(NOTES_FIELD).orEmpty(),
                payeeId = part.text(PAYEE_FIELD)?.takeIf { it != parent.payeeId },
                budgetTransfer = isBudgetTransfer(if (PAYEE_FIELD in part) part.text(PAYEE_FIELD) else parent.payeeId),
            )
        }
    return LoadedSplit(parent, lines).takeIf { lines.isNotEmpty() }
}

/** The saved transaction [recordId] and, for a split part, its parent, looked up by id so older transactions are found too. */
internal suspend fun LocalBudgetRepository.transactionWithParent(
    budgetId: String,
    recordId: String,
): List<BudgetRecordEntity> {
    suspend fun live(id: String) = findRecord(budgetId, TRANSACTION_RECORD, id)?.takeUnless { it.localDeleted || it.remoteDeleted }
    val record = live(recordId) ?: return emptyList()
    val body = record.recordBody()
    val parent = (body?.stringValue(PARENT_ID_FIELD) ?: body?.stringValue(PARENT_ID_COLUMN))?.let { live(it) }
    return listOfNotNull(record, parent)
}

private fun JsonObject.id(): String? = text(ID_FIELD)

private fun JsonObject.text(field: String): String? = (this[field] as? JsonPrimitive)?.contentOrNull

/** Points the edit form at the split's parent, with its amount, payee and notes and a line for each part. */
internal fun loadSplitForEdit(
    state: AppState,
    split: LoadedSplit,
    payeeName: String,
    formatAmount: (Long) -> String,
) {
    val parent = split.parent
    val amount = parent.amountMinor ?: 0L
    val notes = parent.notes.orEmpty()
    val draft = TransactionSplitDraft(split.lines)
    state.selectedTransactionRecordId = parent.recordId
    state.selectedTransactionAmountMinor = amount
    state.transactionAmount = formatAmount(kotlin.math.abs(amount))
    state.transactionType = if (amount < 0) SPENDING else INCOME
    state.transactionNotes = notes
    state.selectedTransactionNotes = notes
    state.newTransactionPayeeId = parent.payeeId.orEmpty()
    state.selectedTransactionPayeeId = parent.payeeId.orEmpty()
    state.transactionPayee = payeeName
    state.selectedTransactionPayeeName = payeeName
    state.transactionCategory = ""
    state.newTransactionCategoryId = ""
    state.selectedTransactionCategoryId = ""
    state.selectedTransactionCategoryName = ""
    state.transactionSplit = draft
    state.selectedTransactionSplit = draft
}
