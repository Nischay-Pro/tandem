package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The extension sync rules in memory: next-revision writes, sequence-ordered changes, one guarded key. */
private class FakeServer {
    val records = linkedMapOf<String, RemotePlanningRecord>()
    val writes = mutableMapOf<Long, String>()
    var key: WrappedPlanningKey? = null
    var seq = 0L
    var prunedThrough = 0L
    var pageSize = 1
    var raceKey: WrappedPlanningKey? = null
    var alwaysConflict = false
    val refused = mutableSetOf<String>()
    var onPut: (suspend () -> Unit)? = null

    fun prune(vararg ids: String) {
        for (id in ids) {
            prunedThrough = maxOf(prunedThrough, records.getValue(id).seq)
            records.remove(id)
            writes.values.removeAll { it == id }
        }
    }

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
                if (this@FakeServer.key?.keyId != expectedKeyId) return false
                this@FakeServer.key = key
                return true
            }

            override suspend fun changes(
                after: Long,
                anchor: String?,
            ): RemotePlanningPage {
                val all = records.values.filter { it.seq > after }.sortedBy { it.seq }
                val page = all.take(pageSize)
                val pruned = after in 1..prunedThrough
                val known = if (anchor == null) records.values.any { it.seq >= after } else writes[after] == anchor
                val restored = pruned || (after > 0 && !known)
                return RemotePlanningPage(page, page.lastOrNull()?.seq ?: after, all.size > pageSize, restored, pruned)
            }

            override suspend fun put(
                recordId: String,
                recordType: String,
                schemaVersion: Int,
                revision: Long,
                baseRevision: Long?,
                deleted: Boolean,
                iv: ByteArray,
                ciphertext: ByteArray,
            ): RemoteWrite {
                onPut?.invoke()
                if (recordId in refused) throw IllegalStateException("400 Bad Request")
                val current = records[recordId]
                if (alwaysConflict) return RemoteWrite.Conflict(current)
                if (baseRevision != current?.revision || revision != (current?.revision ?: 0) + 1) return RemoteWrite.Conflict(current)
                val stored = RemotePlanningRecord(recordId, recordType, schemaVersion, revision, deleted, iv, ciphertext, ++seq)
                records[recordId] = stored
                writes[stored.seq] = recordId
                return RemoteWrite.Stored(stored.seq)
            }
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
        val wrapped = PlanningKeys.wrap(key, secret, "budget")
        assertContentEquals(key, PlanningKeys.unwrap(wrapped, secret, "budget"))
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped, ByteArray(32), "budget") }
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped, secret, "other") }
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped.copy(keyCheck = ByteArray(16)), secret, "budget") }
        assertEquals(wrapped, wrapped.copy())
        assertFalse(wrapped.equals("x"))
        assertEquals(wrapped.hashCode(), wrapped.copy().hashCode())
    }

    @Test
    fun aReadOnlyBudgetOnlyDownloadsPlanningRecords(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                var reason: ReadOnlyReason? = null
                val lock = WriteLock { reason }
                val server = FakeServer()
                val key = PlanningCipher.newKey()
                val cipher = PlanningCipher(key)
                val sync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport(), writeLock = lock)
                val store = PlanningStore(phoneDb.planningRecordDao(), "b", cipher, writeLock = lock) { 1L }
                store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                reason = ReadOnlyReason.LOCKED
                assertFailsWith<BudgetReadOnlyException> { store.save(SavingsGoal("n", "Car", 9_000, "USD")) }
                assertFailsWith<BudgetReadOnlyException> { store.delete("g", SavingsGoal.TYPE) }
                assertContentEquals(key, sync.agreeOnKey(key, ByteArray(32) { 3 }))
                assertEquals(null, server.key)
                assertEquals(0, sync.sync(cipher, 0).uploaded)
                assertTrue(server.records.isEmpty())
                assertFailsWith<BudgetReadOnlyException> { sync.rotate(key, PlanningCipher.newKey(), ByteArray(32)) {} }
                reason = null
                assertEquals(1, sync.sync(cipher, 0).uploaded)
                assertFailsWith<BudgetReadOnlyException> {
                    PlanningStore(
                        phoneDb.planningRecordDao(),
                        "demo-1",
                        cipher,
                        writeLock = lock,
                    ) { 1L }.save(SavingsGoal("g", "Holiday", 1, "USD"))
                }
            } finally {
                phoneDb.close()
            }
        }

    @Test
    fun aServiceRestoredFromABackupGetsBackWhatItLost(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 2 }
                val key = PlanningCipher.newKey()
                val cipher = PlanningCipher(key)
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", cipher) { 1L }
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", cipher) { 2L }

                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.save(DebtTerms("d", "card", 1_999))
                var phoneAt = phoneSync.sync(cipher, 0)
                var tabletAt = tabletSync.sync(cipher, 0)
                val backup = Triple(LinkedHashMap(server.records), HashMap(server.writes), server.seq)

                phone.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                phone.save(SavingsGoal("n", "New car", 9_000, "USD"))
                phoneAt = phoneSync.sync(cipher, phoneAt.cursor, phoneAt.anchor)
                tabletAt = tabletSync.sync(cipher, tabletAt.cursor, tabletAt.anchor)
                phoneAt = phoneSync.sync(cipher, phoneAt.cursor, phoneAt.anchor)

                server.records.clear()
                server.records.putAll(backup.first)
                server.writes.clear()
                server.writes.putAll(backup.second)
                server.seq = backup.third
                tablet.save(SavingsGoal("t", "Laptop", 500, "USD"))
                tabletAt = tabletSync.sync(cipher, tabletAt.cursor, tabletAt.anchor)
                phoneAt = phoneSync.sync(cipher, phoneAt.cursor, phoneAt.anchor)
                tabletSync.sync(cipher, tabletAt.cursor, tabletAt.anchor)
                assertEquals(server.seq, phoneSync.sync(cipher, 99, null).cursor)

                val expected =
                    setOf(
                        SavingsGoal("g", "Holiday", 2_000, "USD"),
                        SavingsGoal("n", "New car", 9_000, "USD"),
                        SavingsGoal("t", "Laptop", 500, "USD"),
                    )
                assertEquals(expected, phone.savingsGoals().first().toSet())
                assertEquals(expected, tablet.savingsGoals().first().toSet())
                assertEquals(setOf("g", "d", "n", "t"), server.records.keys)
                assertEquals(2L, server.records.getValue("g").revision)
                assertTrue(phoneDb.planningRecordDao().pending("b").isEmpty())
                assertTrue(tabletDb.planningRecordDao().pending("b").isEmpty())
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun aDeviceBehindPrunedDeletionsDropsWhatWasDeleted(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 2 }
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", cipher) { 1L }
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", cipher) { 2L }

                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.save(SavingsGoal("k", "Kept", 500, "USD"))
                phone.save(SavingsGoal("p", "Gift", 300, "USD"))
                phone.save(SavingsGoal("x", "Old", 100, "USD"))
                phoneSync.sync(cipher, 0)
                tabletSync.sync(cipher, 0)
                tablet.save(SavingsGoal("p", "Gift", 300, "USD", shared = false))
                tablet.delete("x", SavingsGoal.TYPE)
                val tabletAt = tabletSync.sync(cipher, 0)
                phone.delete("g", SavingsGoal.TYPE)
                val phoneAt = phoneSync.sync(cipher, 0)

                server.prune("g", "p", "x")
                tablet.save(SavingsGoal("n", "New", 50, "USD"))
                tabletSync.sync(cipher, tabletAt.cursor, tabletAt.anchor)
                phoneSync.sync(cipher, phoneAt.cursor, phoneAt.anchor)

                assertEquals(setOf("k", "n"), server.records.keys)
                assertEquals(
                    setOf(
                        SavingsGoal("k", "Kept", 500, "USD"),
                        SavingsGoal("p", "Gift", 300, "USD", shared = false),
                        SavingsGoal("n", "New", 50, "USD"),
                    ),
                    tablet.savingsGoals().first().toSet(),
                )
                assertEquals(
                    setOf("k", "n"),
                    phone
                        .savingsGoals()
                        .first()
                        .map { it.id }
                        .toSet(),
                )
                assertEquals(null, tabletDb.planningRecordDao().find("b", "g"))
                assertEquals(null, tabletDb.planningRecordDao().find("b", "x"))
                assertEquals(null, phoneDb.planningRecordDao().find("b", "p"))
                assertTrue(tabletDb.planningRecordDao().pending("b").isEmpty())
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun twoDevicesShareRecordsThroughSealedSync(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer()
                val secret = ByteArray(32) { 3 }
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())

                val phoneKey = PlanningCipher.newKey()
                assertContentEquals(phoneKey, phoneSync.agreeOnKey(phoneKey, secret))
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", PlanningCipher(phoneKey)) { 1L }
                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                phone.save(DebtTerms("d", "card", 1_999))
                val first = phoneSync.sync(PlanningCipher(phoneKey), 0)
                assertEquals(2, first.uploaded)
                assertEquals(1L, server.records.getValue("g").revision)
                assertTrue(phoneDb.planningRecordDao().pending("b").isEmpty())

                val tabletOwnKey = PlanningCipher.newKey()
                val tabletEarly = PlanningStore(tabletDb.planningRecordDao(), "b", PlanningCipher(tabletOwnKey)) { 1L }
                tabletEarly.save(SavingsGoal("t", "Laptop", 500, "USD"))
                val shared = tabletSync.agreeOnKey(tabletOwnKey, secret)
                assertContentEquals(phoneKey, shared)
                tabletSync.rekey(PlanningCipher(tabletOwnKey), PlanningCipher(shared))
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", PlanningCipher(shared)) { 2L }
                val pulled = tabletSync.sync(PlanningCipher(shared), 0)
                assertEquals(PlanningSyncResult(1, 2, 3, "t"), pulled)
                assertEquals(
                    setOf("Holiday", "Laptop"),
                    tablet
                        .savingsGoals()
                        .first()
                        .map { it.name }
                        .toSet(),
                )
                assertEquals(listOf(DebtTerms("d", "card", 1_999)), tablet.debtTerms().first())

                tablet.save(SavingsGoal("g", "Holiday", 3_000, "USD"))
                phone.save(SavingsGoal("g", "Holiday", 4_000, "USD"))
                tabletSync.sync(PlanningCipher(shared), pulled.cursor)
                val phoneResult = phoneSync.sync(PlanningCipher(phoneKey), first.cursor)
                assertEquals(1, phoneResult.uploaded)
                assertEquals(3L, server.records.getValue("g").revision)
                tabletSync.sync(PlanningCipher(shared), pulled.cursor)
                assertEquals(
                    4_000,
                    tablet
                        .savingsGoals()
                        .first()
                        .first { it.id == "g" }
                        .targetMinor,
                )

                phone.delete("d", DebtTerms.TYPE)
                phoneSync.sync(PlanningCipher(phoneKey), phoneResult.cursor)
                tabletSync.sync(PlanningCipher(shared), 0)
                assertEquals(emptyList(), tablet.debtTerms().first())

                tabletSync.rekey(PlanningCipher(PlanningCipher.newKey()), PlanningCipher(shared))
                assertEquals(2, tablet.savingsGoals().first().size)
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun anEditNeverBringsBackARecordAnotherDeviceDeleted(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 50 }
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", cipher) { 1L }
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", cipher) { 2L }
                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phoneSync.sync(cipher, 0)
                tabletSync.sync(cipher, 0)

                phone.delete("g", SavingsGoal.TYPE)
                tablet.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                phoneSync.sync(cipher, 0)
                val result = tabletSync.sync(cipher, 0)
                assertEquals(0, result.uploaded)
                assertTrue(server.records.getValue("g").deleted)
                assertEquals(emptyList(), tablet.savingsGoals().first())
                assertTrue(tabletDb.planningRecordDao().pending("b").isEmpty())

                tablet.save(SavingsGoal("g", "Holiday again", 3_000, "USD"))
                tabletSync.sync(cipher, 0)
                phoneSync.sync(cipher, 0)
                assertEquals(listOf("Holiday again"), phone.savingsGoals().first().map { it.name })

                val freshDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
                try {
                    phone.delete("h", SavingsGoal.TYPE)
                    phone.save(SavingsGoal("h", "Car", 1, "USD"))
                    phone.delete("h", SavingsGoal.TYPE)
                    phoneSync.sync(cipher, 0)
                    val fresh = PlanningStore(freshDb.planningRecordDao(), "b", cipher) { 3L }
                    fresh.save(SavingsGoal("h", "Car", 5, "USD"))
                    assertEquals(1, PlanningSync(freshDb.planningRecordDao(), "b", server.transport()).sync(cipher, 0).uploaded)
                    assertFalse(server.records.getValue("h").deleted)
                } finally {
                    freshDb.closeDatabase()
                }
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun agreeingOnAKeyHandlesARace(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer()
                val secret = ByteArray(32) { 1 }
                val winner = PlanningCipher.newKey()
                server.raceKey = PlanningKeys.wrap(winner, secret, "b")
                val sync = PlanningSync(db.planningRecordDao(), "b", server.transport())
                assertContentEquals(winner, sync.agreeOnKey(PlanningCipher.newKey(), secret))
                assertFailsWith<PlanningKeyMismatchException> { sync.agreeOnKey(PlanningCipher.newKey(), ByteArray(32)) }
                val store = PlanningStore(db.planningRecordDao(), "b", PlanningCipher(winner)) { 1L }
                store.save(SavingsGoal("x", "X", 1, "USD"))
                server.records["x"] = RemotePlanningRecord("x", SavingsGoal.TYPE, 1, 5, false, ByteArray(12), ByteArray(16), 9)
                server.seq = 9
                val conflicted = sync.sync(PlanningCipher(winner), 9)
                assertEquals(1, conflicted.uploaded)
                assertEquals(6L, server.records.getValue("x").revision)
                server.records["y"] = RemotePlanningRecord("y", SavingsGoal.TYPE, 1, 1, false, ByteArray(12), ByteArray(16), 1)
                store.save(SavingsGoal("y", "Y", 1, "USD"))
                server.records["y"] = server.records.getValue("y").copy(revision = 3)
                assertEquals(1, sync.sync(PlanningCipher(winner), 10).uploaded)
                assertEquals(4L, server.records.getValue("y").revision)
                store.save(SavingsGoal("y", "Y", 2, "USD"))
                server.alwaysConflict = true
                val stuck = sync.sync(PlanningCipher(winner), 10)
                assertEquals(0, stuck.uploaded)
                assertTrue(db.planningRecordDao().pending("b").isNotEmpty())
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun aRecordTheServiceRefusesStaysQueuedWithoutStoppingTheRest(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 10 }
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val sync = PlanningSync(db.planningRecordDao(), "b", server.transport())
                val store = PlanningStore(db.planningRecordDao(), "b", cipher) { 1L }
                server.records["r"] = RemotePlanningRecord("r", SavingsGoal.TYPE, 1, 1, false, ByteArray(12), ByteArray(16), 1)
                server.seq = 1
                server.refused += "a"
                store.save(SavingsGoal("a", "Refused", 1, "USD"))
                store.save(SavingsGoal("b", "Fine", 2, "USD"))

                val result = sync.sync(cipher, 0)
                assertEquals(1, result.uploaded)
                assertEquals(1, result.downloaded)
                assertTrue("b" in server.records)
                assertEquals(listOf("a"), db.planningRecordDao().pending("b").map { it.recordId })

                server.refused.clear()
                assertEquals(1, sync.sync(cipher, result.cursor, result.anchor).uploaded)
                assertTrue(db.planningRecordDao().pending("b").isEmpty())
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun aChangeFeedThatStallsOrNeverEndsIsRejected(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val cipher = PlanningCipher(PlanningCipher.newKey())

                suspend fun failure(
                    restoredFirst: Boolean,
                    next: (Long) -> Long,
                ): Pair<String?, Int> {
                    var calls = 0
                    val transport =
                        object : PlanningTransport by FakeServer().transport() {
                            override suspend fun changes(
                                after: Long,
                                anchor: String?,
                            ): RemotePlanningPage {
                                check(++calls <= 20_002) { "feed never stopped" }
                                if (restoredFirst && calls == 1) return RemotePlanningPage(emptyList(), after, false, restored = true)
                                return RemotePlanningPage(emptyList(), next(after), true)
                            }
                        }
                    val sync = PlanningSync(db.planningRecordDao(), "b", transport)
                    val error = assertFailsWith<IllegalStateException> { sync.sync(cipher, 5) }
                    return error.message to calls
                }

                assertEquals("Planning change page made no cursor progress" to 1, failure(false) { it })
                assertEquals("Planning change page made no cursor progress" to 2, failure(true) { it })
                assertEquals("Planning change page made no cursor progress" to 1, failure(false) { it - 1 })
                assertEquals("Planning change feed has too many pages" to 10_001, failure(false) { it + 1 })
                assertEquals("Planning change feed has too many pages" to 10_002, failure(true) { it + 1 })
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun cancellingASyncStopsTheUpload(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val transport =
                    object : PlanningTransport by FakeServer().transport() {
                        override suspend fun put(
                            recordId: String,
                            recordType: String,
                            schemaVersion: Int,
                            revision: Long,
                            baseRevision: Long?,
                            deleted: Boolean,
                            iv: ByteArray,
                            ciphertext: ByteArray,
                        ): RemoteWrite = throw CancellationException("left the screen")
                    }
                PlanningStore(db.planningRecordDao(), "b", cipher) { 1L }.save(SavingsGoal("a", "A", 1, "USD"))
                assertFailsWith<CancellationException> { PlanningSync(db.planningRecordDao(), "b", transport).sync(cipher, 0) }
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun anEditMadeDuringItsUploadStaysQueued(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer()
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val store = PlanningStore(db.planningRecordDao(), "b", cipher) { 1L }
                var editing = true
                val transport =
                    object : PlanningTransport by server.transport() {
                        override suspend fun put(
                            recordId: String,
                            recordType: String,
                            schemaVersion: Int,
                            revision: Long,
                            baseRevision: Long?,
                            deleted: Boolean,
                            iv: ByteArray,
                            ciphertext: ByteArray,
                        ): RemoteWrite {
                            val stored =
                                server.transport().put(recordId, recordType, schemaVersion, revision, baseRevision, deleted, iv, ciphertext)
                            if (editing) store.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                            editing = false
                            return stored
                        }
                    }
                val sync = PlanningSync(db.planningRecordDao(), "b", transport)
                store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))

                assertEquals(1, sync.sync(cipher, 0).uploaded)
                assertEquals(listOf(SavingsGoal("g", "Holiday", 2_000, "USD")), store.savingsGoals().first())
                val pending = db.planningRecordDao().pending("b").single()
                assertEquals(1L, pending.syncedRevision)

                assertEquals(1, sync.sync(cipher, 0).uploaded)
                assertEquals(2L, server.records.getValue("g").revision)
                assertTrue(db.planningRecordDao().pending("b").isEmpty())
                val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
                try {
                    PlanningSync(tabletDb.planningRecordDao(), "b", server.transport()).sync(cipher, 0)
                    val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", cipher) { 2L }
                    assertEquals(listOf(SavingsGoal("g", "Holiday", 2_000, "USD")), tablet.savingsGoals().first())
                } finally {
                    tabletDb.closeDatabase()
                }
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun rotatingTheKeyLocksOutDevicesWithoutTheNewSecret(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 10 }
                val oldSecret = ByteArray(32) { 4 }
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val oldKey = phoneSync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", PlanningCipher(oldKey)) { 1L }
                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phoneSync.sync(PlanningCipher(oldKey), 0)

                val newKey = PlanningCipher.newKey()
                val newSecret = ByteArray(32) { 5 }
                var kept: ByteArray? = null
                assertTrue(phoneSync.rotate(oldKey, newKey, newSecret) { kept = it })
                assertContentEquals(newKey, kept)
                assertEquals(1, phoneSync.sync(PlanningCipher(newKey), 0).uploaded)
                assertEquals(2L, server.records.getValue("g").revision)
                val rotated = PlanningStore(phoneDb.planningRecordDao(), "b", PlanningCipher(newKey)) { 2L }
                assertEquals(listOf("Holiday"), rotated.savingsGoals().first().map { it.name })

                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                assertFailsWith<PlanningKeyMismatchException> { tabletSync.agreeOnKey(PlanningCipher.newKey(), oldSecret) }
                val shared = tabletSync.agreeOnKey(PlanningCipher.newKey(), newSecret)
                assertContentEquals(newKey, shared)
                tabletSync.sync(PlanningCipher(shared), 0)
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", PlanningCipher(shared)) { 3L }
                assertEquals(listOf("Holiday"), tablet.savingsGoals().first().map { it.name })

                server.raceKey = PlanningKeys.wrap(PlanningCipher.newKey(), oldSecret, "b")
                assertFalse(phoneSync.rotate(newKey, PlanningCipher.newKey(), ByteArray(32) { 6 }) {})
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun rotatingFailsWhenAnotherDeviceAlreadyReplacedTheKey(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer()
                val oldSecret = ByteArray(32) { 4 }
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                val oldKey = phoneSync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
                assertContentEquals(oldKey, tabletSync.agreeOnKey(PlanningCipher.newKey(), oldSecret))

                val tabletKey = PlanningCipher.newKey()
                val tabletSecret = ByteArray(32) { 5 }
                assertTrue(tabletSync.rotate(oldKey, tabletKey, tabletSecret) {})
                assertFalse(phoneSync.rotate(oldKey, PlanningCipher.newKey(), ByteArray(32) { 6 }) {})
                assertContentEquals(tabletKey, PlanningKeys.unwrap(checkNotNull(server.key), tabletSecret, "b"))
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun rotatingKeepsNewerEditsFromOtherDevices(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 10 }
                val oldSecret = ByteArray(32) { 4 }
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val tabletSync = PlanningSync(tabletDb.planningRecordDao(), "b", server.transport())
                val oldKey = phoneSync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
                val oldCipher = PlanningCipher(oldKey)
                PlanningStore(phoneDb.planningRecordDao(), "b", oldCipher) { 1L }.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phoneSync.sync(oldCipher, 0)
                tabletSync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
                tabletSync.sync(oldCipher, 0)
                PlanningStore(tabletDb.planningRecordDao(), "b", oldCipher) { 2L }.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                tabletSync.sync(oldCipher, 0)

                val newKey = PlanningCipher.newKey()
                val newSecret = ByteArray(32) { 5 }
                assertTrue(phoneSync.rotate(oldKey, newKey, newSecret) {})
                phoneSync.sync(PlanningCipher(newKey), 0)
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", PlanningCipher(newKey)) { 3L }
                assertEquals(listOf(2_000L), phone.savingsGoals().first().map { it.targetMinor })

                val shared = tabletSync.agreeOnKey(PlanningCipher.newKey(), newSecret)
                tabletSync.sync(PlanningCipher(shared), 0)
                val tablet = PlanningStore(tabletDb.planningRecordDao(), "b", PlanningCipher(shared)) { 4L }
                assertEquals(listOf(2_000L), tablet.savingsGoals().first().map { it.targetMinor })
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun anEditSavedWhileSyncStoresAReceivedCopyIsKept(): Unit =
        runBlocking {
            val phoneDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val tabletDb = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer().apply { pageSize = 10 }
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val phoneSync = PlanningSync(phoneDb.planningRecordDao(), "b", server.transport())
                val phone = PlanningStore(phoneDb.planningRecordDao(), "b", cipher) { 1L }
                phone.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                val phoneCursor = phoneSync.sync(cipher, 0).cursor
                val tabletDao = tabletDb.planningRecordDao()
                val tablet = PlanningStore(tabletDao, "b", cipher) { 2L }
                val tabletSync = PlanningSync(tabletDao, "b", server.transport())
                val tabletCursor = tabletSync.sync(cipher, 0).cursor
                phone.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                phoneSync.sync(cipher, phoneCursor)

                val racing =
                    object : PlanningRecordDao by tabletDao {
                        override suspend fun insertIfAbsent(record: PlanningRecordEntity): Long {
                            tablet.save(SavingsGoal("g", "Holiday", 3_000, "USD"))
                            return tabletDao.insertIfAbsent(record)
                        }
                    }
                assertEquals(0, PlanningSync(racing, "b", server.transport()).sync(cipher, tabletCursor).downloaded)
                assertEquals(listOf(3_000L), tablet.savingsGoals().first().map { it.targetMinor })
                assertEquals(1, tabletSync.sync(cipher, tabletCursor).uploaded)
                phoneSync.sync(cipher, 0)
                assertEquals(listOf(3_000L), phone.savingsGoals().first().map { it.targetMinor })
            } finally {
                phoneDb.closeDatabase()
                tabletDb.closeDatabase()
            }
        }

    @Test
    fun anEditSavedWhileItsEarlierVersionUploadsStaysQueued(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val server = FakeServer()
                val cipher = PlanningCipher(PlanningCipher.newKey())
                val dao = db.planningRecordDao()
                val store = PlanningStore(dao, "b", cipher) { 1L }
                val sync = PlanningSync(dao, "b", server.transport())
                store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                server.onPut = {
                    server.onPut = null
                    store.save(SavingsGoal("g", "Holiday", 2_000, "USD"))
                }

                val first = sync.sync(cipher, 0)
                assertEquals(1, first.uploaded)
                assertEquals(1L, dao.find("b", "g")?.syncedRevision)
                assertEquals(listOf("g"), dao.pending("b").map { it.recordId })
                assertEquals(1, sync.sync(cipher, first.cursor).uploaded)
                assertEquals(2L, server.records.getValue("g").revision)
                assertTrue(dao.pending("b").isEmpty())
                assertEquals(listOf(2_000L), store.savingsGoals().first().map { it.targetMinor })
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun switchingKeysKeepsEveryRecordReadableEvenWhenCutShort(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val dao = db.planningRecordDao()
                val from = PlanningCipher.newKey()
                val to = PlanningCipher.newKey()
                val old = PlanningStore(dao, "b", PlanningCipher(from)) { 1L }
                old.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                val sync = PlanningSync(dao, "b", FakeServer().transport())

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
