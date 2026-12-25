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

/**
 * Removes photos whose transaction has been gone for [graceMillis], as [knownKeys] reports. The first pass that misses a
 * transaction only notes when, so a deleted entry brought back later, from Change history for one, finds its photo, and
 * so does a photo another device shares before its transaction reaches Actual. Returns how many were removed.
 */
suspend fun ReceiptPhotos.removeOrphans(
    graceMillis: Long,
    knownKeys: suspend (Set<String>) -> Set<String>,
): Int {
    val photos = photos()
    if (photos.isEmpty()) return 0
    val known = knownKeys(photos.mapTo(mutableSetOf()) { it.key })
    val (present, missing) = photos.partition { it.key in known }
    present.filter { it.orphanedAt != null }.forEach { markOrphaned(it, null) }
    missing.filter { it.orphanedAt == null }.forEach { markOrphaned(it, now()) }
    val gone = missing.filter { photo -> photo.orphanedAt?.let { now() - it >= graceMillis } == true }
    gone.forEach { delete(it.key) }
    return gone.size
}

/** Removes photos added before [cutoffEpochMs]; their transactions stay as they are. Returns how many were removed. */
suspend fun ReceiptPhotos.removeAddedBefore(cutoffEpochMs: Long): Int {
    val old = photos().filter { it.addedAt < cutoffEpochMs }
    old.forEach { delete(it.key) }
    return old.size
}

/** Removes the oldest photos until the rest fit in [limitBytes]; their transactions stay. Returns how many were removed. */
suspend fun ReceiptPhotos.removeOldestBeyond(limitBytes: Long): Int {
    val photos = photos().sortedWith(compareBy({ it.addedAt }, { it.key }))
    var total = photos.sumOf { it.size.toLong() }
    val removed = photos.takeWhile { photo -> (total > limitBytes).also { if (it) total -= photo.size } }
    removed.forEach { delete(it.key) }
    return removed.size
}

/** Removes every photo; their transactions stay as they are. Returns how many were removed. */
suspend fun ReceiptPhotos.deleteAll(): Int {
    val all = photos()
    all.forEach { delete(it.key) }
    return all.size
}
