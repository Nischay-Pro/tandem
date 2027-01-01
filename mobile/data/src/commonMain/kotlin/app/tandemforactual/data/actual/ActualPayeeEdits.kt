package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun ActualBudgetEdits.insertPayee(payee: Map<String, Any?>): String {
    val id = writer.insert("payees", payee)
    writer.insert("payee_mapping", linkedMapOf("id" to id, "targetId" to id))
    return id
}

fun ActualBudgetEdits.createPayee(name: String): String =
    writer.batch {
        if (payees().any {
                (it["name"] as String?).orEmpty().trim().lowercase() == name.trim().lowercase()
            }
        ) {
            fail("A payee with this name already exists")
        }
        insertPayee(linkedMapOf("id" to writer.rowIds.payee(name.trim()), "name" to name))
    }

internal fun ActualBudgetEdits.regularPayee(id: String) = payees().firstOrNull { it["id"] == id && it["transfer_acct"] == null }

fun ActualBudgetEdits.renamePayee(
    id: String,
    name: String,
) = writer.batch {
    val clean = name.trim()
    if (clean.isEmpty() || clean.length > MAX_PAYEE_NAME_LENGTH) fail("Payee names must be between 1 and 100 characters")
    regularPayee(id) ?: fail("Choose a payee in this budget")
    writer.update("payees", id, mapOf("name" to clean))
}

fun ActualBudgetEdits.mergePayee(
    id: String,
    targetId: String,
) = writer.batch {
    if (id == targetId) fail("Choose a different payee to merge into")
    if (regularPayee(id) == null || regularPayee(targetId) == null) fail("Choose two payees in this budget")
    db.query("SELECT id FROM payee_mapping WHERE targetId = ?", id).forEach {
        writer.update(
            "payee_mapping",
            it["id"] as String,
            mapOf(
                "targetId" to targetId,
            ),
        )
    }
    writer.update("payee_mapping", id, mapOf("targetId" to targetId))
    writer.delete("payees", id)
}

fun ActualBudgetEdits.deletePayee(id: String) =
    writer.batch {
        regularPayee(id) ?: fail("Choose a payee in this budget")
        writer.delete("payees", id)
    }

internal fun ActualBudgetEdits.condition(
    field: String,
    op: String,
    value: JsonElement,
) = JsonObject(linkedMapOf("field" to JsonPrimitive(field), "op" to JsonPrimitive(op), "value" to value))

private const val MAX_PAYEE_NAME_LENGTH = 100
