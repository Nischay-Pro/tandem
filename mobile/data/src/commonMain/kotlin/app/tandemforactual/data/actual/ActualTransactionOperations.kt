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
    private val ids = TandemTransactionIds(writer.db)
    private val learning = CategoryLearning(writer)

    init {
        db.execute(
            "CREATE TABLE IF NOT EXISTS tandem_operations " +
                "(operation_id TEXT PRIMARY KEY, transaction_id TEXT NOT NULL, status TEXT NOT NULL, " +
                "error_code TEXT, conflict_type TEXT, conflicting_fields TEXT NOT NULL DEFAULT '[]')",
        )
        db.createOperationWrites()
        db.createEditPositions()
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
        learnCategories: Boolean = false,
    ): OperationOutcome =
        find(operationId) ?: writer.inGroup(group) { submitNow(operationId, transactionId, action, patch, baseSnapshot, learnCategories) }

    private fun submitNow(
        operationId: String,
        transactionId: String,
        action: String,
        sent: JsonObject,
        baseSnapshot: JsonObject?,
        learnCategories: Boolean,
    ): OperationOutcome =
        writer.batch {
            val patch = MovedCategories(db).resolve(sent)
            val result = OperationResult(operationId, transactionId)
            val before = if (learnCategories) learning.categoriesBefore(ids.rowId(transactionId)) else emptyMap()
            val after = writer.clock.clock.timestamp
            val source = if (action == "create") entrySource(ids.rowId(transactionId)) else editSource(operationId)
            val outcome =
                writer.rowIds.from(source) {
                    when (action) {
                        "create" -> create(result, patch)
                        "update", "delete" -> change(result, action, patch, baseSnapshot ?: invalidRequest("baseSnapshot is required"))
                        else -> invalidRequest("Unsupported action $action")
                    }
                }
            if (action == "update") writer.recordOperationWrites(operationId, ids.rowId(transactionId), after)
            if (learnCategories && outcome.status == OperationStatus.COMMITTED) learnFrom(transactionId, sent, before)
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
            db.saveEditPosition(outcome.operationId)
            outcome
        }

    /** The entries a form save gave a category, as the ones Actual learns from. */
    private fun learnFrom(
        transactionId: String,
        sent: JsonObject,
        before: Map<String, String?>,
    ) {
        val row = reader.transaction(transactionId)?.value("id") as String? ?: return
        learning.learnFromSave(row, sent, before)
    }

    private fun create(
        result: OperationResult,
        patch: JsonObject,
    ): OperationOutcome {
        if (!isNewTransactionId(result.transactionId)) invalidRequest("transactionId must be a stable Tandem transaction ID")
        val input = parseCreate(patch)
        val rulesSetCategory = (patch[RULES_SET_CATEGORY] as? JsonPrimitive)?.booleanOrNull == true
        val rowId = ids.rowId(result.transactionId)
        val existing = reader.transaction(rowId)
        return when {
            existing != null -> {
                val mismatched = createMismatches(existing, input, rulesSetCategory)
                if (mismatched.isEmpty()) result.committed() else result.conflict("transaction-id-already-exists", mismatched)
            }

            ids.ownRow(rowId) != null -> {
                result.deletedRemotely()
            }

            else -> {
                createNew(result, rowId, patch, input, rulesSetCategory)
            }
        }
    }

    private fun createNew(
        result: OperationResult,
        rowId: String,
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
            listOf(newTransaction(rowId, input, split)),
            runTransfers = transfer != null,
            keepCategory = !rulesSetCategory,
        )
        return result.committed()
    }

    private fun newTransaction(
        rowId: String,
        input: Map<String, Any?>,
        split: List<Map<String, Any?>>?,
    ): Map<String, Any?> {
        val transaction =
            linkedMapOf(
                "id" to rowId,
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
                ?: return if (action == "delete") result.committed() else result.deletedRemotely()
        if (base.value("transferId") != latest.value("transferId")) return result.conflict("transfer-pair-changed", listOf("transferId"))
        val actualId = latest.value("id") as String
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
        val paired =
            counterpart.value("transferId") == actualId &&
                (counterpart.value("amount") as Long) == -(latest.value("amount") as Long)
        return if (paired) null else result.conflict("transfer-pair-changed", listOf("transferId", "amount"))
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

    fun deletedRemotely() = conflict("deleted-remotely", listOf("\$entity"))

    fun rejected(errorCode: String) = OperationOutcome(operationId, transactionId, OperationStatus.REJECTED, errorCode = errorCode)
}

/** A patch field that marks a save from the entry form, whose category Actual learns from; it is not sent on as a field. */
const val TEACHES_CATEGORIES = "teaches_categories"

/** A create field that lets the budget's rules replace the category the transaction was added with. */
const val RULES_SET_CATEGORY = "rules_set_category"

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
