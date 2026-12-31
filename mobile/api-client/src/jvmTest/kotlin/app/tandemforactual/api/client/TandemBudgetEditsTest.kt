package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.ActualSnapshot
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.data.actual.SCHEDULE_POST_DATE_FIELD
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.data.regions.global.bank.BankProviderAccount
import app.tandemforactual.data.regions.us.bank.simplefin.SimpleFin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class TandemBudgetEditsTest {
    private val url = "https://budget.example"

    private fun client(
        server: FakeActualServer,
        files: TempBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })

    @Test
    fun opensBudgetsAndEditsThem(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = client(server, files)
            client.signInWithPassword(url, "test", "Phone")
            opensLockedBudgets(server, files, client)
            val budget = client.budget("group")
            assertEquals(budget, client.budget("group"))
            budget.sync()
            val snapshot = budget.snapshot("2026-11-21")

            fun id(
                type: String,
                name: String,
            ) = snapshot.records.first { it.type == type && (it.body["name"] as JsonPrimitive).content == name }.id
            val checking = id("account", "Checking")
            val groceries = id("category", "Groceries")
            val dining = id("category", "Dining")
            id("category-group", "Bills")
            val payee = editsAccountsPayeesAndTags(client, checking, groceries)
            editsCategoriesAndMonths(client, checking, groceries, dining)
            editsRules(client, budget)
            editsSchedules(client, budget, snapshot, checking, dining)
            syncsBankDownloads(server, client, checking)
            linksBankAccounts(server, client, checking)
            importsStatements(client, checking)
            readsReportsAndHistory(server, client, checking)
            retiresAndDownloadsAgain(server, files, client, payee)
        }

    private suspend fun opensLockedBudgets(
        server: FakeActualServer,
        files: TempBudgetFiles,
        client: TandemApiClient,
    ) {
        assertEquals("budget_password_required", assertFailsWith<TandemApiException> { client.budget("locked") }.errorCode)
        assertEquals("budget_password_incorrect", assertFailsWith<TandemApiException> { client.budget("locked", "nope") }.errorCode)
        val locked = client.budget("locked", "secret")
        assertEquals(32, client.budgetSecret("locked")?.size)
        assertNull(client.budgetSecret("group"))
        assertNull(client.planningTransport("locked"))
        server.extension = true
        val planning = client(server, TempBudgetFiles())
        assertNull(planning.planningTransport("group"))
        planning.signInWithPassword(url, "test", "Phone")
        assertTrue(planning.planningTransport("group") is ExtensionSyncClient)
        locked.sync()
        client.createBudgetPayee("locked", "Sealed", "secret")
        assertTrue(locked.snapshot("2026-11-21").records.any { it.type == "payee" && it.body["name"] == JsonPrimitive("Sealed") })
        locked.closeNow()
        val unlocking = client(server, files)
        unlocking.signInWithPassword(url, "test", "Phone")
        assertEquals("budget_password_incorrect", assertFailsWith<TandemApiException> { unlocking.budget("locked", "nope") }.errorCode)
        assertTrue(
            unlocking
                .budget("locked", "secret")
                .snapshot("2026-11-21")
                .records
                .any { it.body["name"] == JsonPrimitive("Sealed") },
        )
        assertEquals("budget_unavailable", assertFailsWith<TandemApiException> { client.budget("missing") }.errorCode)
    }

    /** Edits accounts, payees and tags, returning the payee later checked after downloading the budget again. */
    private suspend fun editsAccountsPayeesAndTags(
        client: TandemApiClient,
        checking: String,
        groceries: String,
    ): String {
        val wallet = client.createBudgetAccount("group", "Wallet", false, null, null)
        client.renameBudgetAccount("group", wallet, "Pocket", null)
        client.moveBudgetAccount("group", wallet, checking, null)
        client.closeBudgetAccount("group", wallet, null, null, null)
        val spare = client.createBudgetAccount("group", "Spare", false, null, null)
        client.closeBudgetAccount("group", spare, null, null, null)
        assertEquals(
            "invalid_request",
            assertFailsWith<TandemApiException> { client.reopenBudgetAccount("group", checking, null) }.errorCode,
        )
        val payee = client.createBudgetPayee("group", "Bakery", null)
        client.manageBudgetPayee("group", payee, "rename", "Bread", null, null)
        client.manageBudgetPayee("group", payee, "default-category", null, null, null, groceries)
        val other = client.createBudgetPayee("group", "Other", null)
        client.manageBudgetPayee("group", other, "merge", null, payee, null)
        val gone = client.createBudgetPayee("group", "Gone", null)
        client.manageBudgetPayee("group", gone, "delete", null, null, null)
        assertFailsWith<TandemApiException> { client.manageBudgetPayee("group", payee, "merge", null, null, null) }
        assertFailsWith<TandemApiException> { client.manageBudgetPayee("group", payee, "explode", null, null, null) }
        val tag = client.createBudgetTag("group", "food", "#690CB0", "Meals", null)
        client.saveBudgetTag("group", tag, "meals", null, null, true, null)
        assertEquals(0, client.discoverBudgetTags("group", null))
        client.deleteBudgetTag("group", tag, null)
        assertFailsWith<TandemApiException> { client.deleteBudgetTag("group", tag, null) }
        return payee
    }

    private suspend fun editsCategoriesAndMonths(
        client: TandemApiClient,
        checking: String,
        groceries: String,
        dining: String,
    ) {
        val group = client.createBudgetCategoryGroup("group", "Travel", false, null)
        val flights = client.createBudgetCategory("group", group, "Flights", null)
        client.renameBudgetCategory("group", flights, "Air", null)
        client.setBudgetCategoryNote("group", flights, "Book early", null)
        client.setBudgetCategoryGroupNote("group", group, "Trips abroad", null)
        client.setBudgetAccountNote("group", checking, "Joint account", null)
        client.setBudgetMonthNote("group", "2026-11", "Holiday month", null)
        client.manageBudgetCategory("group", flights, "hide", null, null)
        client.manageBudgetCategoryGroup("group", group, "rename", "Trips", null, null)
        client.setBudgetCategoryAmount("group", groceries, "2026-11", 50_000, null)
        client.setBudgetCategoryCarryover("group", dining, "2026-11", true, null)
        assertEquals(50_000L, client.budgetMonthCopy("group", "2026-12", null)[groceries])
        assertFalse(flights in client.budgetMonthCopy("group", "2026-12", null))
        client.copyBudgetMonth("group", "2026-12", null)
        client.applyBudgetTemplate("group", "2027-01", listOf(groceries to 1_000L), null)
        client.setBudgetCategoryNote("group", dining, "#template 25", null)
        assertEquals(emptyList(), client.checkBudgetGoalTemplates("group", null))
        assertEquals(1, client.previewBudgetGoalTemplates("group", "2027-03", false, listOf(dining), emptySet(), null).applied)
        assertEquals(1, client.applyBudgetGoalTemplates("group", "2027-03", false, null, emptySet(), null).applied)
        assertEquals(2_500L, client.budgetGoalTemplateStatus("group", "2027-03", dining, null).goal)
        assertEquals(ActualRelease.ACTUAL_26_11, client.requireServer().actualRelease())
        client.holdBudgetForNextMonth("group", "2026-11", 1_000, null)
        client.resetBudgetHold("group", "2026-11", null)
        client.resetIncomeCarryover("group", "2026-11", null)
        client.setBudgetCategoryAmount("group", groceries, "2026-11", 900_000, null)
        client.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null)
        client.moveMoneyBetweenCategories("group", "2026-11", groceries, dining, 100, null, null, "$1.00")
        client.undoMoneyMove("group", "2026-11", MovedMoney(groceries, dining, 100, 900_000, 0), null)
        client.setBudgetType("group", "tracking", null)
        client.setBudgetType("group", "envelope", null)
        val deletion = checkNotNull(client.deleteBudgetCategory("group", flights, null, null))
        client.restoreBudgetCategory("group", deletion, null)
        assertFailsWith<TandemApiException> { client.restoreBudgetCategory("group", deletion, null) }
        client.deleteBudgetCategory("group", flights, null, null)
        client.setBudgetOrder("group", buildJsonObject { put("categories", JsonArray(emptyList())) }, null, "key")
    }

    private suspend fun editsRules(
        client: TandemApiClient,
        budget: ActualDirectBudget,
    ) {
        client.createBudgetRule("group", notesRule("x", cleared = true), null)
        val rule =
            budget
                .snapshot("2026-11-21")
                .records
                .first { it.type == "rule" && it.body.toString().contains("\"cleared\"") }
                .id
        client.manageBudgetRule("group", rule, "edit", notesRule("y", cleared = false), null)
        assertFailsWith<TandemApiException> { client.manageBudgetRule("group", rule, "edit", null, null) }
        assertFailsWith<TandemApiException> { client.manageBudgetRule("group", rule, "explode", null, null) }
        client.manageBudgetRule("group", rule, "delete", null, null)
    }

    private suspend fun editsSchedules(
        client: TandemApiClient,
        budget: ActualDirectBudget,
        snapshot: ActualSnapshot,
        checking: String,
        dining: String,
    ) {
        val schedule = snapshot.records.first { it.type == "schedule" }
        client.setBudgetUpcomingLength("group", "2-week", null)
        assertEquals("2-week", budget.snapshot("2026-11-21").displaySettings.upcomingLength)
        assertFailsWith<TandemApiException> {
            client.manageBudgetRule("group", schedule.body["rule"].let { (it as JsonPrimitive).content }, "delete", null, null)
        }
        client.manageBudgetSchedule("group", schedule.id, "rename", "Rent", null)
        client.manageBudgetSchedule(
            "group",
            schedule.id,
            "edit",
            "Rent again",
            null,
            buildJsonObject {
                put("amountOp", "is")
                put("amountMinor", -1)
            },
        )
        val skipDate = nextDate(budget, schedule.id)
        client.manageBudgetSchedule("group", schedule.id, "skip", null, null, expectedNextDate = skipDate)
        client.manageBudgetSchedule("group", schedule.id, "unskip", null, null, expectedNextDate = skipDate)
        assertEquals(skipDate, nextDate(budget, schedule.id))
        client.manageBudgetSchedule("group", schedule.id, "skip", null, null, expectedNextDate = skipDate)
        val postDate = nextDate(budget, schedule.id)
        val postId = buildJsonObject { put(SCHEDULE_POST_TRANSACTION_ID_FIELD, "6f1c2a0e-0000-4000-8000-000000000001") }
        client.manageBudgetSchedule("group", schedule.id, "post", null, null, postId, expectedNextDate = postDate)
        client.manageBudgetSchedule("group", schedule.id, "unpost", null, null, postId, expectedNextDate = postDate)
        assertEquals(postDate, nextDate(budget, schedule.id))
        postsWithAnotherDateAndCompletes(client, budget, schedule.id, postDate)
        client.manageBudgetSchedule("group", schedule.id, "post", null, null, expectedNextDate = postDate, expectedPosted = 0)
        assertFailsWith<IllegalArgumentException> { client.manageBudgetSchedule("group", schedule.id, "post", null, null) }
        assertFailsWith<TandemApiException> { client.manageBudgetSchedule("group", schedule.id, "explode", null, null) }
        client.manageBudgetSchedule("group", schedule.id, "delete", null, null)
        client.manageBudgetSchedule("group", schedule.id, "restore", null, null)
        assertFailsWith<TandemApiException> { client.manageBudgetSchedule("group", schedule.id, "restore", null, null) }
        client.manageBudgetSchedule("group", schedule.id, "delete", null, null)
        assertTrue(client.discoverBudgetSchedules("group", null).all { it.payeeId.isNotEmpty() })
        client.manageBudgetSchedule(
            "group",
            "created-schedule",
            "create",
            "Gym",
            null,
            buildJsonObject {
                put("accountId", checking)
                put("amountOp", "is")
                put("amountMinor", -4_550)
                put("date", "2026-11-21")
                put("categoryId", dining)
                put("postsTransaction", true)
            },
        )
        val posted =
            budget
                .snapshot("2026-11-21")
                .records
                .filter { it.type == "transaction" && it.body["amount"] == JsonPrimitive(-4_550) }
        assertEquals(listOf(JsonPrimitive(dining)), posted.map { it.body["category"] })
    }

    private suspend fun postsWithAnotherDateAndCompletes(
        client: TandemApiClient,
        budget: ActualDirectBudget,
        id: String,
        due: String,
    ) {
        val posting =
            buildJsonObject {
                put(SCHEDULE_POST_TRANSACTION_ID_FIELD, "6f1c2a0e-0000-4000-8000-000000000002")
                put(SCHEDULE_POST_DATE_FIELD, "2026-11-20")
            }

        suspend fun records() = budget.snapshot("2026-11-21").records

        suspend fun postedDates() =
            records().filter { it.type == "transaction" && it.body["schedule"] == JsonPrimitive(id) }.map { it.body["date"] }

        suspend fun completed() = records().first { it.id == id }.body["completed"]

        client.manageBudgetSchedule("group", id, "post", null, null, posting, expectedNextDate = due)
        assertTrue(JsonPrimitive("2026-11-20") in postedDates())
        client.manageBudgetSchedule("group", id, "unpost", null, null, posting, expectedNextDate = due)
        assertFalse(JsonPrimitive("2026-11-20") in postedDates())
        assertEquals(due, nextDate(budget, id))

        client.manageBudgetSchedule("group", id, "complete", null, null)
        assertEquals(JsonPrimitive(true), completed())
        client.manageBudgetSchedule("group", id, "restart", null, null)
        assertEquals(JsonPrimitive(false), completed())
    }

    private suspend fun syncsBankDownloads(
        server: FakeActualServer,
        client: TandemApiClient,
        checking: String,
    ) {
        client.runBudgetBankSync("group", null)
        client.edit("group") { it.linkBankAccount(checking, "simpleFin", "SF-1", "org", "Credit Union") }
        server.bankDownload =
            """{"status":"ok","data":{"transactions":{"all":[{"transactionId":"sf-1","booked":true,""" +
            """"date":"2026-11-19","payeeName":"Gym",""" +
            """"transactionAmount":{"amount":"-45.50"}}]},"startingBalance":100000}}"""
        client.runBudgetBankSync("group", null)
        assertEquals(
            setOf("sf-1"),
            client.previewBudgetAccountStatementImport("group", checking, listOf("sf-1"), null).existingImportedIds,
        )
        server.bankDownload = """{"status":"ok","data":{"error_type":"ITEM_ERROR","error_code":"ITEM_LOGIN_REQUIRED"}}"""
        assertEquals("bank_sync_failed", assertFailsWith<TandemApiException> { client.runBudgetBankSync("group", null) }.errorCode)
        client.budgetLinkedAccounts("group", null).first { it.id == checking }.let { linked ->
            assertEquals("item_login_required", linked.failure)
            kotlin.test.assertNotNull(linked.lastSyncMillis)
        }
    }

    private suspend fun linksBankAccounts(
        server: FakeActualServer,
        client: TandemApiClient,
        checking: String,
    ) {
        val providers = client.bankProviderAccounts(SimpleFin, "group").accounts!!
        assertEquals(BankProviderAccount("SF-9", "Rewards Card", "Credit Union", "cu.example", "-42.10"), providers.first())
        assertEquals("org-1", providers[1].bankId)
        assertEquals("", providers[2].bankId)
        client.linkBudgetBankAccount("group", checking, SimpleFin, providers.first(), null)
        assertEquals("SF-9", client.budgetLinkedAccounts("group", null).first { it.id == checking }.providerAccountId)
        client.unlinkBudgetBankAccount("group", checking, null)
        assertEquals(0, client.budgetBankSyncInterval("group", null))
        client.setBudgetBankSyncInterval("group", 720, null)
        assertEquals(720, client.budgetBankSyncInterval("group", null))
        assertFalse(client.budgetReviewsNewBankTransactions("group", null))
        client.setBudgetReviewsNewBankTransactions("group", true, null)
        assertTrue(client.budgetReviewsNewBankTransactions("group", null))
        assertFalse(client.automaticBankSyncDue("group", null, System.currentTimeMillis(), null))
        client.linkBudgetBankAccount("group", checking, SimpleFin, providers.first(), null)
        assertTrue(client.automaticBankSyncDue("group", null, System.currentTimeMillis() + 2 * 86_400_000L, null))
        client.unlinkBudgetBankAccount("group", checking, null)
        val card = client.linkBudgetBankAccountToNewAccount("group", true, SimpleFin, providers.first(), null)
        assertEquals("SF-9", client.budgetLinkedAccounts("group", null).first { it.id == card }.providerAccountId)
        client.unlinkBudgetBankAccount("group", card, null)
        assertTrue(client.budgetLinkedAccounts("group", null).none { it.id == checking })
        server.simpleFinAccounts = """{"status":"ok","data":{"error_code":"INVALID_ACCESS_TOKEN"}}"""
        assertEquals(
            "bank_sync_failed",
            assertFailsWith<TandemApiException> { client.bankProviderAccounts(SimpleFin, "group") }.errorCode,
        )
        server.simpleFinConfigured = false
        assertEquals(BankProviderAccess(null, null), client.bankProviderAccounts(SimpleFin, "group"))
    }

    private suspend fun importsStatements(
        client: TandemApiClient,
        checking: String,
    ) {
        val statement = listOf(StatementImportItem("2026-11-20", -1_234, "corner shop", "first", "stmt-1"))
        assertEquals(0, client.previewBudgetAccountStatementImport("group", checking, listOf("stmt-1"), null).existingImportedIds.size)
        assertEquals(StatementImportSummary(1, 0, 0), client.importBudgetAccountTransactions("group", checking, statement, null))
        assertEquals(
            setOf("stmt-1"),
            client.previewBudgetAccountStatementImport("group", checking, listOf("stmt-1", "stmt-2"), null).existingImportedIds,
        )
        assertEquals(StatementImportSummary(0, 0, 0), client.importBudgetAccountTransactions("group", checking, statement, null))
        val shop = client.budgetAccountLedger("group", checking, "2026-11-01", "2026-11-30", null).single { it.importedId == "stmt-1" }
        assertEquals(-1_234, shop.amountMinor)
        val reviewed =
            listOf(
                StatementImportItem("2026-11-21", -1_234, "corner shop", null, "stmt-r1", shop.id),
                StatementImportItem("2026-11-21", -99, "kiosk", null, "stmt-r2"),
            )
        assertEquals(
            StatementImportSummary(1, 0, 0),
            client.importBudgetAccountTransactions("group", checking, reviewed, null, reviewed = true),
        )
        assertTrue(client.budgetAccountLedger("group", checking, "2026-11-21", "2026-11-21", null).any { it.importedId == "stmt-r2" })
        assertEquals(3, StatementImportPreview(setOf("a")).newRowCount(4))
    }

    private suspend fun readsReportsAndHistory(
        server: FakeActualServer,
        client: TandemApiClient,
        checking: String,
    ) {
        assertTrue(client.budgetDataHealth("group", null).isNotEmpty())
        assertEquals(client.budgetRuleDiagnostics("group", null), client.budgetRuleDiagnostics("group", null))
        assertTrue(
            client
                .previewBudgetRule(
                    "group",
                    kotlinx.serialization.json.Json
                        .parseToJsonElement(
                            """{"conditionsOp":"or","conditions":[{"op":"gt","field":"amount","type":"number","value":-100000000}]}""",
                        ).jsonObject,
                    null,
                    1,
                ).size == 1,
        )
        assertTrue(client.exportBudgetTransactions("group", "2000-01-01", "2099-12-31", null).startsWith("Date,Account"))
        assertTrue(
            client
                .budgetAccountMovements("group", listOf(checking), null)
                .getValue(checking)
                .all { it.amountMinor != 0L },
        )
        val starts = client.budgetAccountStartDates("group", listOf(checking, "missing"), null)
        assertEquals(setOf(checking), starts.keys)
        val history = client.budgetChangeHistory("group", null)
        val latest = history.changes.first()
        assertEquals(history.deviceNode, latest.node)
        assertTrue(client.undoBudgetChange("group", latest.id, null).reverted > 0)
        assertEquals(
            "change_not_found",
            assertFailsWith<TandemApiException> { client.undoBudgetChange("group", "missing", null) }.errorCode,
        )
        assertEquals(emptyList(), client.budgetTaggedPayments("group", "no-such-tag", "2000-01-01", null))
        assertTrue(server.messages.size > 300)
    }

    private suspend fun retiresAndDownloadsAgain(
        server: FakeActualServer,
        files: TempBudgetFiles,
        client: TandemApiClient,
        payee: String,
    ) {
        client.retireBudget("group")
        assertNull(files.open("group"))
        assertTrue(files.directory.listFiles()!!.any { it.name.startsWith("group-reset-") })
        client.budget("group")
        client.removeBudget("group")
        assertNull(files.open("group"))
        val redownloaded = client.budget("group")
        redownloaded.sync()
        assertTrue(redownloaded.snapshot("2026-11-21").records.any { it.type == "payee" && it.id == payee })
        redownloaded.closeNow()
        val reopened = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
        reopened.signInWithPassword(url, "test", "Phone")
        files.open("group")!!.apply { execute("DROP TABLE tandem_direct_sync") }.close()
        val healed = reopened.budget("group").also { it.sync() }
        assertTrue(healed.snapshot("2026-11-21").records.any { it.type == "payee" && it.id == payee })
    }
}

private suspend fun nextDate(
    budget: ActualDirectBudget,
    scheduleId: String,
): String =
    budget
        .snapshot("2026-11-21")
        .records
        .first { it.id == scheduleId }
        .body["next_date"]
        .let { (it as JsonPrimitive).content }

private fun notesRule(
    notesContain: String,
    cleared: Boolean,
): JsonObject =
    buildJsonObject {
        put(
            "conditions",
            JsonArray(
                listOf(
                    buildJsonObject {
                        put("field", "notes")
                        put("op", "contains")
                        put("value", notesContain)
                    },
                ),
            ),
        )
        put(
            "actions",
            JsonArray(
                listOf(
                    buildJsonObject {
                        put("field", "cleared")
                        put("op", "set")
                        put("value", cleared)
                    },
                ),
            ),
        )
    }
