package app.tandemforactual.ui.core.state

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun defaultCategoryRulesByPayee(rules: List<BudgetRecordEntity>): Map<String, List<String>> {
    val categoriesByPayee = mutableMapOf<String, MutableSet<String>>()
    rules.forEach { record ->
        val body = record.liveDefaultRuleBody() ?: return@forEach
        val payeeId = body.singlePayeeIsCondition() ?: return@forEach
        val actions = (body["actions"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        actions.forEach { action ->
            if (action.stringValue("field") == "category" && action.stringValue("op") == "set") {
                val categoryId = action["value"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                categoriesByPayee.getOrPut(payeeId, ::mutableSetOf).add(categoryId)
            }
        }
    }
    return categoriesByPayee.mapValues { (_, categories) -> categories.sorted() }
}

private fun BudgetRecordEntity.liveDefaultRuleBody(): JsonObject? {
    if (localDeleted || remoteDeleted) return null
    val body = recordBody() ?: return null
    val stage = body["stage"]?.jsonPrimitive?.contentOrNull
    val isDefaultAndRule =
        body.booleanValue("tombstone") != true && (stage == null || stage == "default") && body.stringValue("conditionsOp") == "and"
    return body.takeIf { isDefaultAndRule }
}

private fun JsonObject.singlePayeeIsCondition(): String? {
    val condition = (this["conditions"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().singleOrNull() ?: return null
    if (condition.stringValue("field") != "payee" || condition.stringValue("op") != "is") return null
    return condition["value"]?.jsonPrimitive?.contentOrNull
}

/** Narrows the rules list to rules whose conditions or actions name one of [ids]. */
internal data class RulesReferenceFilter(
    val ids: Set<String>,
    val label: UiText,
)

internal fun RulesReferenceFilter.matches(rule: BudgetRecordEntity): Boolean {
    val body = rule.recordBody() ?: return false
    return listOf("conditions", "actions").any { key ->
        (body[key] as? JsonArray).orEmpty().any { item ->
            when (val value = (item as? JsonObject)?.get("value")) {
                is JsonArray -> value.any { (it as? JsonPrimitive)?.contentOrNull in ids }
                is JsonPrimitive -> value.contentOrNull in ids
                else -> false
            }
        }
    }
}

/** Payees a live rule or schedule matches on or sets, so they're never offered for removal as unused. */
internal fun payeesInRules(rules: List<BudgetRecordEntity>): Set<String> =
    rules
        .filterNot { it.localDeleted || it.remoteDeleted }
        .mapNotNull { it.recordBody()?.takeIf { body -> body.booleanValue("tombstone") != true } }
        .flatMap { body -> listOf("conditions", "actions").flatMap { (body[it] as? JsonArray).orEmpty() } }
        .mapNotNull { it as? JsonObject }
        .filter { it.stringValue("field") in PAYEE_FIELDS }
        .flatMap { entry -> payeeValues(entry["value"]) }
        .toSet()

private fun payeeValues(value: JsonElement?): List<String> =
    when (value) {
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> listOfNotNull(value.contentOrNull)
        else -> emptyList()
    }

private val PAYEE_FIELDS = setOf("payee", "description")
