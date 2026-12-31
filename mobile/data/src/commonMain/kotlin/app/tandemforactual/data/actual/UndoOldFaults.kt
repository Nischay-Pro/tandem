package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * Which of [families] undoing [set] only brings back as they were: it deleted their rows and nothing else, so whatever
 * doesn't add up among them was there before. Not so if anything else of a family, or of what it was linked to, was
 * written shortly before or since: that is part of the same edit, which Actual's web app and API write in steps.
 */
internal fun ActualDatabase.broughtBackAsTheyWere(
    set: ChangeSet,
    families: List<Set<String>>,
    end: String,
): Set<Set<String>> {
    val own = set.rows.filter { it.dataset == "transactions" }.associateBy { it.row }
    val tied =
        families
            .filter { deletedOnly(it, own) && untouchedSince(it, end) }
            .associateWith { family -> family + family.flatMap(::linkedBefore) }
    if (tied.isEmpty()) return emptySet()
    val written = writtenAround(set, tied.values.flatMapTo(HashSet()) { it }).toSet()
    return tied.filterValues { ids -> ids.none(written::contains) }.keys
}

private fun deletedOnly(
    family: Set<String>,
    own: Map<String, RowChange>,
) = family.mapNotNull(own::get).all { row -> !row.created && row.deleted && row.fields.all { it.column == "tombstone" } }

private fun ActualDatabase.untouchedSince(
    family: Set<String>,
    end: String,
) = family.none { first("SELECT row FROM messages_crdt WHERE dataset = 'transactions' AND row = ? AND timestamp > ?", it, end) != null }

/**
 * Those of [ids] written shortly before [set] or since by another change, themselves or through a split line or other
 * side that is or was tied to them. Each at most once, however much else was written in that time.
 */
internal fun ActualDatabase.writtenAround(
    set: ChangeSet,
    ids: Set<String>,
): List<String> =
    query(
        WRITTEN_AROUND,
        ActualTimestamp.since(isoMillis(set.millis - SAME_EDIT_MILLIS)),
        jsonArray(set.rows.filter { it.dataset == "transactions" }.map { it.row }),
        jsonArray(ids),
    ).map { it["id"] as String }

private fun jsonArray(ids: Iterable<String>) = JsonArray(ids.map(::JsonPrimitive)).toString()

private fun ActualDatabase.linkedBefore(id: String): List<String> =
    query("SELECT value FROM messages_crdt WHERE dataset = 'transactions' AND row = ? AND column IN ($LINKS)", id)
        .mapNotNull { (CrdtValue.deserialize(it["value"] as String) as? CrdtValue.Text)?.value }

private const val LINKS = "'transferred_id', 'parent_id'"

/** The timestamp alone picks the index for recent, so only the recent part of the log is read. */
private const val WRITTEN_AROUND =
    "WITH recent(id) AS (SELECT row FROM messages_crdt WHERE timestamp >= ?1 AND +dataset = 'transactions' " +
        "AND row NOT IN (SELECT value FROM json_each(?2))), target(id) AS (SELECT value FROM json_each(?3)) " +
        "SELECT id FROM recent WHERE id IN target " +
        "UNION SELECT substr(value, 3) FROM messages_crdt WHERE dataset = 'transactions' AND column IN ($LINKS) " +
        "AND row IN recent AND substr(value, 1, 2) = 'S:' AND substr(value, 3) IN target " +
        "UNION SELECT transferred_id FROM transactions WHERE id IN recent AND transferred_id IN target " +
        "UNION SELECT parent_id FROM transactions WHERE id IN recent AND parent_id IN target"

/** Longer than any edit takes to write its steps; when in doubt the two belong together. */
private const val SAME_EDIT_MILLIS = 86_400_000L
