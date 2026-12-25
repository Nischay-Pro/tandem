package app.tandemforactual.ui.core.state

import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.actual.markDate
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.ACTIONS_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.AMOUNT_OP_FIELD
import app.tandemforactual.ui.core.AMOUNT_RANGE_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DATE_OP_FIELD
import app.tandemforactual.ui.core.FIELDS_FIELD
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NUM1_FIELD
import app.tandemforactual.ui.core.NUM2_FIELD
import app.tandemforactual.ui.core.OPTIONS_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POSTS_TRANSACTION_FIELD
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.SET_OPERATOR
import app.tandemforactual.ui.core.START_FIELD
import app.tandemforactual.ui.core.VALUE_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal data class LiveScheduleSummary(
    val id: String,
    val name: String,
    val nextDate: String,
    val dateValueJson: String,
    val accountId: String?,
    val accountName: String?,
    val payeeId: String?,
    val amountMinor: Long?,
    val amountRangeMinor: Pair<Long, Long>?,
    val amountOp: String,
    val canSkip: Boolean,
    val ruleId: String? = null,
    val postsTransaction: Boolean = false,
    val transferAccountId: String? = null,
    /** The comparison the rule's date condition uses, once read from the rule: `is` takes no early payment. */
    val dateOp: String? = null,
    /** The schedule's own upcoming length, which Actual uses in place of the budget's. */
    val customUpcomingLength: String? = null,
    /** Tandem can't read the schedule's rule, so it never adds the schedule automatically. */
    val ruleUnreadable: Boolean = false,
    val completed: Boolean = false,
    /** The next date Actual still holds when a linked transaction already paid it, while [nextDate] is the one owed next. */
    val paidNextDate: String? = null,
) {
    /** Set to be added automatically, but only Actual will do it. */
    val leftToActual get() = postsTransaction && ruleUnreadable

    /** This schedule on the next date Actual holds, which posting and skipping act on. */
    val onDateInActual: LiveScheduleSummary get() = copy(nextDate = paidNextDate ?: nextDate)

    /** The date to show as paid, as Actual does until that date has passed. */
    fun paidOn(today: String): String? = paidNextDate?.takeIf { it >= today }
}

/** Whether the schedule brings money in once its amount is multiplied by [sign]: a range only when both ends do. */
internal fun LiveScheduleSummary.bringsMoneyIn(sign: Long = 1): Boolean =
    amountMinor?.let { it * sign > 0 } ?: amountRangeMinor?.let { (low, high) -> low * sign > 0 && high * sign > 0 } ?: false

/** A schedule created on this device that Actual hasn't confirmed yet, shown from its queued fields. */
internal fun queuedScheduleSummary(
    action: OutboxOperationEntity,
    payees: Map<String, String>,
    accounts: Map<String, String>,
    unnamed: String,
    shortMonths: ShortMonths,
): LiveScheduleSummary? {
    val payload = runCatching { Json.parseToJsonElement(action.patchJson).jsonObject }.getOrNull() ?: return null
    val fields = payload[FIELDS_FIELD] as? JsonObject ?: return null
    val date: JsonElement = fields[DATE_FIELD] ?: return null
    val start = (date as? JsonObject)?.stringValue(START_FIELD) ?: (date as? JsonPrimitive)?.contentOrNull ?: return null
    val range =
        (fields[AMOUNT_RANGE_MINOR_FIELD] as? JsonObject)?.let { value ->
            val low = value.longValue(NUM1_FIELD)
            val high = value.longValue(NUM2_FIELD)
            if (low != null && high != null) low to high else null
        }
    val payeeId = fields.stringValue(PAYEE_ID_FIELD)
    val accountId = fields.stringValue(ACCOUNT_ID_FIELD)
    return LiveScheduleSummary(
        id = action.recordId,
        name = fields.stringValue(NAME_FIELD) ?: payeeId?.let(payees::get) ?: unnamed,
        nextDate = start,
        dateValueJson = shortMonths.markDate(date.toString()),
        accountId = accountId,
        accountName = accountId?.let(accounts::get),
        payeeId = payeeId,
        amountMinor = if (range == null) fields.longValue(AMOUNT_MINOR_FIELD) else null,
        amountRangeMinor = range,
        amountOp = fields.stringValue(AMOUNT_OP_FIELD) ?: IS_OPERATOR,
        canSkip = false,
        dateOp = fields.stringValue(DATE_OP_FIELD),
        postsTransaction = fields.booleanValue(POSTS_TRANSACTION_FIELD) == true,
    )
}

/** The category a schedule's rule sets, read from its plain "set category" action. */
internal fun scheduleCategoryId(
    ruleRecords: List<BudgetRecordEntity>,
    ruleId: String?,
): String? {
    val rule = ruleRecords.firstOrNull { it.recordId == ruleId }?.recordBody() ?: return null
    return (rule[ACTIONS_FIELD] as? JsonArray)
        ?.mapNotNull { it as? JsonObject }
        ?.firstOrNull {
            it.stringValue(OP_FIELD) == SET_OPERATOR && it.stringValue(RULE_FIELD_KEY) == CATEGORY_FIELD &&
                it[OPTIONS_FIELD] !is JsonObject
        }?.stringValue(VALUE_FIELD)
}
