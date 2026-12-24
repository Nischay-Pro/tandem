package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.RemoteBudgetSnapshotPage
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private const val TODAY = "2026-11-21"
private const val SEEDS = 200
private const val STEPS = 14
private const val PAGE = 5

class StagedProjectionTest {
    private suspend fun signedIn(): Pair<TandemApiClient, ActualDirectBudget> {
        val server = FakeActualServer()
        val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
        client.signInWithPassword("https://budget.example", "test", "Phone")
        return client to client.budget("group").also { it.refreshProjection(TODAY) }
    }

    private fun served(budget: ActualDirectBudget) =
        budget.db.query("SELECT type, id, revision FROM tandem_projection").associate {
            (it["type"] as String to it["id"] as String) to it["revision"] as String
        }

    private suspend fun actual(budget: ActualDirectBudget) = budget.snapshot(TODAY).records.associate { (it.type to it.id) to it.revision }

    private suspend fun serveEverything(client: TandemApiClient): Map<Pair<String, String>, String> {
        DirectBudgetSyncRemote(client).readSnapshot("group", null)
        return served(client.budget("group"))
    }

    @Test
    fun aStageThatIsNotTheRefreshsOwnIsNeverReadOrAdopted(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            val before = serveEverything(client)
            assertTrue(before.isNotEmpty())
            val stale = checkNotNull(budget.refreshProjection(TODAY, null))
            val current = checkNotNull(budget.refreshProjection(TODAY, null))

            assertNull(budget.takeChanges(stale, 100))
            assertNull(budget.stagedPage(stale, null, null, 10, first = true))
            assertEquals(before, served(budget))
            assertEquals(current.token, budget.locked { budget.stage().owner() })

            assertNotNull(budget.stagedPage(current, null, null, 10, first = true))
        }

    @Test
    fun aMissingStageIsNeverTakenForDeletedRecords(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            val before = serveEverything(client)
            val own = checkNotNull(budget.refreshProjection(TODAY, null))
            budget.locked { budget.stage().drop() }

            assertNull(budget.takeChanges(own, 100))
            assertNull(budget.stagedPage(own, null, null, 10, first = true))
            assertNull(budget.stagedPage(own, "payee", "a", 10, first = false))
            assertEquals(before, served(budget))
        }

    @Test
    fun moreChangesThanTheLimitAreNotServedAndDropTheStage(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            serveEverything(client)
            client.edit("group") {
                it.createPayee("One more")
                it.createPayee("And another")
            }
            val own = checkNotNull(budget.refreshProjection(TODAY, null))

            assertNull(budget.takeChanges(own, 1))

            assertNull(budget.locked { budget.stage().owner() })
            val again = checkNotNull(budget.refreshProjection(TODAY, null))
            assertEquals(2, budget.takeChanges(again, 2)?.size)
        }

    @Test
    fun theWholeSnapshotEqualsTheSnapshotReadInPages(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            val paged = DirectBudgetSyncRemote(client, PAGE, 1).readSnapshot("group", null)
            val whole = DirectBudgetSyncRemote(client).readSnapshot("group", null)

            assertTrue(paged.records.size > PAGE)
            assertEquals(whole.records.map { it.recordType to it.recordId }, paged.records.map { it.recordType to it.recordId })
            assertEquals(actual(budget), paged.records.associate { (it.recordType to it.recordId) to it.revision })
        }

    @Test
    fun moreChangesThanTheFeedAllowsResetTheCache(): Unit =
        runBlocking {
            val (client, _) = signedIn()
            val remote = DirectBudgetSyncRemote(client, PAGE, 1)
            val all = remote.readSnapshot("group", null)
            client.edit("group") {
                it.createPayee("One more")
                it.createPayee("And another")
            }

            val found = remote.readChanges("group", all.generation, all.cursor, null, null)

            assertTrue(found.resetRequired)
            assertTrue(found.changes.isEmpty())
            assertEquals(all.records.size, served(client.budget("group")).size)
        }

    @Test
    fun anOwnerWithoutATableIsNeverTakenForDeletedRecords(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            val before = serveEverything(client)
            val own = checkNotNull(budget.refreshProjection(TODAY, null))
            budget.db.execute("DROP TABLE tandem_stage")

            assertNull(budget.takeChanges(own, 100))
            assertEquals(before, served(budget))
            assertNull(budget.locked { budget.stage().owner() })
        }

    @Test
    fun aStageRefilledBetweenPagesRestartsTheSnapshotInsteadOfEndingIt(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            val remote = DirectBudgetSyncRemote(client)
            val first = remote.readSnapshotPage("group", null, null, null, null, PAGE, null)
            assertTrue(first.hasMore)
            budget.refreshProjection(TODAY, null)

            val next = remote.readSnapshotPage("group", first.generation, first.cursor, first.nextAfterType, first.nextAfterId, PAGE, null)

            assertTrue(next.resetRequired)
            assertTrue(next.records.isEmpty())
            assertTrue(served(budget).isNotEmpty())
        }

    private class Interleaving(
        val client: TandemApiClient,
        val budget: ActualDirectBudget,
        val seed: Int,
    ) {
        val first = DirectBudgetSyncRemote(client)
        val second = DirectBudgetSyncRemote(client)
        var last: RemoteBudgetSnapshotPage? = null
        var expected = emptyMap<Pair<String, String>, String>()
        val read = mutableMapOf<Pair<String, String>, String>()
        var mirror: MutableMap<Pair<String, String>, String>? = null
        var cursor = ""
        var generation = ""
    }

    private suspend fun Interleaving.pageStep() {
        val prev = last?.takeIf { it.hasMore }
        if (prev == null) {
            expected = actual(budget)
            read.clear()
        }
        val page =
            first.readSnapshotPage("group", prev?.generation, prev?.cursor, prev?.nextAfterType, prev?.nextAfterId, PAGE, null)
        last = page.takeUnless { it.resetRequired }
        if (!page.resetRequired) {
            page.records.forEach { read[it.recordType to it.recordId] = it.revision }
            if (!page.hasMore) assertEquals(expected, read, "seed $seed")
        }
    }

    private suspend fun Interleaving.changesStep() {
        val m = mirror
        val found = if (m == null) null else second.readChanges("group", generation, cursor, null, null)
        if (m == null || found == null || found.resetRequired) {
            val all = second.readSnapshot("group", null)
            mirror = all.records.associate { (it.recordType to it.recordId) to it.revision }.toMutableMap()
            cursor = all.cursor
            generation = all.generation
        } else {
            found.changes.forEach {
                when (it) {
                    is BudgetChange.Upsert -> m[it.recordType to it.recordId] = it.record.revision
                    is BudgetChange.Delete -> m.remove(it.recordType to it.recordId)
                }
            }
            cursor = found.nextCursor
            assertEquals(actual(budget), m, "seed $seed")
        }
    }

    @Test
    fun twoRefreshesInterleavedInAnyOrderNeverLoseOrInventRecords(): Unit =
        runBlocking {
            val (client, budget) = signedIn()
            var edits = 0
            repeat(SEEDS) { seed ->
                val random = Random(seed)
                val state = Interleaving(client, budget, seed)
                repeat(STEPS) {
                    when (random.nextInt(3)) {
                        0 -> state.pageStep()
                        1 -> state.changesStep()
                        else -> client.edit("group") { it.createPayee("Payee ${edits++}") }
                    }
                    assertTrue(served(budget).isNotEmpty(), "seed $seed")
                }
            }
        }
}
