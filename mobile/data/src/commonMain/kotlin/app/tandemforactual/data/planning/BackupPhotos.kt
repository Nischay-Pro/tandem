package app.tandemforactual.data.planning

import app.tandemforactual.data.json.intOrNull
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A receipt photo for a backup: the record [id] it belongs to, and [load] to read it when its turn comes. */
class BackupPhoto(
    val id: String,
    val size: Int,
    val addedAt: Long,
    val load: suspend () -> ByteArray?,
) {
    internal val entry: String get() = BudgetBackupFile.PHOTO_FOLDER + id
}

/** A backup file's [bytes], the records whose photos are in it and how many photos it had no room for. */
class BuiltBackup(
    val bytes: ByteArray,
    val photosIncluded: List<String>,
    val photosLeftOut: Int,
)

/** The kept photos of [records], which [PlanningStore.backupRecords] gave, newest first as a backup takes them. */
fun PlanningStore.backupPhotos(records: List<Triple<String, String, JsonObject>>): List<BackupPhoto> {
    val photos = ReceiptPhotos(this, now = { 0L })
    return records.filter { it.second == ReceiptPhotos.TYPE }.mapNotNull { (id, _, body) ->
        val size = (body["size"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
        val addedAt = (body["addedAt"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        BackupPhoto(id, size, addedAt) { photos.load(id) }
    }
}

/** How many of the photos these records name are neither in the backup as a file nor as parts. */
internal fun missingPhotos(
    records: List<Triple<String, String, JsonObject>>,
    entries: Set<String>,
): List<String> {
    val parts = records.filter { it.second == ReceiptPhotos.PART_TYPE }.mapTo(HashSet()) { it.first.substringBeforeLast('.') }
    return records.mapNotNull { (id, type, body) ->
        val version = (body["version"] as? JsonPrimitive)?.contentOrNull
        id.takeIf { type == ReceiptPhotos.TYPE && id !in entries && "$id.$version" !in parts }
    }
}

/** The bytes of the unpacked photo at [path], or null when it can't be read whole. */
internal fun restoredPhoto(path: String): ByteArray? =
    try {
        SystemFileSystem.source(Path(path)).buffered().use { it.readByteArray() }
    } catch (_: IOException) {
        null
    }
