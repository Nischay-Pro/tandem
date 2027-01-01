package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CategoryDeletion
import app.tandemforactual.data.actual.GoalTemplateOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class BudgetEditOnceTest {
    private suspend fun signedIn(
        server: FakeActualServer,
        files: TempBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    private suspend fun TandemApiClient.id(
        type: String,
        name: String,
    ) = budget("group")
        .snapshot("2026-11-21")
        .records
        .first { it.type == type && it.body["name"] == JsonPrimitive(name) }
        .id

    private suspend fun TandemApiClient.assigned(category: String) = budgetMonthCopy("group", "2026-12", null)[category] ?: 0L

    private suspend fun TandemApiClient.holdsIncome(category: String): Boolean =
        budget("group")
            .snapshot("2026-11-21")
            .records
            .first { it.type == "budget-month" && it.id == "2026-11" }
            .body
            .getValue("categoryGroups")
            .jsonArray
            .flatMap { it.jsonObject.getValue("categories").jsonArray }
            .first { it.jsonObject["id"] == JsonPrimitive(category) }
            .jsonObject
            .getValue("carryover")
            .jsonPrimitive
            .boolean

    @Test
    fun disablingTheAutomaticHoldAgainLeavesAHoldTurnedOnSince(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val first = signedIn(server, files)
            val income = first.id("category", "Income")
            first.setBudgetCategoryCarryover("group", income, "2026-11", true, null, "op-on")
            assertTrue(first.holdsIncome(income))
            first.resetIncomeCarryover("group", "2026-11", null, "op-off")
            assertFalse(first.holdsIncome(income))
            first.setBudgetCategoryCarryover("group", income, "2026-11", true, null, "op-on-again")
            first.budget("group").closeNow()

            val restarted = signedIn(server, files)
            assertTrue(restarted.budgetEditApplied("group", "op-off", null))
            restarted.resetIncomeCarryover("group", "2026-11", null, "op-off")
            assertTrue(restarted.holdsIncome(income))

            restarted.resetIncomeCarryover("group", "2026-11", null, "op-off-again")
            assertFalse(restarted.holdsIncome(income))
        }

    @Test
    fun aCopyDownloadedSinceAnEditWasSentCanNotSayItWasNotMade(): Unit =
        runBlocking {
            val client = signedIn(FakeActualServer(), TempBudgetFiles())
            val groceries = client.id("category", "Groceries")

            assertNull(client.budgetEditSaved("group", "op-lost", null, 0L))
            assertEquals(false, client.budgetEditSaved("group", "op-lost", null, Long.MAX_VALUE))
            client.setBudgetCategoryAmount("group", groceries, "2026-11", 100_000, null, "op-amount")
            assertEquals(true, client.budgetEditSaved("group", "op-amount", null, 0L))
        }

    @Test
    fun aCopyTellsAnUploadedEditFromOneItOnlySaved(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server, TempBudgetFiles())
            val groceries = client.id("category", "Groceries")

            suspend fun told(operationId: String) = client.budgetCopyEdit("group", operationId, null)
            server.failUploads = true
            client.setBudgetCategoryAmount("group", groceries, "2026-11", 100_000, null, "op-amount")
            assertEquals(CopyEdit.UNSENT, told("op-amount"))
            assertEquals(CopyEdit.NOT_SAVED, told("op-never"))
            assertEquals(CopyEdit.UNKNOWN, client.budgetCopyEdit("group", "op-never", null, 0L))

            server.failUploads = false
            assertTrue(client.budgetCopyReachedActual("group", null))
            assertEquals(CopyEdit.CONFIRMED, told("op-amount"))

            // Actual having it already, sending it again needs no sync, which a budget reset since then would refuse.
            server.syncFailure = FILE_HAS_RESET
            client.setBudgetCategoryAmount("group", groceries, "2026-11", 100_000, null, "op-amount")
        }

    @Test
    fun aMoveSentAgainAfterTandemClosedMidSendIsAppliedOnce(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val first = signedIn(server, files)
            val groceries = first.id("category", "Groceries")
            val dining = first.id("category", "Dining")
            first.setBudgetCategoryAmount("group", groceries, "2026-11", 900_000, null, "op-amount")
            val diningBefore = first.assigned(dining)
            assertEquals(0, first.unsentBudgetChanges("group", null))

            server.failUploads = true
            first.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, "op-move")
            val unsent = first.unsentBudgetChanges("group", null)
            assertTrue(unsent > 0)
            first.budget("group").closeNow()

            val restarted = signedIn(server, files)
            assertTrue(restarted.budgetEditApplied("group", "op-move", null))
            assertFalse(restarted.budgetEditApplied("group", "op-never-sent", null))
            restarted.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, "op-move")
            restarted.setBudgetCategoryAmount("group", groceries, "2026-11", 900_000, null, "op-amount")
            assertEquals(899_900L, restarted.assigned(groceries))
            assertEquals(diningBefore + 100, restarted.assigned(dining))
            assertEquals(unsent, restarted.unsentBudgetChanges("group", null, sendFirst = true))

            server.failUploads = false
            assertEquals(0, restarted.unsentBudgetChanges("group", null, sendFirst = true))
            restarted.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, "op-move-again")
            assertEquals(899_800L, restarted.assigned(groceries))
        }

    @Test
    fun aMoveAppliedBeforeTheBudgetWasReplacedFailsUntilTheServerHasItAgain(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val first = signedIn(server, files)
            val groceries = first.id("category", "Groceries")
            val dining = first.id("category", "Dining")
            first.setBudgetCategoryAmount("group", groceries, "2026-11", 900_000, null, "op-amount")
            server.failUploads = true
            first.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, "op-move")
            val unsent = first.unsentBudgetChanges("group", null)
            first.budget("group").closeNow()

            val restarted = signedIn(server, files)

            suspend fun resend() = restarted.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, "op-move")
            server.failUploads = false
            mapOf(
                FILE_HAS_RESET to "file_has_reset",
                FILE_NEEDS_UPLOAD to "file_needs_upload",
                FILE_NOT_FOUND to "budget_unavailable",
            ).forEach { (reason, code) ->
                server.syncFailure = reason
                assertEquals(code, assertFailsWith<TandemApiException> { resend() }.errorCode)
            }
            assertTrue(restarted.budgetEditApplied("group", "op-move", null))
            assertEquals(unsent, restarted.unsentBudgetChanges("group", null, sendFirst = true))
            assertFailsWith<TandemApiException> { restarted.budgetCopyReachedActual("group", null) }

            server.syncFailure = null
            server.unreachableHosts += "budget.example"
            resend()
            assertEquals(unsent, restarted.unsentBudgetChanges("group", null))

            server.unreachableHosts.clear()
            resend()
            assertEquals(899_900L, restarted.assigned(groceries))
            assertEquals(0, restarted.unsentBudgetChanges("group", null))
            assertTrue(restarted.budgetCopyReachedActual("group", null))
        }

    @Test
    fun aResetBetweenApplyingAnEditAndUploadingItFailsOnlyAnEditThatCanBeSentAgain(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = signedIn(server, TempBudgetFiles())
            val groceries = client.id("category", "Groceries")
            client.setBudgetCategoryAmount("group", groceries, "2026-11", 100_000, null, "op-first")

            server.uploadFailure = FILE_HAS_RESET
            client.setBudgetCategoryAmount("group", groceries, "2026-11", 200_000, null)
            assertEquals(200_000L, client.assigned(groceries))
            server.uploadFailure = null
            assertEquals(0, client.unsentBudgetChanges("group", null, sendFirst = true))

            server.uploadFailure = FILE_HAS_RESET
            val failure =
                assertFailsWith<TandemApiException> {
                    client.setBudgetCategoryAmount("group", groceries, "2026-11", 300_000, null, "op-reset")
                }
            assertEquals("file_has_reset", failure.errorCode)
            assertTrue(client.budgetEditApplied("group", "op-reset", null))
            assertEquals(300_000L, client.assigned(groceries))
        }

    @Test
    fun eachEditSentAgainReturnsItsFirstOutcome(): Unit =
        runBlocking {
            val client = signedIn(FakeActualServer(), TempBudgetFiles())
            val checking = client.id("account", "Checking")
            val dining = client.id("category", "Dining")
            val group = client.createBudgetCategoryGroup("group", "Travel", false, null, "op-group")
            assertEquals(group, client.createBudgetCategoryGroup("group", "Travel", false, null, "op-group"))
            val flights = client.createBudgetCategory("group", group, "Flights", null, "op-category")
            assertEquals(flights, client.createBudgetCategory("group", group, "Flights", null, "op-category"))
            val payee = client.createBudgetPayee("group", "Bakery", null, "op-payee")
            assertEquals(payee, client.createBudgetPayee("group", "Bakery", null, "op-payee"))
            val wallet = client.createBudgetAccount("group", "Wallet", false, null, null, "op-account")
            assertEquals(wallet, client.createBudgetAccount("group", "Wallet", false, null, null, "op-account"))

            val deletion = client.deleteBudgetCategory("group", flights, null, null, "op-delete")
            assertEquals(deletion, client.deleteBudgetCategory("group", flights, null, null, "op-delete"))

            client.setBudgetCategoryNote("group", dining, "#template 25", null, "op-note")
            val templates = client.applyBudgetGoalTemplates("group", "2027-03", false, null, emptySet(), null, "op-templates")
            val again = client.applyBudgetGoalTemplates("group", "2027-03", false, null, emptySet(), null, "op-templates")
            assertEquals(templates.applied, again.applied)
            assertEquals(templates.errors to templates.warnings, again.errors to again.warnings)

            val statement = listOf(StatementImportItem("2026-11-20", -1_234, "corner shop", "first", "stmt-1"))
            val summary = StatementImportSummary(1, 0, 0)
            assertEquals(summary, client.importBudgetAccountTransactions("group", checking, statement, null, "op-import"))
            assertEquals(summary, client.importBudgetAccountTransactions("group", checking, statement, null, "op-import"))
            val ledger = client.budgetAccountLedger("group", checking, "2026-11-01", "2026-11-30", null)
            assertEquals(1, ledger.count { it.importedId == "stmt-1" })
        }

    @Test
    fun outcomesReadBackAsTheyWereSaved() {
        assertNull(noOutcome(null))
        assertNull(createdId(null))
        val delete = checkNotNull(deletion("op-delete"))
        val deleted = CategoryDeletion("category", "after", "through")
        assertEquals(deleted, delete.decode(delete.encode(deleted)))
        assertNull(delete.decode(delete.encode(null)))
        val templates = checkNotNull(templatesApplied("op-templates"))
        val outcome = GoalTemplateOutcome(2, listOf("A, with comma"), emptyList(), listOf("Skipped"))
        assertEquals(outcome, templates.decode(templates.encode(outcome)))
        val import = checkNotNull(imported("op-import"))
        assertEquals(StatementImportSummary(3, 4, 0), import.decode(import.encode(StatementImportSummary(3, 4, 0))))
    }
}
