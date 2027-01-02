package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.actual.ActualMessage
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The extension sync rules in memory: the newest message per cell, a sequence-ordered feed and one guarded key. */
internal class FakeServer {
    class Stored(
        val message: SealedPlanningMessage,
        val seq: Long,
    )

    val cells = linkedMapOf<String, Stored>()
    var key: WrappedPlanningKey? = null
    var seq = 0L
    var pageSize = 100
    var raceKey: WrappedPlanningKey? = null
    val refused = mutableSetOf<String>()
    var onSend: (suspend () -> Unit)? = null
    var served: (List<SealedPlanningMessage>) -> List<SealedPlanningMessage> = { it }
    var sends = 0

    val hash: Int get() = MerkleTrie().insertAll(cells.values.mapNotNull { ActualTimestamp.parse(it.message.timestamp) }).hash

    fun transport() =
        object : PlanningTransport {
            override suspend fun key() = key

            override suspend fun putKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): Boolean {
                raceKey?.let {
                    this@FakeServer.key = it
                    raceKey = null
                }
                val current = this@FakeServer.key?.keyId
                if (current != expectedKeyId) return false
                this@FakeServer.key = key
                if (current != null && current != key.keyId) cells.clear()
                return true
            }

            override suspend fun resetKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): PlanningStartOverRefused? {
                if (!putKey(
                        key,
                        expectedKeyId,
                    )
                ) {
                    return PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, this@FakeServer.key?.keyId)
                }
                cells.clear()
                return null
            }

            override suspend fun dropOtherKeys() = Unit

            override suspend fun messages(after: Long): PlanningMessagePage {
                val all = cells.values.filter { it.seq > after }.sortedBy { it.seq }
                val page = all.take(pageSize)
                return PlanningMessagePage(served(page.map { it.message }), page.lastOrNull()?.seq ?: after, all.size > pageSize, hash)
            }

            override suspend fun send(messages: List<SealedPlanningMessage>) {
                onSend?.invoke()
                sends++
                if (messages.any { it.cell in refused }) throw PlanningTransportException("413 Payload Too Large")
                for (message in messages.sortedBy { it.timestamp }) {
                    val held = cells[message.cell]
                    if (held == null || held.message.timestamp < message.timestamp) cells[message.cell] = Stored(message, ++seq)
                }
            }
        }
}

internal fun planningDatabase() =
    openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))

/** One device holding the budget: its own database, clock and planning key. */
internal class Device(
    server: FakeServer,
    key: ByteArray,
    var time: Long,
    lock: WriteLock = UnlockedWriteLock,
) {
    val db = planningDatabase()
    val dao = db.planningRecordDao()
    val cipher = PlanningCipher(key)
    val store = PlanningStore(dao, "b", cipher, lock) { time }
    val sync = PlanningSync(dao, "b", server.transport(), lock) { time }

    suspend fun sync() = sync.sync(cipher)

    suspend fun goals() = store.savingsGoals().first().sortedBy { it.id }
}

internal fun devices(
    count: Int,
    block: suspend (FakeServer, List<Device>) -> Unit,
) = runBlocking {
    val server = FakeServer()
    val key = PlanningCipher.newKey()
    val devices = (1..count).map { Device(server, key, it * 1_000L) }
    try {
        block(server, devices)
    } finally {
        devices.forEach { it.db.closeDatabase() }
    }
}

class PlanningSyncTest {
    private fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun hkdfMatchesRfc5869() {
        val okm = PlanningKeys.hkdf(ByteArray(22) { 0x0b }, hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertContentEquals(hex("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"), okm)
        assertEquals(32, PlanningKeys.hkdf(ByteArray(8), ByteArray(0), ByteArray(0)).size)
    }

    @Test
    fun wrapsKeysSoOnlyMembersCanUnwrapThem() {
        val key = PlanningCipher.newKey()
        val secret = ByteArray(32) { 7 }
        val wrapped = PlanningKeys.wrap(key, secret, "budget", PlanningKeyWrapping.RECOVERY_KEY)
        assertContentEquals(key, PlanningKeys.unwrap(wrapped, secret, "budget"))
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped, ByteArray(32), "budget") }
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped, secret, "other") }
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped.copy(keyCheck = ByteArray(16)), secret, "budget") }
        assertEquals(wrapped, wrapped.copy())
        assertFalse(wrapped.equals("x"))
        assertEquals(wrapped.hashCode(), wrapped.copy().hashCode())
    }

    @Test
    fun hashesTimestampsAsTheServiceDoes() {
        val timestamp = checkNotNull(ActualTimestamp.parse("2026-12-10T10:00:00.000Z-0000-0123456789abcdef"))
        assertEquals(1_739_458_872, MerkleTrie().insert(timestamp).hash)
    }

    @Test
    fun aReadOnlyBudgetOnlyDownloads(): Unit =
        runBlocking {
            var reason: ReadOnlyReason? = null
            val lock = WriteLock { reason }
            val server = FakeServer()
            val key = PlanningCipher.newKey()
            val phone = Device(server, key, 1_000, lock)
            val tablet = Device(server, key, 2_000)
            try {
                phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                tablet.store.save(SavingsGoal("t", "Tablet", 5, "USD"))
                tablet.sync()
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { phone.store.save(SavingsGoal("n", "Car", 9_000, "USD")) }
                assertFailsWith<BudgetReadOnlyException> { phone.store.delete("g", SavingsGoal.TYPE) }
                val phoneKey = PlanningCipher.newKey()
                assertContentEquals(phoneKey, phone.sync.agreeOnKey(phoneKey, ByteArray(32) { 3 }, PlanningKeyWrapping.RECOVERY_KEY))
                assertNull(server.key)
                assertEquals(PlanningSyncResult(0, 1), phone.sync())
                assertEquals(listOf("g", "t"), phone.goals().map { it.id })
                assertEquals(1, server.sends)
                assertFailsWith<BudgetReadOnlyException> { phone.sync.rotate(key, PlanningCipher.newKey(), ByteArray(32)) {} }
                reason = null
                assertEquals(PlanningSyncResult(4, 0), phone.sync())
                tablet.sync()
                assertEquals(listOf("g", "t"), tablet.goals().map { it.id })
            } finally {
                phone.db.closeDatabase()
                tablet.db.closeDatabase()
            }
        }

    @Test
    fun concurrentEditsToDifferentFieldsBothSurvive() =
        devices(2) { _, (phone, tablet) ->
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
    fun theNewestEditOfAFieldWinsWhicheverDeviceSyncsLast() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            tablet.time = 9_000
            tablet.store.save(SavingsGoal("g", "Newest", 1_000, "USD"))
            phone.time = 5_000
            phone.store.save(SavingsGoal("g", "Older", 1_000, "USD"))
            tablet.sync()
            phone.sync()
            tablet.sync()

            assertEquals(listOf("Newest"), phone.goals().map { it.name })
            assertEquals(listOf("Newest"), tablet.goals().map { it.name })
            phone.store.save(SavingsGoal("g", "After seeing it", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            assertEquals(listOf("After seeing it"), tablet.goals().map { it.name })
        }

    @Test
    fun aDeletionBeatsAnEditMadeBeforeOrAfterItUntilTheRecordIsSavedAgain() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            tablet.sync()
            tablet.time = 9_000
            tablet.store.save(SavingsGoal("g", "Edited later", 1_000, "USD"))
            phone.store.delete("g", SavingsGoal.TYPE)
            phone.sync()
            tablet.sync()
            phone.sync()

            assertEquals(emptyList(), phone.goals())
            assertEquals(emptyList(), tablet.goals())
            assertTrue(checkNotNull(tablet.dao.find("b", "g")).deleted)
            tablet.store.save(SavingsGoal("g", "Back again", 7, "EUR"))
            tablet.sync()
            phone.sync()
            assertEquals(listOf(SavingsGoal("g", "Back again", 7, "EUR")), phone.goals())
            phone.store.delete("missing", SavingsGoal.TYPE)
            assertNull(phone.dao.find("b", "missing"))
        }

    @Test
    fun devicesThatWereBothOfflineConvergeInEitherOrder() =
        devices(3) { server, (phone, tablet, laptop) ->
            phone.store.save(SavingsGoal("a", "Phone goal", 1, "USD"))
            phone.store.save(DebtTerms("d", "card", dueDay = 12))
            tablet.store.save(SavingsGoal("b", "Tablet goal", 2, "USD"))
            tablet.store.save(DebtTerms("d", "card", 2_499, minimumPaymentMinor = 3_000))
            laptop.store.save(SavingsGoal("a", "Laptop rename", 1, "USD"))
            tablet.sync()
            laptop.sync()
            phone.sync()
            tablet.sync()
            laptop.sync()

            for (device in listOf(phone, tablet, laptop)) {
                assertEquals(listOf("Laptop rename", "Tablet goal"), device.goals().map { it.name })
                assertEquals(
                    DebtTerms("d", "card", 2_499, 3_000, 12),
                    device.store
                        .debtTerms()
                        .first()
                        .single(),
                )
                assertEquals(server.hash, PlanningLog(device.dao, "b") { 0 }.hash())
            }
        }

    @Test
    fun duplicateAndOutOfOrderDeliveryGivesTheSameRecords() =
        devices(3) { server, (phone, tablet, laptop) ->
            phone.store.save(SavingsGoal("g", "First", 1, "USD"))
            phone.store.save(SavingsGoal("g", "Second", 2, "USD"))
            phone.store.save(SavingsGoal("h", "Other", 3, "USD"))
            phone.store.delete("h", SavingsGoal.TYPE)
            phone.sync()
            val everything = server.cells.values.map { it.message }
            val log = PlanningLog(laptop.dao, "b") { laptop.time }
            assertEquals(0, log.receive(laptop.cipher, emptyList(), 0))
            log.receive(laptop.cipher, everything.reversed() + everything, 0)
            server.served = { page -> page.reversed() + page }
            tablet.sync()

            for (device in listOf(tablet, laptop)) {
                assertEquals(listOf(SavingsGoal("g", "Second", 2, "USD")), device.goals())
                assertTrue(checkNotNull(device.dao.find("b", "h")).deleted)
            }
            assertEquals(0, log.receive(laptop.cipher, everything, 0))
        }

    @Test
    fun tamperedOrMisfiledMessagesAreRejected() =
        devices(2) { server, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            val name =
                server.cells.values
                    .single { it.message.cell == phone.cipher.cell("b", SavingsGoal.TYPE, "g", "name") }
                    .message
            val forged =
                phone.cipher.seal(
                    SyncProtocol.encode(ActualMessage(SavingsGoal.TYPE, "g", "targetMinor", CrdtValue.Text("1").serialize())),
                    PlanningCipher.messageIdentity("b", name.timestamp, name.cell),
                )
            val flipped = name.ciphertext.copyOf().also { it[0] = (it[0] + 1).toByte() }
            val tampered =
                listOf(
                    SealedPlanningMessage(name.timestamp, name.cell, name.iv, flipped),
                    SealedPlanningMessage(name.timestamp, name.cell, forged.first, forged.second),
                    SealedPlanningMessage("not a timestamp", name.cell, name.iv, name.ciphertext),
                    SealedPlanningMessage(
                        name.timestamp,
                        phone.cipher.cell("b", SavingsGoal.TYPE, "g", "currency"),
                        name.iv,
                        name.ciphertext,
                    ),
                )
            for (message in tampered) {
                assertFailsWith<Exception> { tablet.cipher.openChange("b", message) }
                assertFailsWith<Exception> { tablet.cipher.openChange("other-budget", name) }
            }
            assertFailsWith<TamperedPlanningMessageException> { tablet.cipher.openChange("b", tampered[1]) }
            server.served = { page -> page.map { if (it.cell == name.cell) tampered.first() else it } }
            tablet.sync()

            assertEquals(listOf(SavingsGoal("g", "", 1_000, "USD")), tablet.goals())
        }

    @Test
    fun aServiceThatLostMessagesGetsThemBack() =
        devices(2) { server, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.store.save(DebtTerms("d", "card", 1_999))
            phone.sync()
            tablet.sync()
            server.cells.clear()
            tablet.store.save(SavingsGoal("t", "New", 5, "USD"))

            val healed = tablet.sync()
            assertTrue(healed.uploaded > 4)
            assertEquals(server.hash, PlanningLog(tablet.dao, "b") { 0 }.hash())
            phone.sync()
            assertEquals(listOf("g", "t"), phone.goals().map { it.id })
            assertEquals(PlanningSyncResult(0, 0), phone.sync())
        }

    @Test
    fun agreeingOnAKeyHandlesARace(): Unit =
        runBlocking {
            val db = planningDatabase()
            try {
                val server = FakeServer()
                val secret = ByteArray(32) { 1 }
                val winner = PlanningCipher.newKey()
                server.raceKey = PlanningKeys.wrap(winner, secret, "b", PlanningKeyWrapping.RECOVERY_KEY)
                val sync = PlanningSync(db.planningRecordDao(), "b", server.transport()) { 1L }
                assertContentEquals(winner, sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY))
                assertFailsWith<PlanningKeyMismatchException> {
                    sync.agreeOnKey(
                        PlanningCipher.newKey(),
                        ByteArray(32),
                        PlanningKeyWrapping.RECOVERY_KEY,
                    )
                }
                val mine = PlanningCipher.newKey()
                assertContentEquals(
                    mine,
                    PlanningSync(
                        db.planningRecordDao(),
                        "c",
                        FakeServer().transport(),
                    ) { 1L }.agreeOnKey(mine, secret, PlanningKeyWrapping.RECOVERY_KEY),
                )
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun aMessageTheServiceRefusesStaysQueuedWithoutStoppingTheRest() =
        devices(1) { server, (phone) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.store.save(SavingsGoal("big", "Photo", 1, "USD"))
            server.refused += phone.cipher.cell("b", SavingsGoal.TYPE, "big", "name")

            val result = phone.sync()
            assertEquals(7 to 0, result.uploaded to result.downloaded)
            assertEquals(listOf("big"), phone.dao.pendingMessages("b").map { it.recordId })
            assertEquals(listOf(UnsyncedPlanningRecord("b", SavingsGoal.TYPE)), phone.dao.deviceOnlyPlanningRecords())
            server.refused.clear()
            assertEquals(1, phone.sync().uploaded)
            assertTrue(phone.dao.deviceOnlyPlanningRecords().isEmpty())
        }

    @Test
    fun largeUploadsGoInSeveralBatches() =
        devices(2) { server, (phone, tablet) ->
            repeat(70) { phone.store.save(SavingsGoal("g$it", "Goal $it", it.toLong(), "USD")) }
            phone.store.put("photo", "planning.receipt_part", JsonObject(mapOf("data" to JsonPrimitive("x".repeat(100_000)))))
            phone.store.put("photo-2", "planning.receipt_part", JsonObject(mapOf("data" to JsonPrimitive("y".repeat(100_000)))))

            assertEquals(284, phone.sync().uploaded)
            assertTrue(server.sends >= 3)
            tablet.sync()
            assertEquals(70, tablet.goals().size)
        }

    @Test
    fun anUploadReadsOneBatchOfContentsAtATime() =
        devices(1) { server, (phone) ->
            val part = JsonObject(mapOf("data" to JsonPrimitive("x".repeat(70_000))))
            repeat(4) { phone.store.put("part-$it", "planning.receipt_part", part) }
            val queued = phone.dao.pendingMessages("b")
            val read = mutableListOf<List<PlanningMessageEntity>>()
            val counting =
                object : PlanningRecordDao by phone.dao {
                    override suspend fun pendingIn(
                        budgetId: String,
                        cells: List<String>,
                    ) = phone.dao.pendingIn(budgetId, cells).also { read += it }
                }
            server.onSend = {
                server.onSend = null
                phone.store.save(SavingsGoal("new", "Added while sending", 1, "USD"))
                queued.filter { it.recordId == "part-3" }.forEach { phone.dao.markSent("b", it.cell, it.timestamp) }
            }

            val result = PlanningSync(counting, "b", server.transport()) { 1_000L }.sync(phone.cipher)

            assertTrue(read.size > 1)
            assertTrue(read.all { batch -> batch.size == 1 || batch.sumOf { it.ciphertext.size + it.iv.size } <= 120_000 })
            val sent = read.flatten().map { it.cell }
            assertEquals(queued.filter { it.recordId != "part-3" }.map { it.cell }, sent)
            assertEquals(sent.size, result.uploaded)
            assertTrue(phone.dao.pendingMessages("b").all { it.recordId == "new" })
        }

    @Test
    fun aFeedThatStallsOrNeverEndsIsRejected(): Unit =
        runBlocking {
            val db = planningDatabase()
            try {
                var cursor = 0L
                var stall = true
                val transport =
                    object : PlanningTransport by FakeServer().transport() {
                        override suspend fun messages(after: Long) =
                            PlanningMessagePage(emptyList(), if (stall) after else ++cursor, true, 0)
                    }
                val sync = PlanningSync(db.planningRecordDao(), "b", transport) { 1L }
                val cipher = PlanningCipher(PlanningCipher.newKey())
                assertEquals(
                    "Planning message page made no cursor progress",
                    assertFailsWith<IllegalStateException> { sync.sync(cipher) }.message,
                )
                stall = false
                assertEquals(
                    "Planning message feed has too many pages",
                    assertFailsWith<IllegalStateException> { sync.sync(cipher) }.message,
                )
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun cancellingASyncStopsTheUpload() =
        devices(1) { server, (phone) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            server.onSend = { throw CancellationException("stopped") }
            assertFailsWith<CancellationException> { phone.sync() }
            assertTrue(phone.dao.pendingMessages("b").isNotEmpty())
        }

    @Test
    fun anEditMadeDuringItsUploadStaysQueued() =
        devices(2) { server, (phone, tablet) ->
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            server.onSend = {
                server.onSend = null
                phone.store.save(SavingsGoal("g", "Renamed while sending", 1_000, "USD"))
            }
            phone.sync()
            assertEquals(listOf("name"), phone.dao.pendingMessages("b").map { it.field })
            phone.sync()
            tablet.sync()
            assertEquals(listOf("Renamed while sending"), tablet.goals().map { it.name })
        }

    @Test
    fun aMessageFromADeviceWithAClockFarAheadStillApplies() =
        devices(2) { _, (phone, tablet) ->
            tablet.time = 100_000_000_000
            tablet.store.save(SavingsGoal("g", "Future", 1, "USD"))
            tablet.sync()
            phone.sync()
            assertEquals(listOf("Future"), phone.goals().map { it.name })
            phone.store.save(DebtTerms("d", "card"))
            assertEquals(listOf(DebtTerms("d", "card")), phone.store.debtTerms().first())
        }

    @Test
    fun rotatingTheKeyLocksOutDevicesWithoutTheNewSecret() =
        devices(2) { server, (phone, tablet) ->
            val oldSecret = ByteArray(32) { 4 }
            val oldKey = phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            val old = PlanningStore(phone.dao, "b", PlanningCipher(oldKey)) { 1L }
            old.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync.sync(PlanningCipher(oldKey))

            val newKey = PlanningCipher.newKey()
            val newSecret = ByteArray(32) { 5 }
            var kept: ByteArray? = null
            assertTrue(phone.sync.rotate(oldKey, newKey, newSecret) { kept = it })
            assertContentEquals(newKey, kept)
            assertTrue(server.cells.isEmpty())
            assertEquals(4, phone.sync.sync(PlanningCipher(newKey)).uploaded)
            val rotated = PlanningStore(phone.dao, "b", PlanningCipher(newKey)) { 2L }
            assertEquals(listOf("Holiday"), rotated.savingsGoals().first().map { it.name })

            assertFailsWith<PlanningKeyMismatchException> {
                tablet.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            }
            val shared = tablet.sync.agreeOnKey(PlanningCipher.newKey(), newSecret, PlanningKeyWrapping.RECOVERY_KEY)
            assertContentEquals(newKey, shared)
            tablet.sync.sync(PlanningCipher(shared))
            val reader = PlanningStore(tablet.dao, "b", PlanningCipher(shared)) { 3L }
            assertEquals(listOf("Holiday"), reader.savingsGoals().first().map { it.name })

            server.raceKey = PlanningKeys.wrap(PlanningCipher.newKey(), oldSecret, "b", PlanningKeyWrapping.RECOVERY_KEY)
            assertFalse(phone.sync.rotate(newKey, PlanningCipher.newKey(), ByteArray(32) { 6 }) {})
        }

    @Test
    fun rotatingKeepsNewerEditsFromOtherDevices() =
        devices(2) { server, (phone, tablet) ->
            val secret = ByteArray(32) { 4 }
            val oldKey = phone.sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY)
            val phoneOld = PlanningStore(phone.dao, "b", PlanningCipher(oldKey)) { phone.time }
            val tabletOld = PlanningStore(tablet.dao, "b", PlanningCipher(oldKey)) { tablet.time }
            phoneOld.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync.sync(PlanningCipher(oldKey))
            tablet.sync.sync(PlanningCipher(oldKey))
            tabletOld.save(SavingsGoal("g", "Holiday", 4_000, "USD"))
            tablet.sync.sync(PlanningCipher(oldKey))

            val newKey = PlanningCipher.newKey()
            assertTrue(phone.sync.rotate(oldKey, newKey, ByteArray(32) { 5 }) {})
            phone.sync.sync(PlanningCipher(newKey))
            assertEquals(server.hash, PlanningLog(phone.dao, "b") { 0 }.hash())
            val phoneNew = PlanningStore(phone.dao, "b", PlanningCipher(newKey)) { phone.time }
            assertEquals(listOf(4_000L), phoneNew.savingsGoals().first().map { it.targetMinor })
        }

    @Test
    fun switchingKeysKeepsEveryRecordReadableEvenWhenCutShort(): Unit =
        runBlocking {
            val db = planningDatabase()
            try {
                val dao = db.planningRecordDao()
                val from = PlanningCipher.newKey()
                val to = PlanningCipher.newKey()
                val old = PlanningStore(dao, "b", PlanningCipher(from)) { 1L }
                old.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                val sync = PlanningSync(dao, "b", FakeServer().transport()) { 1L }

                assertFailsWith<IllegalStateException> { sync.switchKey(from, to) { error("key not stored") } }
                val current = PlanningStore(dao, "b", PlanningCipher(to)) { 2L }
                assertEquals(listOf("Holiday"), current.savingsGoals().first().map { it.name })

                old.save(SavingsGoal("d", "Laptop", 500, "USD"))
                var kept: ByteArray? = null
                sync.switchKey(from, to) {
                    kept = it
                    runBlocking { old.save(SavingsGoal("late", "Bike", 300, "USD")) }
                }
                assertContentEquals(to, kept)
                assertEquals(
                    setOf("Holiday", "Laptop", "Bike"),
                    current
                        .savingsGoals()
                        .first()
                        .map { it.name }
                        .toSet(),
                )
            } finally {
                db.closeDatabase()
            }
        }
}
