package app.tandemforactual.data.planning

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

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
    ) {
        require(jpeg.isNotEmpty()) { "A receipt photo can't be empty." }
        val previous = photo(key)
        val photo = Photo(key, newVersion(), (jpeg.size + PART_BYTES - 1) / PART_BYTES, jpeg.size, now())
        for (index in 0 until photo.parts) {
            val part = jpeg.copyOfRange(index * PART_BYTES, minOf(jpeg.size, (index + 1) * PART_BYTES))
            store.put(partId(photo, index), PART_TYPE, JsonObject(mapOf(DATA to JsonPrimitive(Base64.encode(part)))))
        }
        store.put(key, TYPE, photo.toJson())
        previous?.let { deleteParts(it) }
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
        val photos = store.observe(TYPE).first().mapNotNull { (key, body) -> body.toPhoto(key) }
        if (photos.isEmpty()) return 0
        val known = knownKeys(photos.mapTo(mutableSetOf()) { it.key })
        val gone =
            photos.filter { photo ->
                photo.key !in known && (!photo.key.startsWith(TANDEM_ID_PREFIX) || now() - photo.addedAt >= graceMillis)
            }
        gone.forEach { delete(it.key) }
        return gone.size
    }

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
        val size = (get(SIZE) as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..parts * PART_BYTES } ?: return null
        return Photo(key, version, parts, size, (get(ADDED_AT) as? JsonPrimitive)?.longOrNull ?: 0)
    }

    companion object {
        const val TYPE = "planning.receipt"
        const val PART_TYPE = "planning.receipt_part"

        /** Sealed, encoded and sent as text, a part this size stays under extension sync's limit for one record. */
        const val PART_BYTES = 32 * 1024
        private const val MAX_PARTS = 64
        private const val TANDEM_ID_PREFIX = "tandem:"
        private const val DATA = "data"
        private const val VERSION = "version"
        private const val PARTS = "parts"
        private const val SIZE = "size"
        private const val ADDED_AT = "addedAt"
    }
}
