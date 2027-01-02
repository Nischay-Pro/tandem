package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.UnlockedWriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** A shared folder in memory, which can list files that are gone and let another device write right after this one. */
internal class MemoryFolder : PlanningFolder {
    val files = linkedMapOf<String, ByteArray>()
    val ghosts = mutableListOf<String>()
    var order: (List<String>) -> List<String> = { it }
    var afterWrite: (String) -> Unit = {}

    override suspend fun list() = order(files.keys.toList() + ghosts)

    override suspend fun read(name: String) = files[name]?.copyOf()

    override suspend fun write(
        name: String,
        bytes: ByteArray,
    ) {
        files[name] = bytes.copyOf()
        afterWrite(name)
    }

    override suspend fun delete(name: String) {
        files.remove(name)
    }

    fun named(suffix: String) = files.keys.filter { it.endsWith(suffix) }.sorted()
}

internal class MemoryFolderState : PlanningFolderMemory {
    var value: String? = null

    override suspend fun load() = value

    override suspend fun save(state: String) {
        value = state
    }
}

/** One device syncing the budget through [folder], with its own database, clock and folder state. */
internal class FolderDevice(
    folder: MemoryFolder,
    var key: ByteArray,
    var time: Long,
) {
    val db = planningDatabase()
    val dao = db.planningRecordDao()
    val memory = MemoryFolderState()
    val store = PlanningStore(dao, "b", { PlanningCipher(key) }, UnlockedWriteLock) { time }
    val sync = PlanningSync(dao, "b", FolderPlanningTransport(folder, "b", { key }, memory)) { time }

    suspend fun sync() = sync.sync(PlanningCipher(key))

    suspend fun goals() = store.savingsGoals().first().sortedBy { it.id }
}

private fun folderDevices(
    count: Int,
    block: suspend (MemoryFolder, List<FolderDevice>) -> Unit,
) = runBlocking {
    val folder = MemoryFolder()
    val key = PlanningCipher.newKey()
    val devices = (1..count).map { FolderDevice(folder, key, it * 1_000L) }
    try {
        block(folder, devices)
    } finally {
        devices.forEach { it.db.closeDatabase() }
    }
}

class FolderPlanningSyncTest {
    @Test
    fun twoDevicesAgreeOnAKeyAndConvergeThroughTheFolder() =
        folderDevices(2) { folder, (phone, tablet) ->
            val secret = ByteArray(32) { 2 }
            assertContentEquals(phone.key, phone.sync.agreeOnKey(phone.key, secret, PlanningKeyWrapping.RECOVERY_KEY))
            assertContentEquals(phone.key, tablet.sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY))
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            tablet.store.save(SavingsGoal("t", "Tablet", 5, "USD"))
            phone.sync()
            tablet.sync()
            phone.sync()

            assertEquals(listOf("g", "t"), phone.goals().map { it.id })
            assertEquals(phone.goals(), tablet.goals())
            assertEquals(PlanningSyncResult(0, 0), phone.sync())
            assertEquals(PlanningSyncResult(0, 0), tablet.sync())
            val contents = folder.files.values.joinToString { it.decodeToString() }
            assertFalse("Holiday" in contents || SavingsGoal.TYPE in contents)
            assertTrue(folder.files.keys.none { "g" in it.split('-').drop(2) || SavingsGoal.TYPE in it })
        }

    @Test
    fun aKeyAnotherDeviceWritesAtTheSameTimeWins() =
        folderDevices(1) { folder, (phone) ->
            val secret = ByteArray(32) { 3 }
            val winner = PlanningCipher.newKey()
            val elsewhere = MemoryFolder()
            val other = FolderPlanningTransport(elsewhere, "b", { winner }, MemoryFolderState())
            assertTrue(other.putKey(PlanningKeys.wrap(winner, secret, "b", PlanningKeyWrapping.RECOVERY_KEY), null))
            folder.afterWrite = { name ->
                folder.afterWrite = {}
                folder.files[name] = elsewhere.files.getValue(name)
            }

            assertContentEquals(winner, phone.sync.agreeOnKey(phone.key, secret, PlanningKeyWrapping.RECOVERY_KEY))
            assertFalse(phone.sync.rotate(phone.key, PlanningCipher.newKey(), secret) {})
        }

    @Test
    fun concurrentEditsToDifferentFieldsBothSurvive() =
        folderDevices(2) { _, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            phone.store.save(SavingsGoal("g", "Trip to Lisbon", 1_000, "USD"))
            tablet.store.save(SavingsGoal("g", "Holiday", 2_500, "USD"))
            phone.sync()
            tablet.sync()
            phone.sync()

            val merged = SavingsGoal("g", "Trip to Lisbon", 2_500, "USD")
            assertEquals(listOf(merged), phone.goals())
            assertEquals(listOf(merged), tablet.goals())
        }

    @Test
    fun theNewestEditOfAFieldWins() =
        folderDevices(2) { _, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            phone.time = 50_000
            tablet.time = 60_000
            phone.store.save(SavingsGoal("g", "Phone", 1_000, "USD"))
            tablet.store.save(SavingsGoal("g", "Tablet", 1_000, "USD"))
            tablet.sync()
            phone.sync()
            tablet.sync()

            assertEquals(listOf("Tablet"), phone.goals().map { it.name })
            assertEquals(listOf("Tablet"), tablet.goals().map { it.name })
        }

    @Test
    fun readingFilesAgainOrInAnotherOrderGivesTheSameRecords() =
        folderDevices(3) { folder, (phone, tablet, laptop) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            tablet.store.save(SavingsGoal("g", "Holiday", 3_000, "USD"))
            tablet.store.save(DebtTerms("d", "card", 1_999))
            tablet.sync()
            phone.time = 9_000
            phone.store.save(SavingsGoal("g", "Lisbon", 3_000, "USD"))
            phone.sync()
            folder.order = { it.reversed() }

            laptop.sync()
            val first = laptop.goals()
            laptop.memory.value = null
            assertEquals(PlanningSyncResult(0, 0), laptop.sync())
            laptop.memory.value = "{}"
            assertEquals(PlanningSyncResult(0, 0), laptop.sync())
            tablet.sync()

            assertEquals(listOf(SavingsGoal("g", "Lisbon", 3_000, "USD")), first)
            assertEquals(first, laptop.goals())
            assertEquals(first, tablet.goals())
        }

    @Test
    fun compactionKeepsTheRecordsTheSame() =
        folderDevices(3) { folder, (phone, tablet, laptop) ->
            repeat(9) { round ->
                phone.time += 1_000
                phone.store.save(SavingsGoal("g", "Goal $round", 1_000L + round, "USD"))
                phone.sync()
                if (round == 2) tablet.sync()
            }

            assertEquals(1, folder.named(".snapshot").size)
            assertEquals(1, folder.named(".batch").size)
            tablet.sync()
            laptop.sync()
            assertEquals(listOf(SavingsGoal("g", "Goal 8", 1_008, "USD")), phone.goals())
            assertEquals(phone.goals(), tablet.goals())
            assertEquals(phone.goals(), laptop.goals())
            assertEquals(PlanningSyncResult(0, 0), phone.sync())
        }

    @Test
    fun compactionWaitsWhileOneOfItsOwnFilesCantBeRead() =
        folderDevices(1) { folder, (phone) ->
            repeat(7) { round ->
                phone.store.save(SavingsGoal("g$round", "Goal", 1_000, "USD"))
                phone.sync()
            }
            folder.files[folder.named(".batch").first()] = byteArrayOf()
            phone.store.save(SavingsGoal("last", "Goal", 1_000, "USD"))
            phone.sync()

            assertEquals(0, folder.named(".snapshot").size)
            assertEquals(8, folder.named(".batch").size)
        }

    @Test
    fun tamperedOrMovedFilesAreRejected() =
        folderDevices(2) { folder, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            val name = folder.named(".batch").single()
            val bytes = folder.files.getValue(name)
            folder.files[name] = bytes.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
            tablet.sync()
            assertEquals(emptyList(), tablet.goals())

            folder.files.remove(name)
            val parts = name.split('-').toMutableList()
            parts[4] = "0123456789abcdef"
            folder.files[parts.joinToString("-")] = bytes
            folder.files[name.replace("0000000001", "0000000002")] = byteArrayOf(9) + bytes.copyOfRange(1, bytes.size)
            tablet.sync()
            assertEquals(emptyList(), tablet.goals())
        }

    @Test
    fun anUnreadableOrPartialFileIsSkippedAndReadAgainLater() =
        folderDevices(2) { folder, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            phone.store.save(SavingsGoal("t", "Train", 200, "USD"))
            phone.sync()
            val first = folder.named(".batch").first()
            val whole = folder.files.getValue(first)
            folder.files[first] = whole.copyOf(whole.size / 2)
            folder.ghosts += first.replace("0000000001", "0000000099")

            tablet.sync()
            assertEquals(listOf("Train"), tablet.goals().map { it.name })
            folder.files[first] = whole
            tablet.sync()
            assertEquals(listOf("Holiday", "Train"), tablet.goals().map { it.name })
        }

    @Test
    fun aFolderThatLostThisDevicesFilesGetsThemBack() =
        folderDevices(2) { folder, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.store.save(DebtTerms("d", "card", 1_999))
            phone.sync()
            folder.files.clear()

            assertTrue(phone.sync().uploaded > 4)
            tablet.sync()
            assertEquals(listOf("g"), tablet.goals().map { it.id })
            assertEquals(PlanningSyncResult(0, 0), phone.sync())
        }

    @Test
    fun replacingTheKeyMovesTheFolderToIt() =
        folderDevices(2) { folder, (phone, tablet) ->
            val oldKey = phone.key
            phone.sync.agreeOnKey(oldKey, ByteArray(32) { 4 }, PlanningKeyWrapping.RECOVERY_KEY)
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()

            val newKey = PlanningCipher.newKey()
            val newSecret = ByteArray(32) { 5 }
            assertTrue(phone.sync.rotate(oldKey, newKey, newSecret) { phone.key = it })
            phone.sync()
            val tags =
                folder.files.keys
                    .filter { !it.endsWith(".key") }
                    .map { it.split('-')[3] }
                    .toSet()
            assertEquals(setOf(PlanningKeys.keyId(newKey).take(8)), tags)

            tablet.key = tablet.sync.agreeOnKey(tablet.key, newSecret, PlanningKeyWrapping.RECOVERY_KEY)
            assertContentEquals(newKey, tablet.key)
            tablet.sync()
            assertEquals(listOf("Holiday"), tablet.goals().map { it.name })
            assertFalse(phone.sync.rotate(oldKey, PlanningCipher.newKey(), newSecret) {})
        }

    @Test
    fun aCorruptOrPartialKeyFileWaitsInsteadOfBeingOverwritten() =
        folderDevices(1) { folder, (phone) ->
            val secret = ByteArray(32) { 6 }
            phone.sync.agreeOnKey(phone.key, secret, PlanningKeyWrapping.RECOVERY_KEY)
            val keyName = folder.files.keys.single { it.endsWith(".key") }
            val original = folder.files.getValue(keyName)
            folder.files[keyName] = "{".encodeToByteArray()

            assertFailsWith<PlanningFileNotReadyException> {
                phone.sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY)
            }
            assertContentEquals("{".encodeToByteArray(), folder.files.getValue(keyName))

            folder.files[keyName] = original
            assertContentEquals(phone.key, phone.sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY))
        }

    @Test
    fun compactionPersistsTheSnapshotBeforeDeletingOldBatches() =
        folderDevices(1) { folder, (phone) ->
            repeat(7) { round ->
                phone.store.save(SavingsGoal("g$round", "Goal", 1_000, "USD"))
                phone.sync()
            }
            val failing =
                object : PlanningFolder by folder {
                    override suspend fun delete(name: String) {
                        error("delete interrupted")
                    }
                }
            val transport = FolderPlanningTransport(failing, "b", { phone.key }, phone.memory)
            val sync = PlanningSync(phone.dao, "b", transport) { phone.time }
            phone.store.save(SavingsGoal("last", "Goal", 1_000, "USD"))

            assertFailsWith<IllegalStateException> { sync.sync(PlanningCipher(phone.key)) }
            val snapshotSeq =
                folder
                    .named(".snapshot")
                    .single()
                    .substringAfterLast('-')
                    .substringBefore('.')
                    .toLong()
            assertTrue(phone.memory.value!!.contains("\"written\":$snapshotSeq"))

            // Next sync must not create another snapshot when old batches couldn't be deleted.
            sync.sync(PlanningCipher(phone.key))
            assertEquals(1, folder.named(".snapshot").size)
        }

    @Test
    fun aBatchDeliveredAfterALaterOneIsStillRead() =
        folderDevices(2) { folder, (phone, tablet) ->
            phone.store.save(SavingsGoal("a", "Car", 1_000, "USD"))
            phone.sync()
            val first = folder.named(".batch").single()
            val held = folder.files.getValue(first)
            phone.store.save(SavingsGoal("b", "Bike", 500, "USD"))
            phone.sync()
            folder.files.remove(first)

            tablet.sync()
            assertEquals(listOf("b"), tablet.goals().map { it.id })
            folder.files[first] = held
            tablet.sync()
            assertEquals(listOf("a", "b"), tablet.goals().map { it.id })
        }

    @Test
    fun aSnapshotDeliveredAfterALaterBatchIsStillRead() =
        folderDevices(2) { folder, (phone, tablet) ->
            repeat(9) { round ->
                phone.store.save(SavingsGoal("g$round", "Goal", 1_000, "USD"))
                phone.sync()
            }
            val snapshot = folder.named(".snapshot").single()
            val held = folder.files.remove(snapshot)!!

            tablet.sync()
            assertEquals(listOf("g8"), tablet.goals().map { it.id })
            folder.files[snapshot] = held
            tablet.sync()
            assertEquals((0..8).map { "g$it" }, tablet.goals().map { it.id })
        }

    @Test
    fun stateSavedByAnEarlierVersionKeepsTheDeviceAndReadsWhatWasPassedOver() =
        folderDevices(2) { folder, (phone, tablet) ->
            phone.store.save(SavingsGoal("a", "Car", 1_000, "USD"))
            phone.sync()
            val first = folder.named(".batch").single()
            phone.store.save(SavingsGoal("b", "Bike", 500, "USD"))
            phone.sync()
            val held = folder.files.remove(first)!!
            tablet.sync()
            folder.files[first] = held

            // As an earlier version left it: only the highest number read from each device.
            val saved = Json.parseToJsonElement(tablet.memory.value!!).jsonObject
            val phoneId =
                saved
                    .getValue("applied")
                    .jsonObject.keys
                    .single()
            val earlier = JsonObject(saved - "applied" + ("read" to JsonObject(mapOf(phoneId to JsonPrimitive(2)))))
            tablet.memory.value = earlier.toString()
            tablet.sync()

            assertEquals(listOf("a", "b"), tablet.goals().map { it.id })
            val now = Json.parseToJsonElement(tablet.memory.value!!).jsonObject
            assertEquals(saved.getValue("device"), now.getValue("device"))
            assertEquals(JsonObject(emptyMap()), now.getValue("read"))
        }
}
