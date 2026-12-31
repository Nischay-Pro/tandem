package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.actual.create
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Goal templates follow the release the budget remembers while the server's version can't be read. */
class GoalTemplateReleaseTest {
    private class Seen(
        val preview: Long,
        val applied: Long,
        val goal: Long?,
        val statusGoal: Long?,
        val problems: Int,
    )

    private suspend fun signedIn(
        server: FakeActualServer,
        files: TempBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { TODAY }).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    /**
     * Rent due monthly from December 1, paid 17 days before that. Then the server's version can't be read, and a phone
     * that only has what the budget remembers previews, applies and reports December.
     */
    private suspend fun december(version: String?): Seen {
        val server = FakeActualServer()
        if (version == null) server.versionHidden = true else server.actualVersion = version
        val files = TempBudgetFiles()
        val first = signedIn(server, files)
        val budget = first.budget("group").also { it.refreshProjection(TODAY) }
        val group = first.createBudgetCategoryGroup("group", "Home", false, null)
        val rent = first.createBudgetCategory("group", group, "Flat", null)
        first.setBudgetCategoryNote("group", rent, "#template schedule Flat rent", null)
        val account =
            budget
                .snapshot(TODAY)
                .records
                .first { it.type == "account" && it.body["offbudget"] != JsonPrimitive(true) }
                .id
        budget.edit(TODAY, null) {
            it.schedules.create("flat-rent", bill(account))
            ActualTransactions(budget.writer).addTransactions(
                account,
                listOf(mapOf("date" to "2026-11-14", "amount" to -10_000L, "category" to rent, "schedule" to "flat-rent")),
                runTransfers = false,
                runRules = false,
            )
        }

        server.versionHidden = true
        val second = signedIn(server, files)
        val preview = second.previewBudgetGoalTemplates("group", MONTH, false, listOf(rent), emptySet(), null)
        val problems = second.checkBudgetGoalTemplates("group", null, mapOf(rent to "#template average 4 weeks on Friday"))
        second.applyBudgetGoalTemplates("group", MONTH, false, listOf(rent), emptySet(), null)
        val status = second.budgetGoalTemplateStatus("group", MONTH, rent, null)
        val row = second.budget("group").db.first("SELECT amount FROM zero_budgets WHERE month = 202612 AND category = ?", rent)
        val applied = row?.get("amount") as Long? ?: 0L
        val value = preview.values.single()
        second.close()
        first.close()
        return Seen(value.budgeted, applied, value.goal, status.goal, problems.size)
    }

    private fun bill(account: String) =
        buildJsonObject {
            put("accountId", account)
            put("amountOp", "is")
            put("amountMinor", -10_000)
            put("name", "Flat rent")
            put(
                "date",
                buildJsonObject {
                    put("frequency", "monthly")
                    put("start", "2026-12-01")
                    put("interval", 1)
                    put("patterns", JsonArray(emptyList()))
                    put("skipWeekend", false)
                    put("weekendSolveMode", "after")
                    put("endMode", "never")
                },
            )
        }

    private fun assertDecember(
        version: String?,
        budgeted: Long,
        problems: Int,
    ) = runBlocking {
        val seen = december(version)
        assertEquals(listOf(budgeted, budgeted), listOf(seen.preview, seen.applied), "budgeted on $version")
        assertEquals(seen.goal, seen.statusGoal, "goal on $version")
        assertEquals(problems, seen.problems, "weekly averages on $version")
    }

    @Test
    fun aRemembered26_11BudgetKeepsItsTemplates(): Unit = run { assertDecember("26.11.0", 10_000, problems = 1) }

    @Test
    fun aRemembered26_12BudgetCountsTheEarlyPayment(): Unit = run { assertDecember("26.12.0", 5_000, problems = 0) }

    @Test
    fun aRemembered27_1BudgetIgnoresThePaymentThatIsTooEarly(): Unit = run { assertDecember("27.1.0", 10_000, problems = 0) }

    @Test
    fun aBudgetThatNeverHeardAReleaseFollowsTheNewestAnnouncedOne(): Unit =
        run {
            val newest = ActualRelease.newest
            assertDecember(null, if (newest.tooEarlyPaymentsIgnored) 10_000 else 5_000, problems = 0)
        }

    private companion object {
        const val TODAY = "2026-11-21"
        const val MONTH = "2026-12"
    }
}
