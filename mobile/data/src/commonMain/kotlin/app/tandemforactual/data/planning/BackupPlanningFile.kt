package app.tandemforactual.data.planning

import app.tandemforactual.data.json.intOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class PlanningBackup(
    val records: List<Triple<String, String, JsonObject>>,
    val budgetId: String?,
    val budgetName: String?,
    val createdOn: String?,
    val inputs: JsonObject?,
)

internal fun JsonObject.quotedText(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A planning backup: the JSON of a budget's Tandem extras, plain or sealed with a passphrase. */
internal object BackupPlanningFile {
    private val RECORD_PREFIXES = listOf("planning.", "profile.")

    fun open(
        bytes: ByteArray,
        passphrase: String?,
    ): OpenedBackup {
        val text = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
        return text?.let { openText(it, passphrase) } ?: rejected(BackupFileProblem.NOT_A_BACKUP)
    }

    private fun openText(
        text: String,
        passphrase: String?,
    ): OpenedBackup? {
        if (!PlanningBackupSeal.isSealed(text)) return planningOnly(text)
        if (passphrase.isNullOrEmpty()) return OpenedBackup.NeedsPassphrase
        val opened = PlanningBackupSeal.open(text, passphrase) ?: return OpenedBackup.WrongPassphrase
        return planningOnly(opened) ?: rejected(BackupFileProblem.DAMAGED)
    }

    private fun planningOnly(text: String): OpenedBackup? {
        if (isNewer(text)) return rejected(BackupFileProblem.NEWER_VERSION)
        val planning = read(text) ?: return null
        return OpenedBackup.Contents(
            null,
            null,
            planning.records,
            planning.budgetId,
            planning.budgetName,
            planning.createdOn,
            null,
            planning.inputs,
        )
    }

    /** Whether [text] is a planning backup of a later version, which this one would only half understand. */
    fun isNewer(text: String): Boolean {
        val root = jsonObject(text)?.takeIf { it.quotedText("format") == BackupArchive.PLANNING_FORMAT }
        val version = (root?.get("version") as? JsonPrimitive)?.intOrNull ?: return false
        return version > BackupArchive.PLANNING_VERSION
    }

    fun read(text: String): PlanningBackup? =
        runCatching {
            val root = jsonObject(text)?.takeIf { it.quotedText("format") == BackupArchive.PLANNING_FORMAT } ?: return null
            val records =
                root.getValue("records").jsonArray.map { element ->
                    val record = element.jsonObject
                    Triple(
                        record.getValue("id").jsonPrimitive.content,
                        record.getValue("type").jsonPrimitive.content,
                        record.getValue("body").jsonObject,
                    )
                }
            PlanningBackup(
                records.filter { (_, type, _) -> RECORD_PREFIXES.any(type::startsWith) },
                root.quotedText("budgetId"),
                root.quotedText("budgetName"),
                root.quotedText("createdOn"),
                root[BackupArchive.INPUTS_FIELD] as? JsonObject,
            )
        }.getOrNull()

    fun jsonObject(text: String): JsonObject? = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
}
