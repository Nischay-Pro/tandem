package app.tandemforactual.data.store

import app.tandemforactual.data.actual.TRANSACTION_SORT_ORDER_FIELD
import app.tandemforactual.data.json.longOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal const val BUDGET_MUTATION_RECORD_TYPE = "budget-mutation"

/** Writes Actual hasn't taken that are not in flight, so their ids may still change. */
internal val WAITING_WRITE_STATUSES = setOf("queued", "uncertain", "conflict", "rejected")

/** [WAITING_WRITE_STATUSES] and the write in flight: everything of a budget still to settle. */
internal val UNSETTLED_WRITE_STATUSES = WAITING_WRITE_STATUSES + "sending"
internal const val SCHEDULE_ACTION_RECORD_TYPE = "schedule-action"

/** Record types whose sends happen in their own queues rather than inside sync. */
internal val QUEUE_OWNED_RECORD_TYPES = listOf(BUDGET_MUTATION_RECORD_TYPE, SCHEDULE_ACTION_RECORD_TYPE)
internal const val BUDGET_MUTATION_METADATA_RECORD_TYPE = "budget-mutation-metadata"
internal const val BUDGET_MUTATION_METADATA_OPERATION_ID = "tandem-budget-mutation-metadata"
internal const val BUDGET_MUTATION_METADATA_IDEMPOTENCY_KEY = "tandem-budget-mutation-metadata-v1"
internal const val BUDGET_MUTATION_METADATA_BUDGET_ID = "tandem-internal"
internal const val BUDGET_MUTATION_METADATA_RECORD_ID = "category-queue"
internal const val TERMINAL_OUTBOX_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1_000

internal fun scheduleActionExpectedDate(payloadJson: String): String? =
    runCatching {
        Json
            .parseToJsonElement(payloadJson)
            .jsonObject["expectedNextDate"]
            ?.jsonPrimitive
            ?.contentOrNull
    }.getOrNull()

internal fun parseDisplayMetadata(bodyJson: String?): BudgetRecordDisplayMetadata? =
    bodyJson?.let { json ->
        runCatching {
            val body = Json.parseToJsonElement(json).jsonObject
            BudgetRecordDisplayMetadata(
                displayName = body.displayString("name")?.takeIf { it.isNotBlank() },
                notes = body.displayString("notes")?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

/** The split an Actual part's id names: its own id begins with the split's, then a slash. */
internal fun partsSplitFromId(recordId: String): String? = recordId.substringBefore('/', "").takeIf { it.isNotEmpty() }

internal data class TransactionSearchMetadata(
    val cleared: Boolean?,
    val reconciled: Boolean?,
    val approved: Boolean?,
    val matched: Boolean?,
    val transfer: Boolean?,
    val isParent: Boolean,
    val sortOrder: Double?,
    val parentId: String?,
)

internal fun parseTransactionSearchMetadata(bodyJson: String?): TransactionSearchMetadata? =
    bodyJson?.let { json ->
        runCatching {
            val body = Json.parseToJsonElement(json).jsonObject
            TransactionSearchMetadata(
                cleared = body.displayBooleanOrNull("cleared"),
                reconciled = body.displayBooleanOrNull("reconciled"),
                approved = body.displayBooleanOrNull("approved"),
                matched = body.displayBooleanOrNull("matched"),
                transfer =
                    body.displayString("transfer_id") != null ||
                        body.displayString("transferId") != null ||
                        body.displayBooleanOrNull("is_transfer") == true ||
                        body.displayBooleanOrNull("isTransfer") == true,
                isParent = body.displayBooleanOrNull("is_parent") ?: body.displayBooleanOrNull("isParent") ?: false,
                sortOrder = (body[TRANSACTION_SORT_ORDER_FIELD] as? JsonPrimitive)?.doubleOrNull,
                parentId = (body.displayString("parentId") ?: body.displayString("parent_id"))?.trim()?.takeIf { it.isNotEmpty() },
            )
        }.getOrNull()
    }

internal const val SNAPSHOT_LOCAL_BATCH_SIZE = 500
internal const val QUERY_ID_CHUNK = 400
internal const val MAX_RECENT_RECORDS = 500
private const val LAST_WEEKDAY = 6
internal const val STABLE_AFTER_MS = 75L

internal fun snapshotKey(
    generation: String,
    cursor: String,
): String = "$generation:$cursor"

internal fun JsonObject.displayString(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it != JsonNull }?.contentOrNull

private fun JsonObject.displayBooleanOrNull(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.displayInt(name: String): Int? =
    (this[name] as? JsonPrimitive)
        ?.longOrNull
        ?.takeIf {
            it in 0..LAST_WEEKDAY
        }?.toInt()

internal fun JsonObject.displayBoolean(name: String): Boolean =
    (this[name] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull == "true") } ?: false

/**
 * [stabilized] for lists too large to keep a second copy of: it holds no earlier value to compare with, so a change that
 * leaves the list equal reaches the collector too, which keeps what it has when [transform]'s result is equal.
 */
@OptIn(FlowPreview::class)
internal fun <T, R> Flow<T>.stabilizedWithoutHistory(transform: (T) -> R): Flow<R> =
    debounce(STABLE_AFTER_MS)
        .map(transform)
        .flowOn(Dispatchers.Default)

@OptIn(FlowPreview::class)
internal fun <T> Flow<T>.stabilized(): Flow<T> =
    debounce(STABLE_AFTER_MS)
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
