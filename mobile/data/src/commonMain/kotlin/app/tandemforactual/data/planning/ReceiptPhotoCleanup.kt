package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.isTandemId
import kotlinx.coroutines.flow.first

/** The first of [keys] that has a photo, so a transaction is found by its Actual id or the Tandem id it was added with. */
suspend fun ReceiptPhotos.keyFor(keys: List<String>): String? {
    val attached = attached().first()
    return keys.firstOrNull { it in attached }
}

/**
 * Moves photos kept under an id from an earlier version of Tandem to their transaction's own id, keeping when each
 * was added, so lists and searches find them by the transaction's id. [actualIds] maps Tandem ids to Actual ids.
 * Returns how many were moved.
 */
suspend fun ReceiptPhotos.adoptActualIds(actualIds: suspend (Set<String>) -> Map<String, String>): Int {
    val waiting = photos().filter { isTandemId(it.key) }
    if (waiting.isEmpty()) return 0
    val ids = actualIds(waiting.mapTo(mutableSetOf()) { it.key })
    var moved = 0
    for (photo in waiting) {
        val to = ids[photo.key]
        val jpeg = to?.let { load(photo.key) }
        if (to != null && jpeg != null) {
            if (photo(to) == null) write(to, jpeg, photo.addedAt)
            delete(photo.key)
            moved++
        }
    }
    return moved
}

/** What a pass over orphaned photos did: how many it [removed], and what to pass as first seen to the next one. */
class ReceiptPhotoOrphans(
    val removed: Int,
    val firstSeen: Map<String, Long>,
)

/**
 * Removes photos whose transaction [deletedKeys] has reported deleted for [graceMillis], so a deleted entry brought back
 * later, from Change history for one, finds its photo. A transaction this device merely doesn't hold, as in a budget
 * copy that is behind or freshly downloaded, is left alone. The time counts from [firstSeen], this device's own, never
 * from what another device noted with its clock.
 */
suspend fun ReceiptPhotos.removeOrphans(
    graceMillis: Long,
    firstSeen: Map<String, Long>,
    knownKeys: suspend (Set<String>) -> Set<String>,
    deletedKeys: suspend (Set<String>) -> Set<String>,
): ReceiptPhotoOrphans {
    val photos = photos()
    if (photos.isEmpty()) return ReceiptPhotoOrphans(0, emptyMap())
    val keys = photos.mapTo(mutableSetOf()) { it.key }
    val known = knownKeys(keys)
    val deleted = deletedKeys(keys) - known
    photos.filter { it.key in known && it.orphanedAt != null }.forEach { markOrphaned(it, null) }
    val gone = photos.filter { it.key in deleted }
    val seen = gone.associate { it.key to (firstSeen[it.key] ?: now()) }
    val (expired, waiting) = gone.partition { now() - seen.getValue(it.key) >= graceMillis }
    expired.forEach { delete(it.key) }
    // Earlier versions still go by this mark.
    waiting.filter { it.orphanedAt == null }.forEach { markOrphaned(it, now()) }
    return ReceiptPhotoOrphans(expired.size, seen - expired.map { it.key }.toSet())
}

/** More photos than this in one pass, or more than a quarter of them, may be a wrong clock or setting. */
private const val MOST_UNASKED = 20
private const val QUARTER = 4

/** The photos older than the settings keep, [byAge], and the oldest that don't fit in their limit, [bySize]. */
data class ReceiptPhotosDue(
    val byAge: Set<String>,
    val bySize: Set<String>,
    val firstAddedAt: Long,
    val lastAddedAt: Long,
    private val kept: Int,
) {
    val keys: Set<String> get() = byAge + bySize

    /** Too many to remove without asking, even once removal is allowed. */
    val unusuallyMany: Boolean get() = keys.size > MOST_UNASKED || keys.size * QUARTER > kept
}

/**
 * The photos added before [addedBefore], then the oldest of the rest beyond [limitBytes]; null for either sets no bound.
 * Nothing is removed. Returns null when no photo is due.
 */
suspend fun ReceiptPhotos.due(
    addedBefore: Long?,
    limitBytes: Long?,
): ReceiptPhotosDue? {
    val photos = photos().sortedWith(compareBy({ it.addedAt }, { it.key }))
    val (old, rest) = photos.partition { addedBefore != null && it.addedAt < addedBefore }
    var total = rest.sumOf { it.size.toLong() }
    val over = rest.takeWhile { photo -> limitBytes != null && (total > limitBytes).also { if (it) total -= photo.size } }
    val due = old + over
    if (due.isEmpty()) return null
    return ReceiptPhotosDue(
        old.mapTo(mutableSetOf()) { it.key },
        over.mapTo(mutableSetOf()) { it.key },
        due.minOf { it.addedAt },
        due.maxOf { it.addedAt },
        photos.size,
    )
}

/** Removes every photo; their transactions stay as they are. Returns how many were removed. */
suspend fun ReceiptPhotos.deleteAll(): Int {
    val all = photos()
    all.forEach { delete(it.key) }
    return all.size
}
