package app.tandemforactual.data.store

import app.tandemforactual.data.actual.bankImportedId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** How two transactions merge: the one kept, the one removed, and what the kept one takes from the other. */
data class BulkMergePlan(
    val keep: BulkTarget,
    val drop: BulkTarget,
    val keepFields: JsonObject,
)

enum class BulkMergeIssue { NOT_TWO, AMOUNTS_DIFFER, SPLIT }

/**
 * Actual's merge: keeps the bank-imported transaction, then the file-imported one, then the first; the kept one
 * takes the other's payee, category and notes where it has none, and is cleared or reconciled if either was.
 */
fun planBulkMerge(selected: List<BulkTarget>): Pair<BulkMergePlan?, BulkMergeIssue?> {
    val issue = bulkMergeIssue(selected)
    if (issue != null) return null to issue
    val (a, b) = selected
    val keepB =
        when {
            b.body.hasBankId() != a.body.hasBankId() -> b.body.hasBankId()
            else -> b.body.bulkText("importedPayee") != null && a.body.bulkText("importedPayee") == null
        }
    val (keep, drop) = if (keepB) b to a else a to b
    val merged =
        buildJsonObject {
            for (field in listOf("payee", "category", "notes")) {
                put(field, (keep.body.bulkText(field) ?: drop.body.bulkText(field)).jsonOrNull())
            }
            for (field in listOf("cleared", "reconciled")) {
                put(field, JsonPrimitive(keep.body.bulkFlag(field) || drop.body.bulkFlag(field)))
            }
        }
    val fields = merged.filter { (field, value) -> keep.body[field].orJsonNull() != value }
    return BulkMergePlan(keep, drop, JsonObject(fields)) to null
}

private fun JsonObject.hasBankId(): Boolean = bankImportedId(bulkText("importedId")) != null

private fun bulkMergeIssue(selected: List<BulkTarget>): BulkMergeIssue? =
    when {
        selected.size != 2 -> BulkMergeIssue.NOT_TWO
        selected[0].body.bulkLong("amount") != selected[1].body.bulkLong("amount") -> BulkMergeIssue.AMOUNTS_DIFFER
        selected.any { it.parent != null || it.body.isBulkSplit() || it.body.bulkFlag("isChild") } -> BulkMergeIssue.SPLIT
        else -> null
    }

/**
 * The transactions a duplicate creates, as Actual copies them: a split line copies its whole split, and of a
 * transfer whose two sides are both selected only one is copied, since copying it makes the other side too.
 */
fun bulkDuplicateSources(selected: List<BulkTarget>): List<BulkTarget> {
    val sources = LinkedHashMap<String, BulkTarget>()
    for (target in selected) {
        val source = target.parent ?: target
        val pairedWith = source.body.bulkText("transferId")
        if (pairedWith != null && (pairedWith in sources || sources.values.any { it.body.bulkText("transferId") == source.id })) continue
        sources.getOrPut(source.id) { source }
    }
    return sources.values.toList()
}

/** The create patch for a copy of [source]: its fields, and its lines when it is split; uncleared, as Actual's duplicate is. */
fun bulkDuplicatePatch(source: JsonObject): JsonObject =
    buildJsonObject {
        val lines = (source["subtransactions"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        for (field in listOf("account", "amount", "date", "payee", "category", "notes")) {
            put(field, source[field].orJsonNull())
        }
        put("cleared", JsonPrimitive(false))
        if (lines.isNotEmpty()) {
            put("category", JsonNull)
            put(
                "subtransactions",
                JsonArray(
                    lines.map { line ->
                        buildJsonObject { listOf("amount", "category", "notes").forEach { put(it, line[it].orJsonNull()) } }
                    },
                ),
            )
        }
    }

private const val BULK_KEY_PREFIX = "bulk:"

/** The outbox key for one write of a bulk action, so the writes it sends stay together as one change in Actual. */
fun bulkIdempotencyKey(
    groupId: String,
    operationId: String,
): String = "$BULK_KEY_PREFIX$groupId:$operationId"

private const val REPLACED_KEY_PREFIX = "replaced:"

/** The key a waiting write keeps once bulk action [groupId] has replaced it, so the action's undo can find it again. */
fun replacedIdempotencyKey(
    groupId: String,
    operationId: String,
): String = "$REPLACED_KEY_PREFIX$groupId:$operationId"

/** The prefix of [replacedIdempotencyKey] for every write bulk action [groupId] replaced. */
fun replacedKeyPrefix(groupId: String): String = replacedIdempotencyKey(groupId, "")

/** The bulk action a write belongs to, or null for a write made on its own. */
fun bulkGroupOf(idempotencyKey: String): String? =
    idempotencyKey
        .takeIf { it.startsWith(BULK_KEY_PREFIX) }
        ?.removePrefix(BULK_KEY_PREFIX)
        ?.substringBefore(':', "")
        ?.ifEmpty { null }

private const val SUPERSEDED_BY_PREFIX = "superseded-by:"

/** The error code of a waiting write that [operationId] replaced, naming it. */
fun supersededByCode(operationId: String): String = "$SUPERSEDED_BY_PREFIX$operationId"

/** The write that replaced a superseded one, or null for any other error code. */
fun supersededBy(errorCode: String?): String? =
    errorCode?.takeIf { it.startsWith(SUPERSEDED_BY_PREFIX) }?.removePrefix(SUPERSEDED_BY_PREFIX)
