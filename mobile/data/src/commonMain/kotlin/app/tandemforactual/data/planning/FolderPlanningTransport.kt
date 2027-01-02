package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.inbox.toHex
import app.tandemforactual.data.json.long
import kotlin.io.encoding.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A folder every device can reach, such as one on a WebDAV server or in iCloud Drive, holding plain files. */
interface PlanningFolder {
    /** The names of the files directly inside the folder. */
    suspend fun list(): List<String>

    /** A file's bytes, or null when it is gone. */
    suspend fun read(name: String): ByteArray?

    suspend fun write(
        name: String,
        bytes: ByteArray,
    )

    /** Removes a file; one that is already gone is fine. */
    suspend fun delete(name: String)
}

/** Where this device keeps what it knows about one planning folder, such as which files it has read. */
interface PlanningFolderMemory {
    suspend fun load(): String?

    suspend fun save(state: String)
}

/**
 * Planning sync through a shared folder instead of the extension service, carrying the same sealed messages. Each device
 * only ever writes its own files, so dumb storage never sees two devices write the same one: numbered batches of
 * messages, and now and then a snapshot that replaces its older ones. Every file is sealed again as a whole, bound to
 * its name, so the folder holds nothing readable and a renamed or cut-off file is refused. The folder index this device
 * keeps, each cell's newest timestamp, gives the Merkle hash the service would, so lost files are sent again.
 */
class FolderPlanningTransport(
    folder: PlanningFolder,
    budgetId: String,
    private val planningKey: () -> ByteArray,
    private val memory: PlanningFolderMemory,
) : PlanningTransport {
    private val files = FolderFiles(folder, budgetId)

    override suspend fun key(): WrappedPlanningKey? = files.readKey()

    /** Swaps the key file when it still holds [expectedKeyId]; reading it back tells whether another device's write won. */
    override suspend fun putKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): Boolean {
        if (this.key()?.keyId != expectedKeyId) return false
        files.writeKey(key)
        return this.key()?.keyId == key.keyId
    }

    /** Swaps the key file like [putKey], then deletes every device's files sealed under any other key. */
    override suspend fun resetKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): PlanningStartOverRefused? {
        val current = key()?.keyId
        if (current != expectedKeyId) return PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, current)
        files.writeKey(key)
        val written = key()?.keyId
        if (written != key.keyId) return PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, written)
        files.dropFilesNotUnder(key.keyId)
        return null
    }

    override suspend fun dropOtherKeys() {
        key()?.let { files.dropFilesNotUnder(it.keyId) }
    }

    /**
     * Reads every file other devices added since this device's last read, or the whole folder after a restart or when
     * this device's own newest file went missing. A file that can't be read yet, or that arrives after a higher-numbered
     * one, is read once it can be.
     */
    override suspend fun messages(after: Long): PlanningMessagePage =
        folderLock.withLock {
            val key = planningKey()
            val cipher = PlanningCipher(key)
            val saved = state(key)
            val listed = files.list()
            listed.filter { it.device == saved.device && it.keyTag != saved.keyTag }.forEach { files.delete(it) }
            val current = listed.filter { it.keyTag == saved.keyTag }
            val own = current.filter { it.device == saved.device }
            val lost = saved.written > 0 && own.none { it.seq == saved.written }
            val fresh = after != saved.cursor || lost
            val applied = if (fresh) mutableMapOf<String, Set<Long>>() else saved.applied.toMutableMap()
            val cells = if (fresh) mutableMapOf<String, String>() else saved.cells.toMutableMap()
            val messages = mutableListOf<SealedPlanningMessage>()
            for ((device, deviceFiles) in current.groupBy { it.device }) {
                if (fresh || device != saved.device) {
                    applied[device] = readDevice(cipher, deviceFiles, applied[device].orEmpty(), messages)
                }
            }
            messages.forEach { cells.keepNewest(it) }
            val cursor = after + 1
            val state = saved.copy(written = if (lost) 0 else saved.written, cursor = cursor, applied = applied, cells = cells)
            save(compact(cipher, state, own))
            val hash = MerkleTrie().insertAll(cells.values.mapNotNull(ActualTimestamp::parse)).hash
            PlanningMessagePage(messages, cursor, hasMore = false, hash = hash)
        }

    /** Writes [messages] as this device's next batch; its number is saved first, so a batch cut short is never reused. */
    override suspend fun send(messages: List<SealedPlanningMessage>) =
        folderLock.withLock {
            val key = planningKey()
            val cipher = PlanningCipher(key)
            val saved = state(key)
            val seq = saved.seq + 1
            save(saved.copy(seq = seq))
            files.write(cipher, FolderFile(saved.keyTag, saved.device, seq, snapshot = false), messages)
            val cells = saved.cells.toMutableMap()
            messages.forEach { cells.keepNewest(it) }
            save(saved.copy(seq = seq, written = seq, cells = cells))
        }

    /**
     * Reads the files of one device not applied yet, snapshots first, and returns the numbers of the listed ones applied
     * by now. A highest number alone would pass over a file the folder delivers late.
     */
    private suspend fun readDevice(
        cipher: PlanningCipher,
        deviceFiles: List<FolderFile>,
        applied: Set<Long>,
        into: MutableList<SealedPlanningMessage>,
    ): Set<Long> {
        val done = mutableSetOf<Long>()
        for (file in deviceFiles.sortedWith(compareByDescending<FolderFile> { it.snapshot }.thenBy { it.seq })) {
            if (file.seq !in applied) into += files.open(cipher, file) ?: continue
            done += file.seq
        }
        return done
    }

    /**
     * Once this device has written enough batches past its newest snapshot, folds all its files into one snapshot
     * holding each cell's newest message, then deletes the files it covers. Nothing is deleted unless every one of them
     * could be read. Counting only batches newer than the newest snapshot prevents unbounded snapshot growth if a server
     * refuses deletes.
     */
    private suspend fun compact(
        cipher: PlanningCipher,
        state: FolderState,
        own: List<FolderFile>,
    ): FolderState {
        val newestSnapshot = own.filter { it.snapshot }.maxByOrNull { it.seq }?.seq ?: 0L
        if (own.count { !it.snapshot && it.seq > newestSnapshot } < COMPACT_AFTER) return state
        val newest = linkedMapOf<String, SealedPlanningMessage>()
        for (file in own.filter { it.seq >= newestSnapshot }.sortedBy { it.seq }) {
            for (message in files.open(cipher, file) ?: return state) {
                if ((newest[message.cell]?.timestamp ?: "") < message.timestamp) newest[message.cell] = message
            }
        }
        val seq = state.seq + 1
        save(state.copy(seq = seq))
        files.write(cipher, FolderFile(state.keyTag, state.device, seq, snapshot = true), newest.values.toList())
        val updated = state.copy(seq = seq, written = seq)
        save(updated)
        own.forEach { files.delete(it) }
        return updated
    }

    /** What this device knows about the folder under the current key; a new key starts over, keeping the device and numbers. */
    private suspend fun state(key: ByteArray): FolderState {
        val keyTag = PlanningKeys.keyId(key).take(8)
        val saved = memory.load()?.let { runCatching { decodeState(it) }.getOrNull() } ?: FolderState(ActualMessageStore.makeClientId())
        return if (saved.keyTag == keyTag) saved else FolderState(saved.device, keyTag, saved.seq)
    }

    private suspend fun save(state: FolderState) = memory.save(state.encode())
}

private const val PREFIX = "tandem-planning-"
private const val TAG_KEY = "tandem-planning-folder/v1"
private const val FORMAT: Byte = 1
private const val IV_BYTES = 12
private const val COMPACT_AFTER = 8

private val folderLock = Mutex()

private data class FolderFile(
    val keyTag: String,
    val device: String,
    val seq: Long,
    val snapshot: Boolean,
)

/**
 * This device's place in one folder: its own id and newest file number, the read [cursor] it handed out, which of each
 * device's files it has applied, and each cell's newest timestamp there.
 */
private data class FolderState(
    val device: String,
    val keyTag: String = "",
    val seq: Long = 0,
    val written: Long = 0,
    val cursor: Long = -1,
    val applied: Map<String, Set<Long>> = emptyMap(),
    val cells: Map<String, String> = emptyMap(),
) {
    fun encode(): String =
        buildJsonObject {
            put("device", device)
            put("keyTag", keyTag)
            put("seq", seq)
            put("written", written)
            put("cursor", cursor)
            // Earlier versions need "read", and start over as a new device without it.
            put("read", JsonObject(emptyMap()))
            put("applied", JsonObject(applied.mapValues { entry -> JsonArray(entry.value.map { JsonPrimitive(it) }) }))
            put("cells", JsonObject(cells.mapValues { JsonPrimitive(it.value) }))
        }.toString()
}

private fun decodeState(text: String): FolderState {
    val body = Json.parseToJsonElement(text).jsonObject
    return FolderState(
        body.getValue("device").jsonPrimitive.content,
        body.getValue("keyTag").jsonPrimitive.content,
        body.getValue("seq").jsonPrimitive.long,
        body.getValue("written").jsonPrimitive.long,
        body.getValue("cursor").jsonPrimitive.long,
        // State from an earlier version has none, so the listed files are read once more.
        body["applied"]
            ?.jsonObject
            ?.mapValues { entry ->
                entry.value.jsonArray
                    .map { it.jsonPrimitive.long }
                    .toSet()
            }.orEmpty(),
        body.getValue("cells").jsonObject.mapValues { it.value.jsonPrimitive.content },
    )
}

private class FolderFiles(
    private val folder: PlanningFolder,
    private val budgetId: String,
) {
    private val budgetTag = PlanningKeys.hmac(TAG_KEY.encodeToByteArray(), budgetId.encodeToByteArray()).copyOf(8).toHex()
    private val keyName = "$PREFIX$budgetTag.key"
    private val pattern = Regex("${Regex.escape("$PREFIX$budgetTag-")}([0-9a-f]{8})-([0-9a-f]{16})-(\\d{10})\\.(batch|snapshot)")

    suspend fun readKey(): WrappedPlanningKey? {
        val raw = folder.read(keyName) ?: return null
        return runCatching {
            val body = Json.parseToJsonElement(raw.decodeToString()).jsonObject
            WrappedPlanningKey(body.text("keyId"), body.bytes("wrappedKey"), body.bytes("wrapSalt"), body.bytes("keyCheck"))
        }.getOrElse { throw PlanningFileNotReadyException(keyName) }
    }

    suspend fun writeKey(key: WrappedPlanningKey) {
        val body =
            buildJsonObject {
                put("keyId", key.keyId)
                put("wrappedKey", Base64.encode(key.wrappedKey))
                put("wrapSalt", Base64.encode(key.wrapSalt))
                put("keyCheck", Base64.encode(key.keyCheck))
            }
        folder.write(keyName, body.toString().encodeToByteArray())
    }

    suspend fun dropFilesNotUnder(keyId: String) {
        val keyTag = keyId.take(8)
        list().filter { it.keyTag != keyTag }.forEach { delete(it) }
    }

    suspend fun list(): List<FolderFile> = folder.list().mapNotNull(::parse)

    suspend fun delete(file: FolderFile) = folder.delete(file.name)

    suspend fun write(
        cipher: PlanningCipher,
        file: FolderFile,
        messages: List<SealedPlanningMessage>,
    ) {
        val plaintext =
            JsonArray(
                messages.map {
                    buildJsonObject {
                        put("t", it.timestamp)
                        put("c", it.cell)
                        put("i", Base64.encode(it.iv))
                        put("x", Base64.encode(it.ciphertext))
                    }
                },
            ).toString().encodeToByteArray()
        val (iv, sealed) = cipher.seal(plaintext, identity(file.name))
        folder.write(file.name, byteArrayOf(FORMAT) + iv + sealed)
    }

    suspend fun open(
        cipher: PlanningCipher,
        file: FolderFile,
    ): List<SealedPlanningMessage>? {
        val bytes =
            try {
                folder.read(file.name)
            } catch (_: PlanningFileNotReadyException) {
                null
            } ?: return null
        return runCatching {
            require(bytes[0] == FORMAT)
            val iv = bytes.copyOfRange(1, 1 + IV_BYTES)
            val plaintext = cipher.open(iv, bytes.copyOfRange(1 + IV_BYTES, bytes.size), identity(file.name))
            Json.parseToJsonElement(plaintext.decodeToString()).jsonArray.map {
                val message = it.jsonObject
                SealedPlanningMessage(message.text("t"), message.text("c"), message.bytes("i"), message.bytes("x"))
            }
        }.getOrNull()
    }

    private fun identity(name: String) = "tandem-planning-file/v1|$budgetId|$name"

    private fun parse(name: String): FolderFile? =
        pattern.matchEntire(name)?.destructured?.let { (budget, key, seq, kind) ->
            FolderFile(budget, key, seq.toLong(), kind == "snapshot")
        }

    private val FolderFile.name: String
        get() = "$PREFIX$budgetTag-$keyTag-$device-${seq.toString().padStart(10, '0')}.${if (snapshot) "snapshot" else "batch"}"

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun JsonObject.bytes(name: String) = Base64.decode(text(name))
}

private fun MutableMap<String, String>.keepNewest(message: SealedPlanningMessage) {
    if ((this[message.cell] ?: "") < message.timestamp) this[message.cell] = message.timestamp
}
