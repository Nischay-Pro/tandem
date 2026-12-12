package app.tandemforactual.data.planning

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** How large a kept receipt photo is: smaller photos save space, larger ones keep fine print sharper. */
enum class ReceiptPhotoQuality {
    SMALL,
    STANDARD,
    HIGH,
}

/**
 * A budget's receipt photo settings. Photos aren't kept until [keep] is on; [keepMonths] 0 keeps them until removed,
 * and [limitMegabytes] 0 sets no storage limit.
 */
data class ReceiptPhotoSettings(
    val keep: Boolean = false,
    val quality: ReceiptPhotoQuality = ReceiptPhotoQuality.STANDARD,
    val colour: Boolean = false,
    val keepMonths: Int = 12,
    val limitMegabytes: Int = 250,
    val includeInBackups: Boolean = true,
) {
    fun toJson(): JsonObject =
        JsonObject(
            mapOf(
                "keep" to JsonPrimitive(keep),
                "quality" to JsonPrimitive(quality.name),
                "colour" to JsonPrimitive(colour),
                "keepMonths" to JsonPrimitive(keepMonths),
                "limitMegabytes" to JsonPrimitive(limitMegabytes),
                "includeInBackups" to JsonPrimitive(includeInBackups),
            ),
        )

    companion object {
        fun fromJson(body: JsonObject): ReceiptPhotoSettings {
            val defaults = ReceiptPhotoSettings()

            fun flag(name: String) = (body[name] as? JsonPrimitive)?.booleanOrNull

            fun count(name: String) = (body[name] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 }
            return ReceiptPhotoSettings(
                keep = flag("keep") ?: defaults.keep,
                quality = ReceiptPhotoQuality.entries.firstOrNull { it.name == body.text("quality") } ?: defaults.quality,
                colour = flag("colour") ?: defaults.colour,
                keepMonths = count("keepMonths") ?: defaults.keepMonths,
                limitMegabytes = count("limitMegabytes") ?: defaults.limitMegabytes,
                includeInBackups = flag("includeInBackups") ?: defaults.includeInBackups,
            )
        }
    }
}

/** How many receipt photos a budget keeps and the bytes they take. */
data class ReceiptPhotoUsage(
    val count: Int,
    val bytes: Long,
)

/**
 * Receipt photos kept with transactions as sealed planning records, so they stay on the device, in Tandem's backups and in
 * extension sync, and never reach Actual. A photo is split into parts small enough for one sync record each; the parts
 * carry the photo's version, so a half-received replacement is never shown mixed with the old photo.
 */
@OptIn(ExperimentalEncodingApi::class)
class ReceiptPhotos(
    private val store: PlanningStore,
    private val now: () -> Long,
    private val newVersion: () -> String = { Random.nextLong().toULong().toString(16) },
) {
    private class Photo(
        val key: String,
        val version: String,
        val parts: Int,
        val size: Int,
        val addedAt: Long,
    )

    /** The budget's receipt photo settings; photos aren't kept until they're turned on. */
    fun settings(): Flow<ReceiptPhotoSettings> =
        store.observe(SETTINGS_TYPE).map { list ->
            list.firstOrNull()?.second?.let(ReceiptPhotoSettings::fromJson) ?: ReceiptPhotoSettings()
        }

    suspend fun save(settings: ReceiptPhotoSettings) = store.put(SETTINGS_ID, SETTINGS_TYPE, settings.toJson())

    /** How many photos are kept and their total size. */
    fun usage(): Flow<ReceiptPhotoUsage> =
        store.observe(TYPE).map { list ->
            val photos = list.mapNotNull { (key, body) -> body.toPhoto(key) }
            ReceiptPhotoUsage(photos.size, photos.sumOf { it.size.toLong() })
        }

    /** The version of each transaction's photo by its key, which changes whenever the photo is replaced. */
    fun attached(): Flow<Map<String, String>> =
        store.observe(TYPE).map { list -> list.mapNotNull { (key, body) -> body.toPhoto(key)?.let { key to it.version } }.toMap() }

    /** The first of [keys] that has a photo, so a transaction is found by its Actual id or the Tandem id it was added with. */
    suspend fun keyFor(keys: List<String>): String? {
        val attached = attached().first()
        return keys.firstOrNull { it in attached }
    }

    /** The photo kept for [key], or null when there is none or not all of it has arrived yet. */
    suspend fun load(key: String): ByteArray? {
        val photo = photo(key) ?: return null
        val bytes =
            (0 until photo.parts).map { index ->
                val part = store.find(partId(photo, index))?.get(DATA) as? JsonPrimitive ?: return null
                runCatching { Base64.decode(part.content) }.getOrNull() ?: return null
            }
        return bytes.fold(ByteArray(0)) { all, part -> all + part }.takeIf { it.size == photo.size }
    }

    /** Keeps [jpeg] for [key], replacing any photo it had. The parts go first, so the photo only shows once all of it is saved. */
    suspend fun save(
        key: String,
        jpeg: ByteArray,
    ) = write(key, jpeg, now())

    private suspend fun write(
        key: String,
        jpeg: ByteArray,
        addedAt: Long,
    ) {
        require(jpeg.size in 1..MAX_PHOTO_BYTES) { "A receipt photo must be 1 to $MAX_PHOTO_BYTES bytes." }
        val previous = photo(key)
        val photo = Photo(key, newVersion(), (jpeg.size + PART_BYTES - 1) / PART_BYTES, jpeg.size, addedAt)
        for (index in 0 until photo.parts) {
            val part = jpeg.copyOfRange(index * PART_BYTES, minOf(jpeg.size, (index + 1) * PART_BYTES))
            store.put(partId(photo, index), PART_TYPE, JsonObject(mapOf(DATA to JsonPrimitive(Base64.encode(part)))))
        }
        store.put(key, TYPE, photo.toJson())
        previous?.let { deleteParts(it) }
    }

    /**
     * Moves photos kept under a Tandem id to the Actual id its transaction got once it reached Actual, keeping when each
     * was added, so lists and searches find them by the transaction's id. [actualIds] maps Tandem ids to Actual ids.
     * Returns how many were moved.
     */
    suspend fun adoptActualIds(actualIds: suspend (Set<String>) -> Map<String, String>): Int {
        val waiting = photos().filter { it.key.startsWith(TANDEM_ID_PREFIX) }
        if (waiting.isEmpty()) return 0
        val ids = actualIds(waiting.mapTo(mutableSetOf()) { it.key })
        var moved = 0
        for (photo in waiting) {
            val to = ids[photo.key] ?: continue
            val jpeg = load(photo.key) ?: continue
            if (photo(to) == null) write(to, jpeg, photo.addedAt)
            delete(photo.key)
            moved++
        }
        return moved
    }

    suspend fun delete(key: String) {
        val photo = photo(key) ?: return
        store.delete(key, TYPE)
        deleteParts(photo)
    }

    /**
     * Removes photos whose transaction is gone, as [knownKeys] reports. A photo added with a Tandem id gets [graceMillis]
     * first, since another device may share it before its transaction reaches Actual. Returns how many were removed.
     */
    suspend fun removeOrphans(
        graceMillis: Long,
        knownKeys: suspend (Set<String>) -> Set<String>,
    ): Int {
        val photos = photos()
        if (photos.isEmpty()) return 0
        val known = knownKeys(photos.mapTo(mutableSetOf()) { it.key })
        val gone =
            photos.filter { photo ->
                photo.key !in known && (!photo.key.startsWith(TANDEM_ID_PREFIX) || now() - photo.addedAt >= graceMillis)
            }
        gone.forEach { delete(it.key) }
        return gone.size
    }

    /** Removes photos added before [cutoffEpochMs]; their transactions stay as they are. Returns how many were removed. */
    suspend fun removeAddedBefore(cutoffEpochMs: Long): Int {
        val old = photos().filter { it.addedAt < cutoffEpochMs }
        old.forEach { delete(it.key) }
        return old.size
    }

    /** Removes the oldest photos until the rest fit in [limitBytes]; their transactions stay. Returns how many were removed. */
    suspend fun removeOldestBeyond(limitBytes: Long): Int {
        val photos = photos().sortedWith(compareBy({ it.addedAt }, { it.key }))
        var total = photos.sumOf { it.size.toLong() }
        val removed = photos.takeWhile { photo -> (total > limitBytes).also { if (it) total -= photo.size } }
        removed.forEach { delete(it.key) }
        return removed.size
    }

    /** Removes every photo; their transactions stay as they are. Returns how many were removed. */
    suspend fun deleteAll(): Int {
        val all = photos()
        all.forEach { delete(it.key) }
        return all.size
    }

    private suspend fun photos(): List<Photo> = store.observe(TYPE).first().mapNotNull { (key, body) -> body.toPhoto(key) }

    private suspend fun photo(key: String): Photo? = store.find(key)?.toPhoto(key)

    private suspend fun deleteParts(photo: Photo) {
        for (index in 0 until photo.parts) store.delete(partId(photo, index), PART_TYPE)
    }

    private fun partId(
        photo: Photo,
        index: Int,
    ) = "${photo.key}.${photo.version}.$index"

    private fun Photo.toJson() =
        JsonObject(
            mapOf(
                VERSION to JsonPrimitive(version),
                PARTS to JsonPrimitive(parts),
                SIZE to JsonPrimitive(size),
                ADDED_AT to JsonPrimitive(addedAt),
            ),
        )

    private fun JsonObject.toPhoto(key: String): Photo? {
        val version = (get(VERSION) as? JsonPrimitive)?.contentOrNull ?: return null
        val parts = (get(PARTS) as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..MAX_PARTS } ?: return null
        val size = (get(SIZE) as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..minOf(parts * PART_BYTES, MAX_PHOTO_BYTES) } ?: return null
        val addedAt = (get(ADDED_AT) as? JsonPrimitive)?.longOrNull ?: return null
        return Photo(key, version, parts, size, addedAt)
    }

    companion object {
        const val TYPE = "planning.receipt"
        const val PART_TYPE = "planning.receipt_part"
        const val SETTINGS_TYPE = "planning.receipt_settings"
        private const val SETTINGS_ID = "receipt-settings"

        /** The largest photo kept, which bounds what each receipt adds to backups and extension sync. */
        const val MAX_PHOTO_BYTES = 400 * 1024

        /** Sealed, encoded and sent as text, a part this size stays under extension sync's limit for one record. */
        const val PART_BYTES = 32 * 1024
        private const val MAX_PARTS = (MAX_PHOTO_BYTES + PART_BYTES - 1) / PART_BYTES
        private const val TANDEM_ID_PREFIX = "tandem:"
        private const val DATA = "data"
        private const val VERSION = "version"
        private const val PARTS = "parts"
        private const val SIZE = "size"
        private const val ADDED_AT = "addedAt"

        /** [records] for a backup, without receipt photos when the budget's settings leave them out. */
        fun forBackup(records: List<Triple<String, String, JsonObject>>): List<Triple<String, String, JsonObject>> {
            val settings = records.firstOrNull { it.second == SETTINGS_TYPE }?.let { ReceiptPhotoSettings.fromJson(it.third) }
            if (settings?.includeInBackups != false) return records
            return records.filterNot { it.second == TYPE || it.second == PART_TYPE }
        }
    }
}
