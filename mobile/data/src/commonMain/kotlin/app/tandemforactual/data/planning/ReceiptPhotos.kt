package app.tandemforactual.data.planning

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.data.json.longOrNull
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
    internal val store: PlanningStore,
    internal val now: () -> Long,
    private val newVersion: () -> String = { Random.nextLong().toULong().toString(HEX_RADIX) },
) {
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

    /** The photo kept for [key], or null when there is none or not all of it has arrived yet. */
    suspend fun load(key: String): ByteArray? {
        val photo = photo(key) ?: return null
        val bytes =
            (0 until photo.parts).map { index ->
                val part = store.find(photo.partId(index))?.get(DATA) as? JsonPrimitive ?: return null
                runCatching { Base64.decode(part.content) }.getOrNull() ?: return null
            }
        return bytes.fold(ByteArray(0)) { all, part -> all + part }.takeIf { it.size == photo.size }
    }

    /** Keeps [jpeg] for [key], replacing any photo it had. The parts go first, so the photo only shows once all of it is saved. */
    suspend fun save(
        key: String,
        jpeg: ByteArray,
    ) = write(key, jpeg, now())

    internal suspend fun write(
        key: String,
        jpeg: ByteArray,
        addedAt: Long,
    ) {
        require(jpeg.size in 1..MAX_PHOTO_BYTES) { "A receipt photo must be 1 to $MAX_PHOTO_BYTES bytes." }
        val previous = photo(key)
        val photo = KeptPhoto(key, newVersion(), (jpeg.size + PART_BYTES - 1) / PART_BYTES, jpeg.size, addedAt)
        for (index in 0 until photo.parts) store.put(photo.partId(index), PART_TYPE, partBody(jpeg, index))
        store.put(key, TYPE, photo.toJson())
        previous?.let { deleteParts(it) }
    }

    suspend fun delete(key: String) {
        val photo = photo(key) ?: return
        store.delete(key, TYPE)
        deleteParts(photo)
    }

    internal suspend fun photos(): List<KeptPhoto> = store.observe(TYPE).first().mapNotNull { (key, body) -> body.toPhoto(key) }

    internal suspend fun photo(key: String): KeptPhoto? = store.find(key)?.toPhoto(key)

    private suspend fun deleteParts(photo: KeptPhoto) {
        for (index in 0 until photo.parts) store.delete(photo.partId(index), PART_TYPE)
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
        private const val HEX_RADIX = 16

        private fun partBody(
            jpeg: ByteArray,
            index: Int,
        ): JsonObject {
            val part = jpeg.copyOfRange(index * PART_BYTES, minOf(jpeg.size, (index + 1) * PART_BYTES))
            return JsonObject(mapOf(DATA to JsonPrimitive(Base64.encode(part))))
        }

        /** The key of the photo that the part [partId] belongs to, as [KeptPhoto.partId] builds it. */
        internal fun keyOfPart(partId: String): String = partId.substringBeforeLast('.').substringBeforeLast('.')

        /** The part records of the photo [body] describes, or none when [jpeg] isn't that photo. */
        internal fun partsOf(
            key: String,
            body: JsonObject,
            jpeg: ByteArray,
        ): List<Pair<String, JsonObject>> {
            val photo = body.toPhoto(key)?.takeIf { it.size == jpeg.size } ?: return emptyList()
            return (0 until photo.parts).map { photo.partId(it) to partBody(jpeg, it) }
        }

        /** [records] for a backup, without receipt photos when the budget's settings leave them out. */
        fun forBackup(records: List<Triple<String, String, JsonObject>>): List<Triple<String, String, JsonObject>> {
            val settings = records.firstOrNull { it.second == SETTINGS_TYPE }?.let { ReceiptPhotoSettings.fromJson(it.third) }
            if (settings?.includeInBackups != false) return records
            return records.filterNot { it.second == TYPE || it.second == PART_TYPE }
        }
    }
}

/** Notes when [photo]'s transaction went missing, or that it is back when [at] is null, so a deleted entry that is undone later finds its photo. */
internal suspend fun ReceiptPhotos.markOrphaned(
    photo: KeptPhoto,
    at: Long?,
) = store.put(photo.key, ReceiptPhotos.TYPE, KeptPhoto(photo.key, photo.version, photo.parts, photo.size, photo.addedAt, at).toJson())

private const val MAX_PARTS = (ReceiptPhotos.MAX_PHOTO_BYTES + ReceiptPhotos.PART_BYTES - 1) / ReceiptPhotos.PART_BYTES
private const val DATA = "data"
private const val VERSION = "version"
private const val PARTS = "parts"
private const val SIZE = "size"
private const val ADDED_AT = "addedAt"
private const val ORPHANED_AT = "orphanedAt"

/** One kept photo: its parts carry [version], so a half-received replacement is never shown mixed with the old photo. */
internal class KeptPhoto(
    val key: String,
    val version: String,
    val parts: Int,
    val size: Int,
    val addedAt: Long,
    val orphanedAt: Long? = null,
) {
    fun partId(index: Int) = "$key.$version.$index"
}

private fun KeptPhoto.toJson() =
    JsonObject(
        mapOf(
            VERSION to JsonPrimitive(version),
            PARTS to JsonPrimitive(parts),
            SIZE to JsonPrimitive(size),
            ADDED_AT to JsonPrimitive(addedAt),
        ) + listOfNotNull(orphanedAt?.let { ORPHANED_AT to JsonPrimitive(it) }),
    )

private fun JsonObject.toPhoto(key: String): KeptPhoto? {
    val version = (get(VERSION) as? JsonPrimitive)?.contentOrNull ?: return null
    val parts = (get(PARTS) as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..MAX_PARTS } ?: return null
    val size =
        (get(SIZE) as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..minOf(parts * ReceiptPhotos.PART_BYTES, ReceiptPhotos.MAX_PHOTO_BYTES) }
            ?: return null
    val addedAt = (get(ADDED_AT) as? JsonPrimitive)?.longOrNull ?: return null
    return KeptPhoto(key, version, parts, size, addedAt, (get(ORPHANED_AT) as? JsonPrimitive)?.longOrNull)
}
