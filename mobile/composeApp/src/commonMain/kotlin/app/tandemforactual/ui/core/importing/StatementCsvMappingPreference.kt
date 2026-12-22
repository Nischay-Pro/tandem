package app.tandemforactual.ui.core.importing

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.BUDGET_ID_FIELD
import app.tandemforactual.ui.core.SERVER_URL_KEY
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal data class StatementCsvMappingPreference(
    val serverUrl: String,
    val budgetId: String,
    val accountId: String,
    val headers: List<String>,
    val dateOrder: StatementDateOrder,
    val columns: StatementCsvColumnMapping,
)

internal fun decodeStatementCsvMappingPreferences(serialized: String): List<StatementCsvMappingPreference> {
    val root = runCatching { Json.parseToJsonElement(serialized) as? JsonArray }.getOrNull() ?: return emptyList()
    return root
        .mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val serverUrl = item.stringValue(SERVER_URL_KEY)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val budgetId = item.stringValue(BUDGET_ID_FIELD)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val accountId = item.stringValue(ACCOUNT_ID_FIELD)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val headers =
                (item["headers"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val columnsObject = item["columns"] as? JsonObject ?: return@mapNotNull null
            val columns =
                StatementCsvColumnMapping(
                    dateColumn = columnsObject.intValue("dateColumn"),
                    amountColumn = columnsObject.intValue("amountColumn"),
                    debitColumn = columnsObject.intValue("debitColumn"),
                    creditColumn = columnsObject.intValue("creditColumn"),
                    referenceColumn = columnsObject.intValue("referenceColumn"),
                    payeeColumn = columnsObject.intValue("payeeColumn"),
                    notesColumn = columnsObject.intValue("notesColumn"),
                )
            if (!columns.isUsable) return@mapNotNull null
            StatementCsvMappingPreference(
                serverUrl = serverUrl,
                budgetId = budgetId,
                accountId = accountId,
                headers = headers,
                dateOrder =
                    StatementDateOrder.entries.firstOrNull { it.name == item.stringValue("dateOrder") }
                        ?: StatementDateOrder.MONTH_DAY_YEAR,
                columns = columns,
            )
        }.takeLast(MAX_SAVED_STATEMENT_CSV_MAPPINGS)
}

internal fun encodeStatementCsvMappingPreferences(preferences: List<StatementCsvMappingPreference>): String =
    buildJsonArray {
        preferences
            .filter {
                it.serverUrl.isNotBlank() &&
                    it.budgetId.isNotBlank() &&
                    it.accountId.isNotBlank() &&
                    it.headers.isNotEmpty() &&
                    it.columns.isUsable
            }.distinctBy { Triple(it.serverUrl, it.budgetId, it.accountId) }
            .takeLast(MAX_SAVED_STATEMENT_CSV_MAPPINGS)
            .forEach { preference ->
                add(
                    buildJsonObject {
                        put(BUDGET_ID_FIELD, preference.budgetId)
                        put(SERVER_URL_KEY, preference.serverUrl)
                        put(ACCOUNT_ID_FIELD, preference.accountId)
                        put("headers", buildJsonArray { preference.headers.forEach { add(JsonPrimitive(it)) } })
                        put("dateOrder", preference.dateOrder.name)
                        put(
                            "columns",
                            buildJsonObject {
                                putNullableInt("dateColumn", preference.columns.dateColumn)
                                putNullableInt("amountColumn", preference.columns.amountColumn)
                                putNullableInt("debitColumn", preference.columns.debitColumn)
                                putNullableInt("creditColumn", preference.columns.creditColumn)
                                putNullableInt("referenceColumn", preference.columns.referenceColumn)
                                putNullableInt("payeeColumn", preference.columns.payeeColumn)
                                putNullableInt("notesColumn", preference.columns.notesColumn)
                            },
                        )
                    },
                )
            }
    }.toString()

internal fun statementCsvMappingPreferenceFor(
    serialized: String,
    serverUrl: String,
    budgetId: String,
    accountId: String,
    headers: List<String>,
): StatementCsvMappingPreference? =
    decodeStatementCsvMappingPreferences(serialized).lastOrNull {
        it.serverUrl == serverUrl && it.budgetId == budgetId && it.accountId == accountId && it.headers == headers
    }

internal fun updateStatementCsvMappingPreference(
    serialized: String,
    preference: StatementCsvMappingPreference,
): String {
    val previous = decodeStatementCsvMappingPreferences(serialized)
    return encodeStatementCsvMappingPreferences(
        previous.filterNot {
            it.serverUrl == preference.serverUrl && it.budgetId == preference.budgetId && it.accountId == preference.accountId
        } + preference,
    )
}

private const val MAX_SAVED_STATEMENT_CSV_MAPPINGS = 100

private fun JsonObject.stringValue(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

private fun JsonObject.intValue(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull?.takeIf { it >= 0 }

private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableInt(
    key: String,
    value: Int?,
) {
    put(key, value?.let(::JsonPrimitive) ?: JsonNull)
}
