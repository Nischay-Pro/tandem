package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.isWaitingDelete
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.ID_FIELD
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

/** Whether the forms take this for spending, whose split parts they show without their minus sign. */
internal val BudgetRecordEntity.loadsAsSpending: Boolean get() = transactionTypeForSelection(isTransfer = false, amountMinor) == SPENDING

/**
 * The whole split that [recordId] belongs to, whether it is the parent or one of the parts, or null when it isn't
 * split. A parent Tandem created keeps Tandem's id while its parts point at Actual's, so the parent is found by the
 * parts it lists. [budgetTransferName] names the account a payee moves money to when that is another budget account.
 */
internal fun findSplit(
    records: List<BudgetRecordEntity>,
    recordId: String,
    categoryName: (String) -> String?,
    formatAmount: (Long) -> String,
    budgetTransferName: (payeeId: String?) -> String? = { null },
): LoadedSplit? {
    fun parts(record: BudgetRecordEntity): List<JsonObject> =
        (record.recordBody()?.get(SUBTRANSACTIONS_FIELD) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val parent =
        records.firstOrNull { it.recordId == recordId && (it.isParent || it.localJson.hasSplitLines()) }
            ?: records.firstOrNull { record -> record.isParent && parts(record).any { it.id() == recordId } }
            ?: return null
    val spending = parent.loadsAsSpending
    val lines =
        parts(parent).mapIndexed { index, part ->
            val category = part.text(CATEGORY_FIELD).orEmpty()
            val transferName = budgetTransferName(if (PAYEE_FIELD in part) part.text(PAYEE_FIELD) else parent.payeeId)
            val amount = (part[AMOUNT_FIELD] as? JsonPrimitive)?.longOrNull ?: 0L
            SplitLine(
                key = index + 1,
                amountText = formatAmount(if (spending) -amount else amount),
                categoryId = category,
                categoryName = transferName ?: categoryName(category).orEmpty(),
                id = part.id(),
                notes = part.text(NOTES_FIELD).orEmpty(),
                payeeId = part.text(PAYEE_FIELD).ownPayee(parent.payeeId),
                budgetTransfer = transferName != null,
            )
        }
    return LoadedSplit(parent, lines).takeIf { lines.isNotEmpty() }
}

/**
 * The saved transaction [recordId] and, for a split part, its parent, looked up by id so older transactions are found too.
 * A split comes without the parts whose delete is still waiting to sync.
 */
internal suspend fun LocalBudgetRepository.transactionWithParent(
    budgetId: String,
    recordId: String,
): List<BudgetRecordEntity> {
    suspend fun live(id: String) = findRecord(budgetId, TRANSACTION_RECORD, id)?.takeUnless { it.localDeleted || it.remoteDeleted }
    val record = live(recordId) ?: return emptyList()
    val body = record.recordBody()
    val parent = (body?.stringValue(PARENT_ID_FIELD) ?: body?.stringValue(PARENT_ID_COLUMN))?.let { live(it) }
    return listOfNotNull(record, parent).map { withPartsLeft(budgetId, it) }
}

private suspend fun LocalBudgetRepository.withPartsLeft(
    budgetId: String,
    record: BudgetRecordEntity,
): BudgetRecordEntity {
    val body = record.recordBody()?.takeIf { record.localJson == null } ?: return record
    val parts = (body[SUBTRANSACTIONS_FIELD] as? JsonArray).orEmpty()
    val left =
        parts.filterNot { part ->
            (part as? JsonObject)?.id()?.let { isWaitingDelete(budgetId, it) } == true
        }
    if (left.size == parts.size) return record
    return record.copy(remoteJson = JsonObject(body + (SUBTRANSACTIONS_FIELD to JsonArray(left))).toString())
}

/** A split line's own payee: Actual echoes the parent's onto every line, so one equal to it is no choice of the line's. */
internal fun String?.ownPayee(parentPayeeId: String?): String? = takeIf { it != parentPayeeId }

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
    state.transactionType = transactionTypeForSelection(isTransfer = false, amount)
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
