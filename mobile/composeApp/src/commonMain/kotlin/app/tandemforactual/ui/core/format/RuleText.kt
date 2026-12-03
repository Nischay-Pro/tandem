package app.tandemforactual.ui.core.format

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

private val ruleFieldLabels =
    mapOf(
        "payee" to "Payee",
        "imported_payee" to "Imported payee",
        "notes" to "Notes",
        "account" to "Account",
        "category" to "Category",
        "amount" to "Amount",
    )

internal fun ruleFieldLabel(wireField: String?): String =
    ruleFieldLabels[wireField]
        ?: wireField?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
        ?: "Field"

internal fun ruleOperatorLabel(op: String): String =
    when (op) {
        "is" -> "is"
        "isNot" -> "is not"
        "oneOf" -> "is one of"
        "notOneOf" -> "is not one of"
        "contains" -> "contains"
        "doesNotContain" -> "doesn’t contain"
        "matches" -> "matches pattern"
        "isapprox" -> "is about"
        "isbetween" -> "is between"
        "gt" -> "is more than"
        "gte" -> "is at least"
        "lt" -> "is less than"
        "lte" -> "is at most"
        else -> op
    }

/** Names of accounts, categories, groups and payees by id, keyed by the rule field that refers to them. */
internal fun ruleNamesByField(
    accountRecords: List<BudgetRecordEntity>,
    categoryRecords: List<BudgetRecordEntity>,
    categoryGroupRecords: List<BudgetRecordEntity>,
    payeeRecords: List<BudgetRecordEntity>,
): Map<String, Map<String, String>> =
    mapOf(
        "account" to accountRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "category" to categoryRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "category_group" to categoryGroupRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
        "payee" to payeeRecords.mapNotNull { it.recordName()?.let { name -> it.recordId to name } }.toMap(),
    )

/** A rule's conditions, actions and stage in words, as the rules list shows it. */
internal data class RuleText(
    val conditions: String,
    val actions: String,
    val stage: String?,
)

internal fun ruleText(
    body: JsonObject?,
    namesByField: Map<String, Map<String, String>>,
    displaySettings: BudgetDisplaySettings?,
): RuleText {
    val conditions = (body?.get("conditions") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val actions = (body?.get("actions") as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val stage =
        when (body?.stringValue("stage")) {
            "pre" -> "Runs first"
            "post" -> "Runs last"
            else -> null
        }
    val values = RuleValueText(namesByField, displaySettings)
    return RuleText(ruleConditionSummary(conditions, values), ruleActionSummary(actions, values), stage)
}

/** A condition or action value in words: names for ids, money for amounts. */
internal class RuleValueText(
    private val namesByField: Map<String, Map<String, String>>,
    private val displaySettings: BudgetDisplaySettings?,
) {
    fun text(
        wireField: String?,
        raw: JsonElement?,
    ): String? =
        when (raw) {
            is JsonArray -> raw.mapNotNull { primitive(wireField, it as? JsonPrimitive) }.joinToString(", ")
            is JsonPrimitive -> primitive(wireField, raw)
            is JsonObject -> range(wireField, raw) ?: raw.toString()
            else -> null
        }

    private fun primitive(
        wireField: String?,
        raw: JsonPrimitive?,
    ): String? {
        val content = raw?.contentOrNull ?: return null
        val amount = raw.longOrNull?.takeIf { wireField == "amount" }
        return when {
            amount != null -> formatCurrency(amount, displaySettings)
            else -> namesByField[wireField]?.get(content) ?: content
        }
    }

    private fun range(
        wireField: String?,
        raw: JsonObject,
    ): String? {
        val low = primitive(wireField, raw["num1"] as? JsonPrimitive) ?: return null
        val high = primitive(wireField, raw["num2"] as? JsonPrimitive) ?: return null
        return "$low and $high"
    }
}

internal fun ruleConditionSummary(
    conditions: List<JsonObject>,
    values: RuleValueText,
): String =
    conditions
        .joinToString(" · ") { condition ->
            val wireField = condition.stringValue("field")
            val options = condition["options"] as? JsonObject
            val field =
                when {
                    wireField == "amount" && options?.stringValue("outflow") == "true" -> "Money out"
                    wireField == "amount" && options?.stringValue("inflow") == "true" -> "Money in"
                    else -> ruleFieldLabel(wireField)
                }
            val operation = ruleOperatorLabel(condition.stringValue("op") ?: "is")
            val value = values.text(wireField, condition["value"])
            listOfNotNull(field, operation, value).joinToString(" ")
        }.ifBlank { "Every transaction" }

internal fun ruleActionSummary(
    actions: List<JsonObject>,
    values: RuleValueText,
): String =
    actions
        .joinToString(" · ") { action ->
            val wireField = action.stringValue("field")
            val value = values.text(wireField, action["value"] as? JsonPrimitive)
            when (action.stringValue("op")) {
                "append-notes" -> {
                    "Add “$value” to end of notes"
                }

                "prepend-notes" -> {
                    "Add “$value” to start of notes"
                }

                "delete-transaction" -> {
                    "Delete transaction"
                }

                "link-schedule" -> {
                    "Link schedule"
                }

                "set-split-amount" -> {
                    "Split transaction"
                }

                else -> {
                    when {
                        wireField == "cleared" -> if (value == "true") "Mark cleared" else "Mark not cleared"
                        else -> "Set ${ruleFieldLabel(wireField).lowercase()} to ${value.orEmpty()}"
                    }
                }
            }
        }.ifBlank { "No actions" }
