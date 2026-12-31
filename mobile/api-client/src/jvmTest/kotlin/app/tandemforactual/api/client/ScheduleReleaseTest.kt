package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ShortMonths
import app.tandemforactual.data.actual.create
import app.tandemforactual.data.actual.post
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** How schedule dates learn the Actual release of the server: from the server, and from the budget when it can't say. */
class ScheduleReleaseTest {
    private suspend fun signedIn(
        server: FakeActualServer,
        files: TempBudgetFiles = TempBudgetFiles(),
    ): TandemApiClient =
        TandemApiClient(http = server.http, budgetFiles = files, today = { TODAY }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun ActualDirectBudget.remembered() =
        locked { db.first("SELECT value FROM tandem_prefs WHERE id = 'actualRelease'")?.get("value") }

    @Test
    fun theServersReleaseDecidesTheRuleAndTheBudgetRemembersIt(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { actualVersion = "27.1.0" }
            val phone = signedIn(server)
            val budget = phone.budget("group")
            assertNull(budget.db.shortMonths)
            budget.refreshProjection(TODAY)
            assertEquals(ShortMonths.LAST_DAY, budget.db.shortMonths)
            assertTrue(budget.db.percentSplitsAddUp)
            assertEquals("27.1.0", budget.remembered())

            server.actualVersion = "26.12.3"
            phone.readServerVersions()
            budget.refreshProjection(TODAY)
            assertEquals(ShortMonths.SKIP, budget.db.shortMonths)
            assertFalse(budget.db.percentSplitsAddUp)
            assertEquals("26.12.0", budget.remembered())
            phone.close()
        }

    @Test
    fun aBudgetOpenedWithoutHearingFromTheServerUsesTheReleaseItRemembered(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { actualVersion = "27.1.0" }
            val files = TempBudgetFiles()
            val first = signedIn(server, files)
            first.budget("group").refreshProjection(TODAY)

            server.versionHidden = true
            val second = signedIn(server, files)
            assertNull(second.requireServer().knownReleaseOrNull)
            val budget = second.budget("group")
            budget.snapshot(TODAY)
            assertEquals(ShortMonths.LAST_DAY, budget.db.shortMonths)
            assertEquals(ActualRelease.ACTUAL_27_1, ActualRelease.of(budget.remembered() as String))
            second.close()
            first.close()
        }

    @Test
    fun aBudgetThatNeverHeardFromAServerLeavesTheReleaseUnknown(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { versionHidden = true }
            val phone = signedIn(server)
            val budget = phone.budget("group")
            budget.snapshot(TODAY)
            assertNull(budget.db.shortMonths)
            assertEquals(ActualRelease.newest.percentSplitsAddUp, budget.db.percentSplitsAddUp)
            assertNull(budget.remembered())
            assertEquals(ActualRelease.newest, phone.requireServer().knownRelease)
            assertEquals(ActualRelease.newest, phone.requireServer().actualRelease())
            phone.close()
        }

    @Test
    fun theScreensFollowTheOpenBudgetsRuleWithoutWaitingForItsLock(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { actualVersion = "27.1.0" }
            val phone = signedIn(server)
            assertNull(phone.releaseByBudget.value["group"])
            val budget = phone.budget("group")
            assertEquals(mapOf<String, ActualRelease?>("group" to null), phone.releaseByBudget.value)
            val seen = async(Dispatchers.Default) { phone.releaseByBudget.first { it["group"] == ActualRelease.ACTUAL_27_1 } }
            budget.refreshProjection(TODAY)
            assertEquals(ActualRelease.ACTUAL_27_1, seen.await()["group"])
            budget.locked {
                assertEquals(ActualRelease.ACTUAL_27_1, phone.releaseByBudget.value["group"])
            }
            phone.close()
        }

    @Test
    fun aPostWhileTheServerCannotBeReadFollowsTheReleaseTheBudgetRemembers(): Unit =
        runBlocking {
            val server = FakeActualServer().apply { actualVersion = "26.11.0" }
            val files = TempBudgetFiles()
            val first = signedIn(server, files)
            first.budget("group").also { it.refreshProjection(TODAY) }.createBill("rent", TODAY)

            server.versionHidden = true
            val second = signedIn(server, files)
            val budget = second.budget("group")
            val (due, after) =
                budget.edit(TODAY, null) {
                    val due = checkNotNull(it.schedules.nextDate("rent"))
                    it.schedules.post("rent", due, 0, null)
                    due to it.schedules.nextDate("rent")
                }
            assertNull(second.requireServer().knownReleaseOrNull)
            assertEquals(due, after)
            second.close()
            first.close()
        }

    private fun schedule(start: String) =
        buildJsonObject {
            put("frequency", "monthly")
            put("start", start)
            put("interval", 1)
            put("patterns", JsonArray(emptyList()))
            put("skipWeekend", false)
            put("weekendSolveMode", "after")
            put("endMode", "never")
        }

    private suspend fun ActualDirectBudget.createBill(
        id: String,
        today: String,
    ): String? {
        val account = snapshot(TODAY).records.first { it.type == "account" }.id
        return edit(today, null) {
            it.schedules.create(
                id,
                buildJsonObject {
                    put("accountId", account)
                    put("amountOp", "isapprox")
                    put("amountMinor", -4_321)
                    put("name", id)
                    put("date", schedule("2026-01-31"))
                },
            )
            it.schedules.nextDate(id)
        }
    }

    private suspend fun ActualDirectBudget.markOfBill(id: String) =
        ShortMonths.markedIn(snapshot(TODAY).records.first { it.type == "schedule" && it.id == id }.body["date"])

    @Test
    fun budgetsOnDifferentServersKeepTheirOwnRuleWhileTheOtherSyncsAndEdits(): Unit =
        runBlocking {
            val old = FakeActualServer().apply { actualVersion = "26.12.0" }
            val new = FakeActualServer().apply { actualVersion = "27.1.0" }
            val oldClient = signedIn(old)
            val newClient = signedIn(new)
            val a = oldClient.budget("group").also { it.refreshProjection(TODAY) }
            val b = newClient.budget("group").also { it.refreshProjection(TODAY) }
            for (round in 0 until 3) {
                withContext(Dispatchers.Default) {
                    val syncs = async { repeat(3) { b.sync() } }
                    val editA = async { a.createBill("a$round", "2026-02-10") }
                    val syncsA = async { repeat(3) { a.sync() } }
                    val editB = async { b.createBill("b$round", "2026-02-10") }
                    syncs.await()
                    syncsA.await()
                    assertEquals("2026-03-31", editA.await())
                    assertEquals("2026-02-28", editB.await())
                }
                assertEquals(ShortMonths.SKIP, a.markOfBill("a$round"))
                assertEquals(ShortMonths.LAST_DAY, b.markOfBill("b$round"))
                b.sync()
                assertEquals(ShortMonths.SKIP, a.markOfBill("a$round"))
            }
            oldClient.close()
            newClient.close()
        }

    private companion object {
        const val TODAY = "2026-11-21"
    }
}
