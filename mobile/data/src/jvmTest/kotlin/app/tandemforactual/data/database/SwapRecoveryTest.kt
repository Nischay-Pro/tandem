package app.tandemforactual.data.database

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SwapRecoveryTest {
    private val b = "b.sqlite"

    private fun recovered(state: Set<String>): Set<String> {
        val plan = planSwapRecovery(state)
        return state - plan.delete.toSet() - plan.restore.toSet() - plan.finish.toSet() +
            plan.restore.map { it.removeSuffix(".previous") } + plan.finish.map { it.removeSuffix(".next") }
    }

    private fun table(vararg rows: Pair<Set<String>, Set<String>>) =
        rows.forEachIndexed { index, (crashed, expected) -> assertEquals(expected, recovered(crashed), "row $index: $crashed") }

    @Test
    fun aPlainCopyWithItsWalComesBackWholeFromEveryPointOfTheSetAside() {
        val old = setOf(b, "$b-wal", "$b-shm")
        table(
            old to old,
            setOf("$b.previous", "$b-wal", "$b-shm") to old,
            setOf("$b.previous", "$b-wal.previous", "$b-shm") to old,
            setOf("$b.previous", "$b-wal.previous", "$b-shm.previous") to old,
            setOf("$b-wal", "$b-shm", "$b.previous") to old,
        )
    }

    @Test
    fun aFinishedPlainSwapLeavesOnlyTheNewDatabaseWhateverIsLeftOfTheOldOne() {
        table(
            setOf(b, "$b.previous", "$b-wal.previous", "$b-shm.previous", "$b-journal.previous") to setOf(b),
            setOf(b, "$b-wal.previous") to setOf(b),
            setOf(b, "$b-shm.previous", "$b.previous") to setOf(b),
        )
    }

    @Test
    fun anEncryptedCopyComesBackWithItsKeyInfoAndANewOneNeverGetsTheOldKeyInfo() {
        val old = setOf("$b.sealed", "$b.key")
        table(
            setOf("$b.sealed.previous", "$b.key") to old,
            setOf("$b.sealed.previous", "$b.key.previous") to old,
            setOf("$b.sealed", "$b.sealed.previous", "$b.key.previous") to setOf("$b.sealed"),
            setOf("$b.sealed", "$b.key", "$b.sealed.previous", "$b.key.previous") to old,
            setOf("$b.sealed", "$b.key", "$b.sealed-wal.previous") to old,
        )
    }

    @Test
    fun anInterruptedEncryptedSwapLeavesEitherTheOldCopyWithItsKeyOrTheNewOneWithItsOwn() {
        val old = setOf("$b.sealed", "$b.key")
        table(
            setOf("$b.sealed.previous", "$b.key.previous", "$b.sealed.new") to old,
            setOf("$b.sealed.previous", "$b.key.previous", "$b.sealed.new-wal", "$b.key.next") to old,
            setOf("$b.sealed.previous", "$b.key.previous", "$b.key.next") to old,
            setOf("$b.sealed", "$b.sealed.previous", "$b.key.previous", "$b.key.next") to old,
            setOf("$b.sealed", "$b.key", "$b.sealed.previous", "$b.key.previous") to old,
            setOf(b, "$b.key.next") to setOf(b),
            setOf("$b.sealed", "$b.key.next") to old,
            setOf("$b.sealed", "$b.key", "$b.key.next") to old,
            setOf("$b.sealed", "$b.key", "$b.key.next.new", "$b.key.next.bak") to old,
            setOf("$b.sealed.previous", "$b.key.previous", "$b.key.next.new") to old,
        )
    }

    @Test
    fun aChangeBetweenPlainAndEncryptedNeverMixesTheTwoCopies() {
        table(
            setOf("$b.sealed", "$b.key", b + ".previous", "$b-wal.previous") to setOf("$b.sealed", "$b.key"),
            setOf(b, "$b.sealed.previous", "$b.key.previous") to setOf(b),
        )
    }

    @Test
    fun budgetsAreDecidedOneByOneAndTheMainFileIsRestoredLast() {
        val both =
            setOf(b, "$b.previous", "c.sqlite.previous", "c.sqlite-wal.previous", "c.sqlite.sealed.previous", "c.sqlite.key.previous")
        assertEquals(setOf(b, "c.sqlite", "c.sqlite-wal", "c.sqlite.sealed", "c.sqlite.key"), recovered(both))
        val restore = planSwapRecovery(both).restore
        assertTrue(restore.indexOf("c.sqlite.previous") > restore.indexOf("c.sqlite-wal.previous"))
        assertTrue(restore.indexOf("c.sqlite.sealed.previous") > restore.indexOf("c.sqlite.key.previous"))
        assertEquals(emptyList(), planSwapRecovery(setOf(b, "other.txt", "x.previous")).restore)
    }
}
