package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.ChangeSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** How much of a change Tandem has taken back. */
enum class Undone { WHOLE, PARTLY }

/**
 * One undo made in Tandem, on any device: the change it took back, and the log timestamps its own writes lie between,
 * after [after] up to [upTo]. It holds identifiers only. [extension] when both are extension changes, not budget ones.
 */
data class UndoneChange(
    val change: String,
    val after: String,
    val upTo: String,
    val partly: Boolean,
    val extension: Boolean,
) {
    val id: String get() = "undone:$upTo"

    /**
     * Whether [set] is the change this undo took back. Matched by moment and device, which stay the same where a device
     * lists only some of a change's messages.
     */
    fun took(set: ChangeSet): Boolean = set.extension == extension && ActualTimestamp.parse(change)?.moment() == set.millis to set.node

    /** Whether [set] is what this undo wrote. */
    fun wrote(set: ChangeSet): Boolean = set.extension == extension && covers(set.id)

    fun toJson(): JsonObject =
        jsonOf(
            "change" to JsonPrimitive(change),
            "after" to JsonPrimitive(after),
            "upTo" to JsonPrimitive(upTo),
            "partly" to JsonPrimitive(partly),
            "extension" to JsonPrimitive(extension),
        )

    private fun covers(stamp: String): Boolean =
        stamp > after && stamp <= upTo && ActualTimestamp.parse(stamp)?.node == ActualTimestamp.parse(upTo)?.node

    /** What this undo still has undone, given that [all] may hold undos of it. */
    private fun effect(all: List<UndoneChange>): Undone? {
        // Only a later undo can take back an earlier one.
        val counters =
            all
                .filter { it.extension == extension && it.upTo > upTo && covers(it.change) }
                .mapNotNull { it.effect(all) }
        return when {
            Undone.WHOLE in counters -> null
            counters.isNotEmpty() || partly -> Undone.PARTLY
            else -> Undone.WHOLE
        }
    }

    companion object {
        const val TYPE = "planning.undone_change"

        fun fromJson(body: JsonObject): UndoneChange? {
            fun stamp(name: String) = body.text(name)?.takeIf { ActualTimestamp.parse(it) != null }
            val stamps = listOfNotNull(stamp("change"), stamp("after"), stamp("upTo"))
            return stamps.takeIf { it.size == STAMPS }?.let { (change, after, upTo) ->
                UndoneChange(change, after, upTo, body.text("partly") == "true", body.text("extension") == "true")
            }
        }

        /** How [set] shows: undone when any undo of it, from any device, still stands. */
        fun stateOf(
            all: List<UndoneChange>,
            set: ChangeSet,
        ): Undone? {
            val standing = all.filter { it.took(set) }.mapNotNull { it.effect(all) }
            return if (Undone.WHOLE in standing) Undone.WHOLE else standing.firstOrNull()
        }
    }
}

private const val STAMPS = 3

private fun ActualTimestamp.moment() = millis to node

/** More undos than this of one kind push the change they took back out of the history, so their marks can go. */
internal const val KEPT_UNDO_MARKS = 100

/** The undos made in Tandem that this device knows of, oldest first. */
fun PlanningStore.undoneChanges(): Flow<List<UndoneChange>> =
    observe(UndoneChange.TYPE).map { list -> list.mapNotNull { (_, body) -> UndoneChange.fromJson(body) }.sortedBy { it.upTo } }

suspend fun PlanningStore.save(mark: UndoneChange) {
    put(mark.id, UndoneChange.TYPE, mark.toJson())
    undoneChanges()
        .first()
        .filter { it.extension == mark.extension }
        .dropLast(KEPT_UNDO_MARKS)
        .forEach { delete(it.id, UndoneChange.TYPE) }
}
