package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private val AMOUNT_OPS = setOf("is", "isapprox", "isbetween")
private val DATE_OPS = setOf("is", "isapprox")
private val INTERNAL_FIELDS =
    mapOf(
        "is_parent" to "isParent",
        "is_child" to "isChild",
        "account" to "acct",
        "imported_id" to "financial_id",
        "imported_payee" to "imported_description",
        "transfer_id" to "transferred_id",
        "payee" to "description",
    )

/** Whether [condition] is a schedule rule's amount condition, the one its posted amount comes from. */
internal fun isAmountCondition(condition: JsonObject): Boolean = condition.value("field") == "amount" && condition.value("op") in AMOUNT_OPS

/** Whether [condition] is a schedule rule's date condition, the one its next date comes from. */
internal fun isDateCondition(condition: JsonObject): Boolean = condition.value("field") == "date" && condition.value("op") in DATE_OPS

/** [old] with the edit's payee, account, amount and date applied. */
internal fun editedConditions(
    old: List<JsonObject>,
    fields: JsonObject,
    payeeId: String?,
    accountId: String?,
): List<JsonObject> {
    val conditions = old.toMutableList()
    if (payeeId != null) conditions.upsertIs("payee", payeeId)
    if (accountId != null) conditions.upsertIs("account", accountId)
    val amount = fields["amountMinor"] ?: fields["amountRangeMinor"]
    val amountOp = fields.value("amountOp") as String?
    if (amount != null || amountOp != null) conditions.replaceAmount(amount, amountOp)
    fields["date"]?.let { date -> conditions.replaceDate(date) }
    return conditions
}

private fun MutableList<JsonObject>.upsertIs(
    field: String,
    value: String,
) {
    val index = indexOfFirst { it.value("op") == "is" && it.value("field") == field }
    val replacement =
        JsonObject(
            linkedMapOf(
                "field" to JsonPrimitive(field),
                "op" to JsonPrimitive("is"),
                "value" to JsonPrimitive(value),
            ),
        )
    if (index >= 0) this[index] = replacement else this += replacement
}

private fun MutableList<JsonObject>.replaceAmount(
    amount: JsonElement?,
    amountOp: String?,
) {
    val index = indexOfFirst(::isAmountCondition)
    if (index < 0) throw ActualEditException("This schedule is missing its amount rule. Sync the budget before editing it again.")
    var condition = this[index]
    if (amountOp != null) condition = JsonObject(condition + ("op" to JsonPrimitive(amountOp)))
    if (amount != null) condition = JsonObject(condition + ("value" to amount))
    this[index] = condition
}

private fun MutableList<JsonObject>.replaceDate(date: JsonElement) {
    val index = indexOfFirst(::isDateCondition)
    if (index < 0) throw ActualEditException("This schedule is missing its date rule. Sync the budget before editing it again.")
    this[index] = JsonObject(this[index] + ("value" to date))
}

/** Whether the edit moved the schedule's account or date, which resets its next date. */
internal fun accountOrDateChanged(
    old: List<JsonObject>,
    new: List<JsonObject>,
): Boolean {
    fun condition(
        list: List<JsonObject>,
        field: String,
    ) = list.firstOrNull { it.value("field") == field }?.let { JsonObject(it - "type" - "field") }
    return condition(old, "account") != condition(new, "account") || condition(old, "date") != condition(new, "date")
}

/** `updateActions`: keeps a rule's fixed "set amount" actions equal to the amount the schedule posts. */
internal fun syncAmountActions(
    conditions: List<JsonObject>,
    actions: JsonArray,
): JsonArray {
    val amount = scheduledAmount((conditions.firstOrNull(::isAmountCondition) ?: return actions)["value"])
    return JsonArray(
        actions.map { element ->
            val action = element.jsonObject
            val options = action["options"] as? JsonObject
            val fixed = options?.get("template") == null && options?.get("formula") == null
            if (action.value("op") == "set" && action.value("field") == "amount" && fixed) {
                JsonObject(action + ("value" to JsonPrimitive(amount)))
            } else {
                action
            }
        },
    )
}

/** Replaces the rule's plain "set category" actions when [fields] carries a categoryId; null clears them. */
internal fun withCategory(
    actions: JsonArray,
    fields: JsonObject,
): JsonArray {
    if ("categoryId" !in fields) return actions
    val categoryId = fields.value("categoryId") as String?
    val kept =
        actions.filterNot {
            val action = it.jsonObject
            action.value("op") == "set" && action.value("field") == "category" && action["options"] == null
        }
    val added = categoryId?.let { listOf(setAction("category", it)) }.orEmpty()
    return JsonArray(kept + added)
}

/** [item] with its field in the name Actual stores in the rules table. */
internal fun withInternalField(item: JsonObject): JsonObject {
    val field = (item["field"] as? JsonPrimitive)?.contentOrNull ?: return item
    return INTERNAL_FIELDS[field]?.let { JsonObject(item + ("field" to JsonPrimitive(it))) } ?: item
}
