package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val MINUTE = 60_000L
private const val BASE = 1_795_000_000_000L

class ApplyAllTest {
    private fun messages(seed: Int): List<CrdtMessage> {
        val random = Random(seed)
        return List(300) {
            val at = BASE + random.nextLong(40) * MINUTE + random.nextLong(MINUTE)
            CrdtMessage(
                ActualTimestamp(at, random.nextInt(4), "node${random.nextInt(3)}"),
                "payees",
                "p${random.nextInt(25)}",
                "name",
                CrdtValue.Text("name ${random.nextInt(1000)}"),
            )
        }
    }

    private fun state(store: ActualMessageStore) =
        listOf(
            store.db.query("SELECT id, name FROM payees ORDER BY id"),
            store.db.query("SELECT timestamp, dataset, row, column, value FROM messages_crdt ORDER BY timestamp"),
            store.db.first("SELECT clock FROM messages_clock WHERE id = 1"),
        )

    private fun localMessages() =
        listOf(
            CrdtMessage(ActualTimestamp(BASE + 20 * MINUTE + 5, 0, "local"), "payees", "p3", "name", CrdtValue.Text("local newer")),
            CrdtMessage(ActualTimestamp(BASE + 2 * MINUTE, 1, "local"), "payees", "p4", "name", CrdtValue.Text("local older")),
        )

    private fun prepared(): Pair<ActualMessageStore, StoredClock> {
        val store = crdtDb()
        val clock = store.loadClock()
        clock.clock.timestamp = clock.clock.timestamp.copy(node = "0123456789abcdef")
        store.apply(localMessages(), clock, false)
        return store to clock
    }

    @Test
    fun replayingInBatchesEqualsApplyingAllAtOnceInAnyOrderWithDuplicates() {
        repeat(20) { seed ->
            val incoming = messages(seed)
            val arrival = incoming.shuffled(Random(seed)) + incoming.take(40)
            val (whole, wholeClock) = prepared()
            val (batched, batchedClock) = prepared()

            whole.apply(arrival, wholeClock, false)
            batched.applyAll(arrival.asSequence(), batchedClock, false, batch = 7)

            val a = state(whole)
            val b = state(batched)
            assertEquals(a[0], b[0], "payees, seed $seed")
            assertEquals(a[1], b[1], "log, seed $seed")
            assertEquals(a[2], b[2], "clock, seed $seed")
            assertEquals(wholeClock.merkle.toJson(), batchedClock.merkle.toJson(), "seed $seed")
        }
    }

    @Test
    fun theBatchBordersGiveTheSameAsOneBatch() {
        val incoming = messages(7)
        listOf(6, 7, 8, 13, 14, 15).forEach { batch ->
            val (whole, wholeClock) = prepared()
            val (batched, batchedClock) = prepared()

            whole.apply(incoming, wholeClock, false)
            batched.applyAll(incoming.asSequence(), batchedClock, false, batch = batch)

            assertEquals(state(whole), state(batched), "batch $batch")
            assertEquals(wholeClock.merkle.toJson(), batchedClock.merkle.toJson(), "batch $batch")
        }
    }

    @Test
    fun everyCellEndsWithItsNewestMessage() {
        repeat(20) { seed ->
            val incoming = messages(seed)
            val (store, clock) = prepared()
            store.applyAll(incoming.shuffled(Random(seed)).asSequence(), clock, false, batch = 11)

            val newest =
                (incoming + localMessages())
                    .groupBy { it.row }
                    .mapValues { (_, cells) -> (cells.maxBy { it.timestamp.toString() }.value as CrdtValue.Text).value }
            val stored = store.db.query("SELECT id, name FROM payees").associate { it["id"] as String to it["name"] as String }
            assertEquals(newest, stored, "seed $seed")
        }
    }

    @Test
    fun aFailureInTheMiddleLeavesNothingApplied() {
        val (store, clock) = prepared()
        val before = state(store)
        val broken = messages(1).asSequence().mapIndexed { index, message -> if (index == 150) error("cut off") else message }

        assertFailsWith<IllegalStateException> { store.applyAll(broken, clock, false, batch = 10) }

        assertEquals(before, state(store))
    }

    private fun everyTable(db: ActualDatabase): Map<String, List<String>> =
        db
            .query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'",
            ).map { it["name"] as String }
            .associateWith {
                db
                    .query("SELECT * FROM \"$it\"")
                    .map { row ->
                        row.entries
                            .filter { entry -> entry.key != "id" || it != "messages_crdt" }
                            .sortedBy { entry -> entry.key }
                            .joinToString("|")
                    }.sorted()
            }

    private fun fixtureStore(name: String): ActualMessageStore {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/$name/budget.zip")).readBytes())
        val file = File.createTempFile("apply-all", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        file.deleteOnExit()
        return ActualMessageStore(ActualDatabase(BundledSQLiteDriver().open(file.path)))
    }

    private fun fixtureLog(name: String): List<CrdtMessage> =
        SyncProtocol.decodeResponse(checkNotNull(javaClass.getResource("/actual/$name/sync-response.bin")).readBytes()).messages.map {
            val message = SyncProtocol.decodeMessage(it.content)
            CrdtMessage(
                checkNotNull(ActualTimestamp.parse(it.timestamp)),
                message.dataset,
                message.row,
                message.column,
                CrdtValue.deserialize(message.value),
            )
        }

    @Test
    fun everyTableOfActualsOwnLogEndsTheSameInBatchesInAnyOrder() {
        listOf("parity-envelope", "parity-tracking", "import-parity", "rules-parity").forEach { name ->
            val log = fixtureLog(name)
            val arrival = log.shuffled(Random(name.length)) + log.take(200)
            val whole = fixtureStore(name)
            val batched = fixtureStore(name)
            val wholeClock = whole.loadClock().also { it.clock.timestamp = it.clock.timestamp.copy(node = "0123456789abcdef") }
            val batchedClock = batched.loadClock().also { it.clock.timestamp = it.clock.timestamp.copy(node = "0123456789abcdef") }

            whole.apply(log, wholeClock, true)
            batched.applyAll(arrival.asSequence(), batchedClock, true, batch = 37)

            assertEquals(everyTable(whole.db), everyTable(batched.db), name)
            assertEquals(wholeClock.merkle.toJson(), batchedClock.merkle.toJson(), name)
        }
    }
}
