package app.tandemforactual.data.actual

import app.tandemforactual.data.json.longOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray

enum class OperationStatus { COMMITTED, CONFLICT, REJECTED }

data class OperationOutcome(
    val operationId: String,
    val transactionId: String,
    val status: OperationStatus,
    val errorCode: String? = null,
    val conflictType: String? = null,
    val conflictingFields: List<String> = emptyList(),
)

class InvalidTransactionRequestException(
    message: String,
) : IllegalArgumentException(message)

/**
 * Applies Tandem's transaction writes to the device's Actual database with the checks Tandem's API made: validation,
 * three-way conflict detection against the latest synced state, and transfer-pair integrity. Each outcome is stored so
 * a retried operation returns the same result instead of writing twice.
 */
class ActualTransactionOperations(
    private val writer: ActualWriter,
    private val transactions: ActualTransactions = ActualTransactions(writer),
) {
    private val db get() = writer.db
    private val reader = ActualBudgetReader(writer.db)
    private val checks = TransactionChecks(writer.db)
    private val edits = TransactionEdits(writer, transactions, checks)

    init {
        db.execute(
            "CREATE TABLE IF NOT EXISTS tandem_operations " +
                "(operation_id TEXT PRIMARY KEY, transaction_id TEXT NOT NULL, status TEXT NOT NULL, " +
                "error_code TEXT, conflict_type TEXT, conflicting_fields TEXT NOT NULL DEFAULT '[]')",
        )
    }

    fun find(operationId: String): OperationOutcome? =
        db.first("SELECT * FROM tandem_operations WHERE operation_id = ?", operationId)?.let {
            OperationOutcome(
                it["operation_id"] as String,
                it["transaction_id"] as String,
                OperationStatus.valueOf(it["status"] as String),
                it["error_code"] as String?,
                it["conflict_type"] as String?,
                Json.parseToJsonElement(it["conflicting_fields"] as String).jsonArray.map { field -> (field as JsonPrimitive).content },
            )
        }

    fun submit(
        operationId: String,
        transactionId: String,
        action: String,
        patch: JsonObject,
        baseSnapshot: JsonObject?,
        group: String? = null,
    ): OperationOutcome = find(operationId) ?: writer.inGroup(group) { submitNow(operationId, transactionId, action, patch, baseSnapshot) }

    private fun submitNow(
        operationId: String,
        transactionId: String,
        action: String,
        patch: JsonObject,
        baseSnapshot: JsonObject?,
    ): OperationOutcome =
        writer.batch {
            val result = OperationResult(operationId, transactionId)
            val outcome =
                when (action) {
                    "create" -> create(result, patch)
                    "update", "delete" -> change(result, action, patch, baseSnapshot ?: invalidRequest("baseSnapshot is required"))
                    else -> invalidRequest("Unsupported action $action")
                }
            db.execute(
                "INSERT INTO tandem_operations " +
                    "(operation_id, transaction_id, status, error_code, conflict_type, conflicting_fields) VALUES (?, ?, ?, ?, ?, ?)",
                outcome.operationId,
                outcome.transactionId,
                outcome.status.name,
                outcome.errorCode,
                outcome.conflictType,
                JsonArray(outcome.conflictingFields.map(::JsonPrimitive)).toString(),
            )
            outcome
        }

    private fun create(
        result: OperationResult,
        patch: JsonObject,
    ): OperationOutcome {
        if (!TANDEM_ID.matches(result.transactionId)) invalidRequest("transactionId must be a stable Tandem transaction ID")
        val input = parseCreate(patch)
        val rulesSetCategory = (patch[RULES_SET_CATEGORY] as? JsonPrimitive)?.booleanOrNull == true
        return reader.transaction(result.transactionId)?.let { existing ->
            val mismatched = createMismatches(existing, input, rulesSetCategory)
            if (mismatched.isEmpty()) result.committed() else result.conflict("transaction-id-already-exists", mismatched)
        } ?: createNew(result, patch, input, rulesSetCategory)
    }

    private fun createNew(
        result: OperationResult,
        patch: JsonObject,
        input: Map<String, Any?>,
        rulesSetCategory: Boolean,
    ): OperationOutcome {
        val split = parseSplit(patch, input["amount"] as Long)
        val issue = checks.validateCreate(input) ?: split?.let(checks::splitIssue)
        if (issue != null) return result.rejected(issue)
        val transfer =
            input["payee"]?.let { payee ->
                db.first("SELECT transfer_acct FROM payees WHERE id = ?", payee)?.get("transfer_acct")
            }
        transactions.addTransactions(
            input["account"] as String,
            listOf(newTransaction(result.transactionId, input, split)),
            runTransfers = transfer != null,
            keepCategory = !rulesSetCategory,
        )
        return result.committed()
    }

    private fun newTransaction(
        transactionId: String,
        input: Map<String, Any?>,
        split: List<Map<String, Any?>>?,
    ): Map<String, Any?> {
        val transaction =
            linkedMapOf(
                "date" to input["date"],
                "amount" to input["amount"],
                "payee" to input["payee"],
            )
        if (input["payee"] == null) input["payee_name"]?.let { transaction["payee_name"] = it }
        input["imported_payee"]?.let { transaction["imported_payee"] = it }
        val offBudget = truthy(db.first("SELECT offbudget FROM accounts WHERE id = ?", input["account"])?.get("offbudget"))
        if (input["category"] != null && !offBudget) transaction["category"] = input["category"]
        transaction["notes"] = input["notes"]
        transaction["cleared"] = input["cleared"]
        input["reconciled"]?.let { transaction["reconciled"] = it }
        transaction["imported_id"] = transactionId
        if (split != null && !offBudget) {
            transaction["category"] = null
            transaction["subtransactions"] = split
        }
        return transaction
    }

    private fun change(
        result: OperationResult,
        action: String,
        patch: JsonObject,
        base: JsonObject,
    ): OperationOutcome {
        val latest =
            reader.transaction(result.transactionId)
                ?: return if (action == "delete") result.committed() else result.conflict("deleted-remotely", listOf("\$entity"))
        if (base.value("transferId") != latest.value("transferId")) return result.conflict("transfer-pair-changed", listOf("transferId"))
        val actualId = actualId(result.transactionId)
        return transferPairIssue(result, latest, actualId)
            ?: when {
                action == "delete" -> edits.delete(result, base, latest, actualId)
                "subtransactions" in patch -> edits.resplit(result, patch, base, latest, actualId)
                else -> edits.update(result, parsePatch(patch), base, latest, actualId)
            }
    }

    private fun transferPairIssue(
        result: OperationResult,
        latest: JsonObject,
        actualId: String,
    ): OperationOutcome? {
        val transferId = latest.value("transferId") as String? ?: return null
        val counterpart = reader.transaction(transferId) ?: return result.conflict("transfer-pair-incomplete", listOf("transferId"))
        // Actual stores the pair links as row IDs, while Tandem snapshots can use imported IDs.
        val paired =
            actualId(counterpart.value("id") as String) == transferId &&
                counterpart.value("transferId") == actualId &&
                (counterpart.value("amount") as Long) == -(latest.value("amount") as Long)
        return if (paired) null else result.conflict("transfer-pair-changed", listOf("transferId", "amount"))
    }

    private fun actualId(transactionId: String): String =
        if (TANDEM_ID.matches(transactionId)) {
            db.first("SELECT id FROM v_transactions WHERE imported_id = ?", transactionId)?.get("id") as String
        } else {
            transactionId
        }
}

internal class OperationResult(
    private val operationId: String,
    val transactionId: String,
) {
    fun committed() = OperationOutcome(operationId, transactionId, OperationStatus.COMMITTED)

    fun conflict(
        type: String,
        fields: List<String>,
    ) = OperationOutcome(operationId, transactionId, OperationStatus.CONFLICT, conflictType = type, conflictingFields = fields)

    fun rejected(errorCode: String) = OperationOutcome(operationId, transactionId, OperationStatus.REJECTED, errorCode = errorCode)
}

/** A create field that lets the budget's rules replace the category the transaction was added with. */
const val RULES_SET_CATEGORY = "rules_set_category"

private val TANDEM_ID = Regex("^tandem:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)

internal fun invalidRequest(message: String): Nothing = throw InvalidTransactionRequestException(message)

internal fun JsonObject.value(key: String): Any? = scalar(this[key])

internal fun scalar(element: JsonElement?): Any? =
    when (element) {
        null, JsonNull -> {
            null
        }

        is JsonPrimitive -> {
            if (element.isString) {
                element.content
            } else {
                element.booleanOrNull ?: element.longOrNull
                    ?: element.content.toDouble()
            }
        }

        else -> {
            element
        }
    }
