package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.actual.TEACHES_CATEGORIES
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stringValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** What a new transaction's form holds of a stored entry. An entry with anything else can't be edited there. */
private val FORM_FIELDS =
    setOf(
        ACCOUNT_FIELD,
        AMOUNT_FIELD,
        DATE_FIELD,
        PAYEE_FIELD,
        CATEGORY_FIELD,
        NOTES_FIELD,
        CLEARED_FIELD,
        SUBTRANSACTIONS_FIELD,
        RULES_SET_CATEGORY,
        TEACHES_CATEGORIES,
    )
private val SPLIT_LINE_FIELDS = setOf(AMOUNT_FIELD, CATEGORY_FIELD, NOTES_FIELD, PAYEE_FIELD)

/** Whether this is a rejected plain expense, income or split that the form can hold completely. */
internal fun OutboxOperationEntity.newEntryFormHolds(payees: List<BudgetRecordEntity>): Boolean {
    if (status != REJECTED_STATUS || action != LocalWriteAction.CREATE.name || recordType != TRANSACTION_RECORD) return false
    val patch = Json.parseToJsonElement(patchJson).jsonObject
    val lines = splitLinesOf(patch)
    // A transfer's payee, and one no longer there to tell, rule the entry out.
    val plain = payees.filter { it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) == null }.map { it.recordId }.toSet()
    return FORM_FIELDS.containsAll(patch.keys) &&
        lines.all { SPLIT_LINE_FIELDS.containsAll(it.keys) } &&
        (lines + patch).all { part -> part.text(PAYEE_FIELD)?.let(plain::contains) != false } &&
        patch.booleanValue(CLEARED_FIELD) != true
}

private fun splitLinesOf(patch: JsonObject): List<JsonObject> =
    (patch[SUBTRANSACTIONS_FIELD] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

private fun JsonObject.text(field: String): String? = (this[field] as? JsonPrimitive)?.contentOrNull

private fun List<BudgetRecordEntity>.names(keep: (JsonObject?) -> Boolean = { true }): Map<String, String> =
    filter { keep(it.recordBody()) }.associate { it.recordId to it.recordBody()?.stringValue(NAME_FIELD).orEmpty() }

/** The id a part chose and what it is called now, both empty when it chose nothing or that is no longer there. */
private fun JsonObject.chosen(
    field: String,
    names: Map<String, String>,
): Pair<String, String> {
    val id = text(field)
    val name = id?.let(names::get)
    return if (name == null) "" to "" else id to name
}

/** Fills a new-transaction form with everything a rejected [write] held, so that saving it replaces that write. */
internal fun AppState.applyRejectedWrite(
    write: OutboxOperationEntity,
    session: TandemMobileSession,
) {
    val patch = Json.parseToJsonElement(write.patchJson).jsonObject
    val accounts = session.accountRecords.names { it?.booleanValue(CLOSED_FIELD) != true }
    val categories = session.categoryRecords.names { it?.booleanValue(HIDDEN_FIELD) != true }
    val payees = session.payeeRecords.names()
    val account = patch.chosen(ACCOUNT_FIELD, accounts)
    val payee = patch.chosen(PAYEE_FIELD, payees)
    val category = patch.chosen(CATEGORY_FIELD, categories)
    val amount = patch.longValue(AMOUNT_FIELD) ?: 0L
    transactionType = transactionTypeForSelection(false, amount)
    transactionAmount = formatAmount(kotlin.math.abs(amount))
    newTransactionAccountId = account.first
    transactionAccount = account.second
    newTransactionPayeeId = payee.first
    transactionPayee = payee.second
    newTransactionCategoryId = category.first
    transactionCategory = category.second
    transactionDate = patch.text(DATE_FIELD) ?: transactionDate
    transactionNotes = patch.text(NOTES_FIELD).orEmpty()
    keepCategoryOverRules = patch[RULES_SET_CATEGORY] == null
    val parts = splitLinesOf(patch)
    val lines =
        parts.mapIndexed { index, part ->
            val partCategory = part.chosen(CATEGORY_FIELD, categories)
            val partAmount = part.longValue(AMOUNT_FIELD) ?: 0L
            SplitLine(
                key = index + 1,
                amountText = formatAmount(if (amount > 0) partAmount else -partAmount),
                categoryId = partCategory.first,
                categoryName = partCategory.second,
                notes = part.text(NOTES_FIELD).orEmpty(),
                payeeId = part.chosen(PAYEE_FIELD, payees).first.takeIf(String::isNotEmpty),
            )
        }
    transactionSplit = lines.takeIf { it.isNotEmpty() }?.let(::TransactionSplitDraft)
    replacedCategoryGone = (parts + patch).any { it.text(CATEGORY_FIELD)?.let { id -> id !in categories } == true }
    replacesOperationId = write.operationId
}
