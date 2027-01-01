package app.tandemforactual.data.inbox

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalEncodingApi::class)
class SealedInboxTest {
    private val vault = database()
    private val main = database()
    private val file = MemoryInboxFile()
    private val inbox = SealedInbox(file, BUDGET)
    private val keyring = InboxKeyring(vault, BUDGET)

    @AfterTest
    fun close() {
        vault.close()
        main.close()
    }

    @Test
    fun lockedWritesApplyExactlyOnceAfterUnlock() =
        runBlocking {
            val pair = keyring.ensure(PASSWORD)
            InboxPublicKeys.publish(main, BUDGET, pair)
            val publicKey = checkNotNull(InboxPublicKeys.read(main, BUDGET))
            val first = inbox.seal(publicKey, "first".encodeToByteArray())
            val second = inbox.seal(publicKey, "second".encodeToByteArray())
            assertFalse(file.lines.joinToString().contains("first"))

            val seen = mutableListOf<String>()
            assertEquals(InboxDrain(2, emptyList()), inbox.addAll(keyring) { seen += it.payload.decodeToString() })
            assertEquals(listOf("first", "second"), seen)
            assertTrue(keyring.isApplied(first) && keyring.isApplied(second))
            assertEquals(InboxDrain(0, emptyList()), inbox.addAll(keyring) { seen += "again" })
            assertEquals(2, seen.size)
        }

    @Test
    fun aKillBetweenApplyAndMarkHandsTheSameEntryBackOnce() =
        runBlocking {
            val entry = inbox.seal(keyring.ensure(PASSWORD).publicKey, "kept".encodeToByteArray())
            assertFailsWith<IllegalStateException> { inbox.addAll(keyring) { error("killed") } }
            assertEquals(1, file.lines.size)

            val delivered = mutableListOf<String>()
            inbox.addAll(keyring) { delivered += it.entryId }
            assertEquals(listOf(entry), delivered)

            val marked = inbox.seal(keyring.ensure(PASSWORD).publicKey, "marked".encodeToByteArray())
            keyring.markApplied(marked)
            assertEquals(InboxDrain(0, emptyList()), inbox.addAll(keyring) { delivered += it.entryId })
            assertEquals(listOf(entry), delivered)
            assertTrue(file.lines.isEmpty())
        }

    @Test
    fun undoTakesAnEntryBackBeforeItsApplied() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            val undone = inbox.seal(publicKey, "undone".encodeToByteArray())
            val kept = inbox.seal(publicKey, "kept".encodeToByteArray())

            assertTrue(inbox.withdraw(undone))
            assertFalse(inbox.withdraw(undone))
            assertFalse(inbox.withdraw(SealedBox.newEntryId()))
            val seen = mutableListOf<String>()
            assertEquals(InboxDrain(1, emptyList()), inbox.addAll(keyring) { seen += it.entryId })
            assertEquals(listOf(kept), seen)
            assertFalse(inbox.withdraw(kept))
        }

    @Test
    fun entriesSealedBeforeAPasswordChangeStillOpenFirst() =
        runBlocking {
            val before = keyring.ensure(PASSWORD)
            assertEquals(before.keyId, keyring.ensure(PASSWORD).keyId)
            inbox.seal(before.publicKey, "old".encodeToByteArray())
            val after = keyring.ensure("new password")
            assertNotEquals(before.keyId, after.keyId)
            inbox.seal(after.publicKey, "new".encodeToByteArray())

            val seen = mutableListOf<String>()
            inbox.addAll(keyring) { seen += it.payload.decodeToString() }
            assertEquals(listOf("old", "new"), seen)
            repeat(5) { keyring.ensure("password $it") }
            assertEquals(4, keyring.keys().size)
            assertFalse(before.keyId in keyring.keys().map { it.keyId })
        }

    @Test
    fun aDeviceThatGainsMlKemMakesAHybridPairAndOldEntriesStillOpen() =
        runBlocking {
            val before = InboxKeyring(vault, BUDGET, null).ensure(PASSWORD)
            assertFalse(before.isHybrid)
            SealedInbox(file, BUDGET, null).seal(before.publicKey, "p384".encodeToByteArray())
            assertEquals(SealedBox.P384_VERSION, sealedLines().single()[0])

            val after = keyring.ensure(PASSWORD)
            assertTrue(after.isHybrid)
            assertNotEquals(before.keyId, after.keyId)
            assertEquals(after.keyId, keyring.ensure(PASSWORD).keyId)
            assertEquals(after.keyId, InboxKeyring(vault, BUDGET, null).ensure(PASSWORD).keyId)
            assertContentEquals(after.mlKemPrivateKey, keyring.keys().last().mlKemPrivateKey)
            inbox.seal(after.publicKey, "hybrid".encodeToByteArray())
            assertEquals(SealedBox.HYBRID_VERSION, sealedLines().last()[0])

            val seen = mutableListOf<String>()
            assertEquals(InboxDrain(2, emptyList()), inbox.addAll(keyring) { seen += it.payload.decodeToString() })
            assertEquals(listOf("p384", "hybrid"), seen)
        }

    @Test
    fun hybridEntriesWaitUntilMlKemIsInstalled() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            val p384 = SealedInbox(file, BUDGET, null).seal(publicKey, "p384".encodeToByteArray())
            inbox.seal(publicKey, "hybrid".encodeToByteArray())

            val seen = mutableListOf<String>()
            val early = SealedInbox(file, BUDGET, null)
            assertEquals(
                InboxDrain(1, emptyList()),
                early.addAll(InboxKeyring(vault, BUDGET, null)) { seen += it.payload.decodeToString() },
            )
            assertEquals(1, file.lines.size)
            assertTrue(keyring.isApplied(p384))

            assertEquals(InboxDrain(1, emptyList()), inbox.addAll(keyring) { seen += it.payload.decodeToString() })
            assertEquals(listOf("p384", "hybrid"), seen)
            assertTrue(file.lines.isEmpty())
        }

    @Test
    fun aRefusedEntryStaysWhileTheOthersLeave() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            val bad = inbox.seal(publicKey, "bad".encodeToByteArray())
            val good = inbox.seal(publicKey, "good".encodeToByteArray())
            val undone = inbox.seal(publicKey, "undone".encodeToByteArray())
            inbox.withdraw(undone)
            assertEquals(2, inbox.waitingCount())

            assertEquals(InboxDrain(1, emptyList()), inbox.drain(keyring) { entry, _ -> entry.entryId == good })
            assertEquals(1, file.lines.size)
            assertEquals(1, inbox.waitingCount())
            assertFalse(keyring.isApplied(bad))
            assertEquals(InboxDrain(1, emptyList()), inbox.drain(keyring) { entry, _ -> entry.entryId == bad })
            assertTrue(file.lines.isEmpty())
        }

    @Test
    fun anEntrySealedWhileTheInboxIsOpenIsKept() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            inbox.seal(publicKey, "first".encodeToByteArray())
            // Another process appends past this one's lock.
            inbox.drain(keyring) { _, line ->
                file.append(line + "later")
                true
            }
            assertEquals(1, file.lines.size)
            assertTrue(file.lines.single().endsWith("later"))
        }

    @Test
    fun aRewriteThatFailsLosesAndDoublesNothing() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            inbox.seal(publicKey, "added".encodeToByteArray())
            inbox.seal(publicKey, "kept".encodeToByteArray())
            val seen = mutableListOf<String>()
            val apply: suspend (OpenedEntry, String) -> Boolean = { entry, _ ->
                val text = entry.payload.decodeToString()
                seen += text
                text == "added"
            }
            file.failing = true
            assertFailsWith<IllegalStateException> { inbox.drain(keyring, apply) }
            assertEquals(2, file.lines.size)

            file.failing = false
            inbox.drain(keyring, apply)
            assertEquals(listOf("added", "kept", "kept"), seen)
            assertEquals(1, file.lines.size)
        }

    @Test
    fun keysThatWaitingEntriesNeedAreNeverDropped() =
        runBlocking {
            val first = keyring.ensure(PASSWORD)
            inbox.seal(first.publicKey, "waiting".encodeToByteArray())
            repeat(6) { keyring.ensure("password $it", inbox.keyIds()) }

            assertTrue(first.keyId in keyring.keys().map { it.keyId })
            assertEquals(5, keyring.keys().size)
            val seen = mutableListOf<String>()
            inbox.addAll(keyring) { seen += it.payload.decodeToString() }
            assertEquals(listOf("waiting"), seen)
        }

    @Test
    fun aReplacementVaultGetsTheKeysAndEachReportIsMadeOnce() =
        runBlocking {
            val pair = keyring.ensure(PASSWORD)
            keyring.markApplied("done")
            assertEquals(2, keyring.report(listOf("a", "b")))
            assertEquals(0, keyring.report(listOf("a")))

            val copy = InboxKeyring(main, BUDGET)
            keyring.copyTo(main)
            assertEquals(listOf(pair.keyId), copy.keys().map { it.keyId })
            assertTrue(copy.isApplied("done"))
            assertEquals(1, copy.report(listOf("a", "c")))
        }

    @Test
    fun aMoveStoppedAnywhereNeitherLosesNorDoublesAnEntry() =
        runBlocking {
            for (stop in listOf("before the copy", "after the copy", "before leaving the old inbox")) {
                val source = MemoryInboxFile()
                val target = MemoryInboxFile()
                val old = SealedInbox(source, BUDGET)
                val next = SealedInbox(target, "next")
                val oldKeys = InboxKeyring(database(), BUDGET)
                val newKeys = InboxKeyring(database(), "next")
                val id = old.seal(oldKeys.ensure(PASSWORD).publicKey, "moved".encodeToByteArray())
                val publicKey = newKeys.ensure(PASSWORD).publicKey

                target.failing = stop == "before the copy"
                target.failingAfterAppend = stop == "after the copy"
                source.failing = stop == "before leaving the old inbox"
                assertFailsWith<IllegalStateException>(stop) { old.moveTo(next, publicKey, oldKeys) }
                assertEquals(1, source.lines.size, stop)

                target.failing = false
                target.failingAfterAppend = false
                source.failing = false
                old.moveTo(next, publicKey, oldKeys)
                assertTrue(source.lines.isEmpty(), stop)
                assertEquals(1, target.lines.size, stop)
                val seen = mutableListOf<String>()
                next.addAll(newKeys) { seen += it.entryId }
                assertEquals(listOf(id), seen, stop)
            }
        }

    @Test
    fun anEntryAddedBetweenTwoTriesOfAMoveIsNotAddedTwice() =
        runBlocking {
            val source = MemoryInboxFile()
            val old = SealedInbox(source, "old")
            val oldKeys = InboxKeyring(database(), "old")
            old.seal(oldKeys.ensure(PASSWORD).publicKey, "moved".encodeToByteArray())
            val publicKey = keyring.ensure(PASSWORD).publicKey
            source.failing = true
            assertFailsWith<IllegalStateException> { old.moveTo(inbox, publicKey, oldKeys) }
            val seen = mutableListOf<String>()
            inbox.addAll(keyring) { seen += it.entryId }

            source.failing = false
            old.moveTo(inbox, publicKey, oldKeys)
            inbox.addAll(keyring) { seen += it.entryId }

            assertEquals(1, seen.size)
            assertTrue(source.lines.isEmpty() && file.lines.isEmpty())
        }

    @Test
    fun whatFollowsAnEmptyInboxRunsOnlyWhenNothingWaits() =
        runBlocking {
            var runs = 0
            inbox.waitingCount { runs++ }
            inbox.seal(keyring.ensure(PASSWORD).publicKey, "waits".encodeToByteArray())
            inbox.waitingCount { runs++ }
            assertEquals(1, runs)
        }

    @Test
    fun discardingEverythingEmptiesTheInbox() =
        runBlocking {
            inbox.seal(keyring.ensure(PASSWORD).publicKey, "gone".encodeToByteArray())
            inbox.discardAll()
            assertEquals(0, inbox.waitingCount())
        }

    @Test
    fun tamperedAndForeignEntriesStayUnread() =
        runBlocking {
            val publicKey = keyring.ensure(PASSWORD).publicKey
            inbox.seal(publicKey, "good".encodeToByteArray())
            inbox.seal(publicKey, "bad".encodeToByteArray())
            val sealed = Base64.decode(file.lines.removeAt(file.lines.lastIndex).removePrefix("e "))
            sealed[sealed.size - 1] = (sealed[sealed.size - 1].toInt() xor 1).toByte()
            file.append("e " + Base64.encode(sealed))
            file.append("e not base64!")
            file.append("e " + Base64.encode(byteArrayOf(9, 9, 9)))
            inbox.seal(SealedBox.newKeyPair(null).publicKey, "foreign".encodeToByteArray())
            file.append("something else")

            val seen = mutableListOf<String>()
            val drain = inbox.addAll(keyring) { seen += it.payload.decodeToString() }
            assertEquals(1, drain.applied)
            assertEquals(4, drain.unreadable.size)
            assertEquals(drain.unreadable, file.lines)
            assertEquals(4, inbox.waitingCount())
            drain.unreadable.forEach { inbox.discard(it) }
            assertEquals(0, inbox.waitingCount())
            assertEquals(listOf("good"), seen)
        }

    @Test
    fun publicKeysAreKeptInTheClearAndForgotten() =
        runBlocking {
            assertNull(InboxPublicKeys.read(main, BUDGET))
            val pair = keyring.ensure(PASSWORD)
            InboxPublicKeys.publish(main, BUDGET, pair)
            InboxPublicKeys.publish(main, BUDGET, pair)
            assertContentEquals(pair.publicKey, InboxPublicKeys.read(main, BUDGET))
            assertFalse(AppPreferencesStore(main).read().values.any { it.contains(Base64.encode(pair.privateKey)) })
            InboxPublicKeys.forget(main, BUDGET)
            assertNull(InboxPublicKeys.read(main, BUDGET))
            AppPreferencesStore(main).putValue("internal:inbox-public-key-v2:$BUDGET", "%%%")
            assertNull(InboxPublicKeys.read(main, BUDGET))
            InboxPublicKeys.publish(main, BUDGET, pair)
            InboxPublicKeys.publish(main, "budget-2", pair)
            InboxPublicKeys.forget(main, "budget-3")
            InboxPublicKeys.forgetAll(main)
            assertNull(InboxPublicKeys.read(main, BUDGET))
            assertNull(InboxPublicKeys.read(main, "budget-2"))
        }

    @Test
    fun damagedKeyringRecordsAreIgnored() =
        runBlocking {
            val store = AppPreferencesStore(vault)
            store.putValue("internal:inbox-keys-v2:$BUDGET", "not json")
            assertTrue(keyring.keys().isEmpty())
            val key = Base64.encode(SealedBox.newKeyPair(null).publicKey)
            store.putValue(
                "internal:inbox-keys-v2:$BUDGET",
                """[1,{"public":"%%"},{"public":"$key"},{"public":"$key","private":"$key"}]""",
            )
            assertTrue(keyring.keys().isEmpty())
            store.putValue("internal:inbox-applied-v1:$BUDGET", """[{"id":1}]""")
            assertFalse(keyring.isApplied("1"))
        }

    private suspend fun SealedInbox.addAll(
        keyring: InboxKeyring,
        seen: (OpenedEntry) -> Unit,
    ) = drain(keyring) { entry, _ ->
        seen(entry)
        true
    }

    private fun sealedLines(): List<ByteArray> = file.lines.map { Base64.decode(it.removePrefix("e ")) }

    private class MemoryInboxFile : InboxFile {
        val lines = mutableListOf<String>()
        var failing = false
        var failingAfterAppend = false

        override suspend fun append(line: String) {
            check(!failing) { "killed" }
            lines += line
            check(!failingAfterAppend) { "killed" }
        }

        override suspend fun lines(): List<String> = lines.toList()

        override suspend fun remove(handled: Set<String>) {
            check(!failing) { "killed" }
            lines.removeAll(handled)
        }
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val PASSWORD = "correct horse"

        fun database(): TandemDatabase =
            openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
    }
}
