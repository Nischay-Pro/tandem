package app.tandemforactual.ui.core.automation

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.NOW
import app.tandemforactual.ui.TODAY
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_error_amounts_hidden
import app.tandemforactual.ui.generated.resources.automation_error_app_locked
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class AutomationTest {
    @Test
    fun optInsGateEachKindOfCallSeparately() {
        val open = mapOf("selectedBudgetId" to BUDGET)
        assertEquals(AutomationErrorCode.WRITES_OFF, code { automationTarget(open, AutomationKind.WRITE) })
        assertEquals(AutomationErrorCode.READS_OFF, code { automationTarget(open, AutomationKind.READ) })
        val writes = open + (AutomationAccess.WRITES to "true")
        assertEquals(BUDGET, automationTarget(writes, AutomationKind.WRITE).budgetId)
        assertEquals(AutomationErrorCode.READS_OFF, code { automationTarget(writes, AutomationKind.READ) })
        val both = writes + (AutomationAccess.READS to "true")
        assertFalse(automationTarget(both, AutomationKind.READ).encrypted)
        assertEquals(AutomationErrorCode.NO_BUDGET, code { automationTarget(both - "selectedBudgetId", AutomationKind.READ) })
        val sample = both + ("selectedBudgetId" to "demo-envelope")
        assertEquals(AutomationErrorCode.NO_BUDGET, code { automationTarget(sample, AutomationKind.READ) })
        assertNull(automationNamesTarget(sample))
        val locked = both + ("readOnlyMode" to "true")
        assertEquals(AutomationErrorCode.READ_ONLY, code { automationTarget(locked, AutomationKind.WRITE) })
        assertEquals(BUDGET, automationTarget(locked, AutomationKind.READ).budgetId)
    }

    @Test
    fun readsStayClosedWhileAppLockOrHiddenAmountsAreOn() {
        val open = mapOf("selectedBudgetId" to BUDGET, AutomationAccess.READS to "true", AutomationAccess.WRITES to "true")
        val appLock = open + ("biometricLockEnabled" to "true")
        val appLockError = assertFailsWith<AutomationException> { automationTarget(appLock, AutomationKind.READ) }
        assertEquals(AutomationErrorCode.APP_LOCKED, appLockError.code)
        assertEquals(uiText(Res.string.automation_error_app_locked), appLockError.text)
        val hidden = open + ("privacyModeEnabled" to "true")
        val hiddenError = assertFailsWith<AutomationException> { automationTarget(hidden, AutomationKind.READ) }
        assertEquals(AutomationErrorCode.AMOUNTS_HIDDEN, hiddenError.code)
        assertEquals(uiText(Res.string.automation_error_amounts_hidden), hiddenError.text)
        assertEquals(BUDGET, automationTarget(appLock + hidden, AutomationKind.WRITE).budgetId)
    }

    @Test
    fun automationNotificationSummaryHidesAmountsWhenPrivacyModeIsOn() =
        runBlocking {
            val added =
                AutomatedTransaction(
                    transactionId = "tandem:privacy-test",
                    operationId = "privacy-test",
                    amountMinor = -1240,
                    payeeName = "Corner Café",
                    categoryName = "Coffee",
                    repeated = false,
                    displaySettings = null,
                )

            assertEquals("Transaction added · Corner Café · Coffee", added.notificationSummary(hideAmounts = true))
            assertTrue(added.notificationSummary(hideAmounts = false).contains("12.40"))
            assertEquals("Transaction added", added.notificationSummary(hideAmounts = true, hideNames = true))
            assertTrue(mapOf("privacyModeEnabled" to "true", "privacyMaskNames" to "true").hidesNames())
            assertFalse(mapOf("privacyMaskNames" to "true").hidesNames())
            assertFalse(mapOf("privacyModeEnabled" to "true").hidesNames())
            assertEquals(
                "Saved. It will be added when you next open Tandem.",
                added.copy(sealed = true).notificationSummary(hideAmounts = true),
            )
        }

    @Test
    fun aLockedEncryptedBudgetFailsInsteadOfAsking() =
        withDatabase { database ->
            val encrypted = AutomationTarget(BUDGET, encrypted = true)
            var opened: Pair<String, String>? = null
            val vault: suspend (String, String) -> TandemDatabase? = { id, password ->
                opened = id to password
                database
            }
            assertSame(database, automationDatabase(AutomationTarget(BUDGET, encrypted = false), database, null, vault))
            assertEquals(AutomationErrorCode.BUDGET_LOCKED, suspendCode { automationDatabase(encrypted, database, null, vault) })
            val otherKey = BackgroundBudgetKey.encode("other-budget", "secret")
            assertEquals(AutomationErrorCode.BUDGET_LOCKED, suspendCode { automationDatabase(encrypted, database, otherKey, vault) })
            assertNull(opened)
            val key = BackgroundBudgetKey.encode(BUDGET, "secret")
            assertEquals(
                AutomationErrorCode.BUDGET_LOCKED,
                suspendCode { automationDatabase(encrypted, database, key) { _, _ -> null } },
            )
            assertSame(database, automationDatabase(encrypted, database, key, vault))
            assertEquals(BUDGET to "secret", opened)
        }

    @Test
    fun amountsNeedASignAndTheKeypadsFormat() {
        assertEquals(-1240L, automationAmount("-12.40", null))
        assertEquals(500L, automationAmount(" +5 ", null))
        assertEquals(-1240L, automationAmount("−12.40", null))
        listOf(null, "", "%amount", "12.40", "-12.4.0", "-0", "-abc", "-99999999999").forEach { text ->
            assertEquals(AutomationErrorCode.AMOUNT, code { automationAmount(text, null) }, "for $text")
        }
        assertEquals("2026-11-26", automationDate(null, TODAY))
        assertEquals("2026-11-20", automationDate("2026-11-20", TODAY))
        assertEquals(AutomationErrorCode.DATE, code { automationDate("20/11/2026", TODAY) })
        assertEquals(AutomationErrorCode.DATE, code { automationDate("2099-01-01", TODAY) })
        assertTrue(automationCleared("Yes"))
        assertFalse(automationCleared("%cleared"))
        assertEquals(AutomationErrorCode.CLEARED, code { automationCleared("maybe") })
        assertNull(automationInput("  "))
        assertEquals("Coffee", automationInput(" Coffee "))
    }

    @Test
    fun addsThroughTheOutboxAndResolvesNames() =
        withBudget { database ->
            val added = add(database, AutomationTransactionInput("-12.40", "corner café", "groceries", "Checking", notes = "From SMS"))
            val write = repository(database).readPendingWrites(BUDGET).single()
            assertEquals("CREATE", write.action)
            assertEquals("queued", write.status)
            assertEquals(added.transactionId, write.recordId)
            val patch = Json.parseToJsonElement(write.patchJson).jsonObject
            assertEquals(JsonPrimitive("checking"), patch["account"])
            assertEquals(JsonPrimitive(-1240), patch["amount"])
            assertEquals(JsonPrimitive(TODAY), patch["date"])
            assertEquals(JsonPrimitive("cafe"), patch["payee"])
            assertEquals(JsonPrimitive("groceries"), patch["category"])
            assertEquals(JsonPrimitive(false), patch["cleared"])
            assertNull(patch["payee_name"])
            assertEquals(-1240L, repository(database).findRecord(BUDGET, "transaction", added.transactionId)?.amountMinor)
            assertEquals("Corner Café", added.payeeName)
            val summary = added.notificationSummary()
            assertTrue(summary.startsWith("Added ") && summary.endsWith("12.40 · Corner Café · Groceries"), summary)
            assertEquals(mapOf(added.transactionId to "Tasker"), automatedTransactionSources(database, BUDGET))
        }

    @Test
    fun reviewFirstTagsTheNotesUnreviewedAndApprovingTakesTheTagOff() =
        withBudget { database ->
            val input = AutomationTransactionInput("-12.40", "corner café", "groceries", "Checking", notes = "lunch")
            val held = addAutomatedTransaction(database, BUDGET, input, "Tasker", TODAY, NOW, reviewFirst = true)
            val straight = add(database, input.copy(amount = "-3.00"))
            assertEquals("lunch #unreviewed", notesOf(database, held.transactionId))
            assertEquals("lunch", notesOf(database, straight.transactionId))
            assertTrue(held.held)
            assertFalse(straight.held)
            val summary = held.notificationSummary()
            assertTrue(summary.startsWith("To approve ") && summary.endsWith("12.40 · Corner Café · Groceries"), summary)
            assertEquals("Waiting for approval · Corner Café · Groceries", held.notificationSummary(hideAmounts = true))
            assertTrue(approveHeldTransaction(database, BUDGET, held.transactionId, NOW))
            assertEquals("lunch", notesOf(database, held.transactionId))
            assertEquals(2, repository(database).readPendingWrites(BUDGET).count { it.status != "superseded" })
            assertFalse(approveHeldTransaction(database, BUDGET, held.transactionId, NOW))
            assertFalse(approveHeldTransaction(database, BUDGET, straight.transactionId, NOW))
            assertFalse(approveHeldTransaction(database, BUDGET, "missing", NOW))
            assertFalse(AutomationAccess.reviewFirst(emptyMap()))
            assertTrue(AutomationAccess.reviewFirst(mapOf(AutomationAccess.REVIEW to "true")))
        }

    @Test
    fun processorTextIsCleanedToAPayeeAndKeptAsTheImportedPayee() =
        withBudget { database ->
            add(database, AutomationTransactionInput("-4.50", "SQ *CORNER CAFÉ 0042", "", "Checking"))
            add(database, AutomationTransactionInput("-9.99", "PAYPAL *Spotify", "", "Checking"))
            val patches = repository(database).readPendingWrites(BUDGET).map { Json.parseToJsonElement(it.patchJson).jsonObject }
            val known = patches.single { it["amount"] == JsonPrimitive(-450) }
            val fresh = patches.single { it["amount"] == JsonPrimitive(-999) }
            assertEquals(JsonPrimitive("cafe"), known["payee"])
            assertEquals(JsonPrimitive("SQ *CORNER CAFÉ 0042"), known["imported_payee"])
            assertEquals(JsonPrimitive("Spotify"), fresh["payee_name"])
            assertEquals(JsonPrimitive("PAYPAL *Spotify"), fresh["imported_payee"])
        }

    @Test
    fun unknownCategoriesStayUncategorizedAndNewPayeesAreNamed() =
        withBudget { database ->
            add(database, AutomationTransactionInput("+30", "New Shop", "Nope", "savings", cleared = "true"))
            val patch = Json.parseToJsonElement(repository(database).readPendingWrites(BUDGET).single().patchJson).jsonObject
            assertEquals(JsonNull, patch["payee"])
            assertEquals(JsonPrimitive("New Shop"), patch["payee_name"])
            assertNull(patch["imported_payee"])
            assertEquals(JsonNull, patch["category"])
            assertEquals(JsonPrimitive(true), patch["cleared"])
        }

    @Test
    fun unknownOrClosedAccountsAndTransferPayeesAddNothing() =
        withBudget { database ->
            assertEquals(
                AutomationErrorCode.ACCOUNT,
                suspendCode { add(database, AutomationTransactionInput("-1", account = "Brokerage")) },
            )
            assertEquals(AutomationErrorCode.ACCOUNT, suspendCode { add(database, AutomationTransactionInput("-1", account = "Old card")) })
            assertEquals(AutomationErrorCode.ACCOUNT, suspendCode { add(database, AutomationTransactionInput("-1")) })
            assertEquals(
                AutomationErrorCode.PAYEE,
                suspendCode { add(database, AutomationTransactionInput("-1", "Transfer: Savings", account = "Checking")) },
            )
            assertEquals(AutomationErrorCode.AMOUNT, suspendCode { add(database, AutomationTransactionInput("12", account = "Checking")) })
            assertTrue(repository(database).readPendingWrites(BUDGET).isEmpty())
        }

    @Test
    fun transfersMoveMoneyThroughTheOtherAccountsTransferPayee() =
        withBudget { database ->
            val moved = add(database, AutomationTransactionInput("25", "Ignored", "groceries", "Checking", transferTo = "savings"))
            val patch = Json.parseToJsonElement(repository(database).readPendingWrites(BUDGET).single().patchJson).jsonObject
            assertEquals(JsonPrimitive(-2500), patch["amount"])
            assertEquals(JsonPrimitive("to-savings"), patch["payee"])
            assertEquals(JsonNull, patch["category"])
            assertNull(patch["payee_name"])
            assertTrue(moved.notificationSummary().endsWith("25.00 · Transfer to Savings"), moved.notificationSummary())
            assertEquals(-2500L, add(database, AutomationTransactionInput("-25", account = "Checking", transferTo = "Savings")).amountMinor)
            assertEquals(2500L, add(database, AutomationTransactionInput("+25", account = "Checking", transferTo = "Savings")).amountMinor)
            val refused = listOf("Checking" to "Checking", "Checking" to "Old card", "Savings" to "Checking", "Checking" to "Brokerage")
            refused.forEach { (from, to) ->
                assertEquals(
                    AutomationErrorCode.ACCOUNT,
                    suspendCode { add(database, AutomationTransactionInput("5", account = from, transferTo = to)) },
                )
            }
            assertEquals(3, repository(database).readPendingWrites(BUDGET).size)
        }

    @Test
    fun simultaneousCallsWithTheSameExternalIdAddOneTransactionAndTagEveryHold() =
        withBudget { database ->
            val input = AutomationTransactionInput("-4.50", account = "Checking", externalId = "retry-7")
            val results =
                coroutineScope {
                    (1..4).map { async(Dispatchers.IO) { add(database, input) } }.awaitAll()
                }
            assertEquals(1, results.count { !it.repeated })
            assertEquals(1, results.map { it.transactionId }.distinct().size)
            assertEquals(1, repository(database).readPendingWrites(BUDGET).size)
            val held =
                coroutineScope {
                    (1..4).map { async(Dispatchers.IO) { hold(database, input.copy(externalId = "hold-$it")) } }.awaitAll()
                }
            assertEquals(listOf("#unreviewed"), held.map { notesOf(database, it.transactionId) }.distinct())
        }

    @Test
    fun repeatsOfAnExternalIdWithinThirtyDaysAddNothing() =
        withBudget { database ->
            val input = AutomationTransactionInput("-4.50", account = "Checking", externalId = "sms-42")
            val first = add(database, input)
            val again = add(database, input.copy(amount = "-9"), now = NOW + 29L * MILLIS_PER_DAY)
            assertTrue(again.repeated)
            assertEquals(first.transactionId, again.transactionId)
            assertEquals(1, repository(database).readPendingWrites(BUDGET).size)
            val later = add(database, input, now = NOW + 31L * MILLIS_PER_DAY)
            assertFalse(later.repeated)
            assertEquals(2, repository(database).readPendingWrites(BUDGET).size)
            add(database, input.copy(externalId = "%id"))
            add(database, input.copy(externalId = "%id"))
            assertEquals(4, repository(database).readPendingWrites(BUDGET).size)
        }

    @Test
    fun undoRemovesAnEntryThatHasNotSynced() =
        withBudget { database ->
            val added = add(database, AutomationTransactionInput("-2", account = "Checking"))
            assertEquals(AutomationUndo.REMOVED, undoAutomatedTransaction(database, BUDGET, added.transactionId, NOW))
            assertEquals("discarded", repository(database).readPendingWrites(BUDGET).single().status)
            assertEquals(AutomationUndo.OPEN_TANDEM, undoAutomatedTransaction(database, BUDGET, "tandem:missing", NOW))
            assertEquals(AutomationUndo.DELETING, undoAutomatedTransaction(database, BUDGET, "synced", NOW))
            assertEquals("synced", repository(database).readPendingWrites(BUDGET).single { it.action == "DELETE" }.recordId)
        }

    @Test
    fun anAccountBalanceReadsAsHeldOrOwed() =
        runBlocking {
            val held = AutomationBudgetNumbers(null, null, null, 124_000, null, null).accountBalance("Checking")
            assertEquals("1240.00", held.value)
            assertTrue(held.sentence.startsWith("Checking has ") && held.sentence.endsWith("1,240.00."), held.sentence)
            val owed = AutomationBudgetNumbers(null, null, null, -4_050, null, null).accountBalance("Card")
            assertEquals("-40.50", owed.value)
            assertTrue(owed.sentence.startsWith("Card owes ") && owed.sentence.endsWith("40.50."), owed.sentence)
            assertEquals("0.00", AutomationBudgetNumbers(null, null, null, null, null, null).accountBalance("Cash").value)
        }

    @Test
    fun readsBudgetNumbersFromThisDevice() =
        withBudget { database ->
            val month = readAutomationBudget(database, BUDGET, AutomationReadInput(), TODAY, PLAN)
            assertEquals(listOf("320.00", "500.00", "180.00", "", "75.25"), month.texts())
            val category = readAutomationBudget(database, BUDGET, AutomationReadInput("Groceries", "checking", "2026-11"), TODAY, PLAN)
            assertEquals(listOf("-20.00", "100.00", "120.00", "-280.00", "75.25"), category.texts())
            assertEquals(
                AutomationErrorCode.MONTH,
                suspendCode {
                    readAutomationBudget(database, BUDGET, AutomationReadInput(month = "11/2026"), TODAY, PLAN)
                },
            )
            assertEquals(
                AutomationErrorCode.NOT_ON_DEVICE,
                suspendCode { readAutomationBudget(database, BUDGET, AutomationReadInput(month = "2025-01"), TODAY, PLAN) },
            )
            assertEquals(
                AutomationErrorCode.CATEGORY,
                suspendCode { readAutomationBudget(database, BUDGET, AutomationReadInput("Fun"), TODAY, PLAN) },
            )
            assertEquals(
                AutomationErrorCode.ACCOUNT,
                suspendCode { readAutomationBudget(database, BUDGET, AutomationReadInput(account = "x"), TODAY, PLAN) },
            )
            assertEquals("-12", automationDecimal(-1240, 0))
            assertEquals("0", automationDecimal(-40, 0))
            assertEquals("0.05", automationDecimal(5, 2))
        }

    @Test
    fun choicesComeFromTheLocalBudget() =
        withBudget { database ->
            val choices = automationChoices(database, BUDGET)
            assertEquals(listOf("Checking", "Savings"), choices.accounts)
            assertEquals(listOf("Groceries"), choices.categories)
            assertEquals(listOf("Corner Café"), choices.payees)
        }

    @Test
    fun plainAmountsFromShortcutsUseADotAndTheCurrencysDecimals() {
        assertEquals(-1240L, automationPlainAmount("-12.4", null))
        assertEquals(500L, automationPlainAmount("+5", null))
        assertEquals(-1240L, automationPlainAmount("−12.40", null))
        assertEquals(-1240L, automationPlainAmount("-12.400000", null))
        listOf(null, "", "12.4", "-12,40", "-1.234", "-0", "-1 000", "-99999999999").forEach { text ->
            assertEquals(AutomationErrorCode.AMOUNT, code { automationPlainAmount(text, null) }, "for $text")
        }
    }

    @Test
    fun addsPlainAmountsByIdThroughTheOutbox() =
        withBudget { database ->
            val input =
                AutomationTransactionInput(
                    "-3.5",
                    category = "groceries",
                    account = "checking",
                    amountFormat = AutomationAmountFormat.PLAIN,
                )
            val added = addAutomatedTransaction(database, BUDGET, input, "Shortcuts", TODAY, NOW)
            val patch = Json.parseToJsonElement(repository(database).readPendingWrites(BUDGET).single().patchJson).jsonObject
            assertEquals(JsonPrimitive(-350), patch["amount"])
            assertEquals(JsonPrimitive("groceries"), patch["category"])
            assertEquals(mapOf(added.transactionId to "Shortcuts"), automatedTransactionSources(database, BUDGET))
        }

    @Test
    fun syncedTransactionsAreMarkedClearedAndOthersAreLeftForTandem() =
        withDatabase { database ->
            val extra =
                listOf(
                    record("transaction", "done", """{"id":"done","account":"checking","amount":-5,"cleared":true}"""),
                    record("transaction", "locked", """{"id":"locked","account":"checking","amount":-5,"reconciled":true}"""),
                    record("transaction", "line", """{"id":"line","account":"checking","amount":-5,"is_child":true}"""),
                )
            repository(database).applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, budgetRecords() + extra)
            assertTrue(markAutomatedTransactionCleared(database, BUDGET, "synced", NOW))
            val write = repository(database).readPendingWrites(BUDGET).single()
            assertEquals("""{"cleared":true}""", write.patchJson)
            assertEquals("revision-1", write.baseRevision)
            assertEquals(JsonPrimitive(true), Json.parseToJsonElement(write.optimisticJson!!).jsonObject["cleared"])
            assertFalse(markAutomatedTransactionCleared(database, BUDGET, "done", NOW))
            assertEquals(AutomationErrorCode.CLEARED, suspendCode { markAutomatedTransactionCleared(database, BUDGET, "synced", NOW) })
            assertEquals(AutomationErrorCode.CLEARED, suspendCode { markAutomatedTransactionCleared(database, BUDGET, "locked", NOW) })
            assertEquals(AutomationErrorCode.CLEARED, suspendCode { markAutomatedTransactionCleared(database, BUDGET, "line", NOW) })
            assertEquals(AutomationErrorCode.NOT_ON_DEVICE, suspendCode { markAutomatedTransactionCleared(database, BUDGET, "gone", NOW) })
        }

    @Test
    fun namesAreOfferedOnlyOnceAnOptInIsOnAndNeverForEncryptedBudgets() =
        withBudget { database ->
            val open = mapOf("selectedBudgetId" to BUDGET)
            assertNull(automationNamesTarget(open))
            assertEquals(BUDGET, automationNamesTarget(open + (AutomationAccess.READS to "true"))?.budgetId)
            assertEquals(BUDGET, automationNamesTarget(open + (AutomationAccess.WRITES to "true"))?.budgetId)
            val encrypted = open + (AutomationAccess.WRITES to "true") + ("selectedBudgetEncrypted" to "true")
            assertNull(automationNamesTarget(encrypted))
            assertEquals(AutomationTarget(BUDGET, encrypted = true), automationNamesTarget(encrypted, encryptedReadable = true))
            assertNull(automationNamesTarget(open, encryptedReadable = true))
            assertNull(automationNamesTarget(open + (AutomationAccess.WRITES to "true") + ("biometricLockEnabled" to "true")))
            assertNull(automationNamesTarget(open + (AutomationAccess.READS to "true") + ("privacyModeEnabled" to "true")))
            val records = automationRecords(database, BUDGET)
            assertEquals(listOf(AutomationRecord("checking", "Checking"), AutomationRecord("savings", "Savings")), records.accounts)
            assertEquals(listOf(AutomationRecord("groceries", "Groceries")), records.categories)
            assertEquals(listOf(AutomationRecord("cafe", "Corner Café")), records.payees)
        }

    @Test
    fun automationKeepsItsCategoryWhateverTheManualEntrySettingSays() =
        withBudget { database ->
            AppPreferencesStore(database).putValue("keepCategoryOverRules", "false")
            add(database, AutomationTransactionInput("-12.40", "corner café", "groceries", "Checking"))
            val patch = Json.parseToJsonElement(repository(database).readPendingWrites(BUDGET).single().patchJson).jsonObject
            assertEquals(JsonPrimitive("groceries"), patch["category"])
            assertFalse(RULES_SET_CATEGORY in patch)
        }

    @Test
    fun leftToSpendIsSaidAndShownTheWayTandemFormatsIt() =
        withBudget { database ->
            val month = readAutomationBudget(database, BUDGET, AutomationReadInput(), TODAY, PLAN).leftToSpend(null)
            assertTrue(month.sentence.endsWith("320.00 left to spend this month."), month.sentence)
            assertFalse(month.overspent)
            assertEquals("320.00", month.value)
            val groceries = readAutomationBudget(database, BUDGET, AutomationReadInput("groceries"), TODAY, PLAN).leftToSpend("Groceries")
            assertTrue(groceries.overspent)
            assertTrue(groceries.sentence.startsWith("Groceries is "), groceries.sentence)
            assertTrue(groceries.sentence.endsWith("20.00 over budget."), groceries.sentence)
            assertEquals("-20.00", groceries.value)
            assertTrue(groceries.detail.contains("100.00 budgeted · ") && groceries.detail.endsWith("120.00 spent"), groceries.detail)
        }

    private fun AutomationBudgetNumbers.texts() =
        listOf(leftToSpendMinor, budgetedMinor, spentMinor, accountBalanceMinor, toBudgetMinor).map(::text)

    private suspend fun add(
        database: TandemDatabase,
        input: AutomationTransactionInput,
        now: Long = NOW,
    ) = addAutomatedTransaction(database, BUDGET, input, "Tasker", TODAY, now)

    private suspend fun hold(
        database: TandemDatabase,
        input: AutomationTransactionInput,
    ) = addAutomatedTransaction(database, BUDGET, input, "Tasker", TODAY, NOW, reviewFirst = true)

    private fun repository(database: TandemDatabase) = LocalBudgetRepository(database) { NOW }

    private suspend fun notesOf(
        database: TandemDatabase,
        transactionId: String,
    ): String? {
        val record = repository(database).findRecord(BUDGET, "transaction", transactionId)
        val body = Json.parseToJsonElement(checkNotNull(record?.localJson ?: record?.remoteJson)).jsonObject
        return (body["notes"] as? JsonPrimitive)?.content
    }

    private fun code(block: () -> Unit): Int = assertFailsWith<AutomationException> { block() }.code

    private suspend fun failure(block: suspend () -> Unit): AutomationException =
        try {
            block()
            error("Expected the call to fail")
        } catch (error: AutomationException) {
            error
        }

    private suspend fun suspendCode(block: suspend () -> Unit): Int =
        try {
            block()
            error("Expected the call to fail")
        } catch (error: AutomationException) {
            error.code
        }

    private fun withDatabase(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }

    @Test
    fun questionsAreAnsweredFromTheDevicesCopy() =
        withBudget { database ->
            suspend fun ask(question: AutomationQuestion) = answerAutomationQuestion(database, BUDGET, question, TODAY, PLAN).sentence

            assertTrue(ask(AutomationQuestion("left", "Groceries")).startsWith("Groceries is "))
            val spent = ask(AutomationQuestion("Spent", "Groceries"))
            assertTrue(spent.startsWith("You spent ") && spent.endsWith("120.00 on Groceries this month."), spent)
            assertTrue(ask(AutomationQuestion("spent")).endsWith("180.00 this month."))
            assertTrue(ask(AutomationQuestion("budgeted", "Groceries")).endsWith("100.00 is budgeted for Groceries this month."))
            assertTrue(ask(AutomationQuestion("budgeted")).endsWith("500.00 is budgeted this month."))
            assertTrue(ask(AutomationQuestion("balance")).startsWith("Which account?"))
            assertTrue(ask(AutomationQuestion("balance", account = "Checking")).startsWith("Checking owes "))
            assertTrue(ask(AutomationQuestion("ready")).endsWith("75.25 is ready to assign this month."))
            assertEquals("Groceries is over budget this month.", ask(AutomationQuestion("overspent")))
            assertEquals("Nothing is due in the next month.", ask(AutomationQuestion("bills")))
            assertTrue(ask(AutomationQuestion("weather")).startsWith("Ask about what’s left"))
            assertEquals(
                "This device has no budget for September 2026 yet. Open Tandem to sync it.",
                ask(AutomationQuestion("overspent", period = "2026-09")),
            )
            assertEquals(AutomationErrorCode.NOT_ON_DEVICE, suspendCode { ask(AutomationQuestion("spent", period = "2026-09")) })
        }

    @Test
    fun questionsOverSeveralMonthsAddUpEveryMonthOnTheDevice() =
        withBudget { database ->
            suspend fun answer(question: AutomationQuestion) = answerAutomationQuestion(database, BUDGET, question, TODAY, PLAN)

            val year = answer(AutomationQuestion("spent", "groceries", period = "year"))
            assertTrue(year.sentence.endsWith("180.00 on Groceries this year."), year.sentence)
            assertTrue(year.text.startsWith("Groceries: ") && year.text.endsWith("200.00 budgeted"), year.text)
            assertTrue(answer(AutomationQuestion("spent", period = "last-3")).sentence.endsWith("270.00 in the last 3 months."))
            val budgeted = answer(AutomationQuestion("budgeted", "Groceries", period = "last 3 months")).sentence
            assertTrue(budgeted.endsWith("200.00 is budgeted for Groceries in the last 3 months."), budgeted)
            assertTrue(answer(AutomationQuestion("budgeted", period = "year")).sentence.endsWith("900.00 is budgeted this year."))
            assertEquals(
                "Dining and Groceries went over budget in the last 3 months.",
                answer(AutomationQuestion("overspent", period = "last-3")).sentence,
            )
            assertEquals("Dining: 1 month, Groceries: 1 month", answer(AutomationQuestion("overspent", period = "last-3")).text)
            val top = answer(AutomationQuestion("top", period = "last"))
            assertTrue(top.sentence.startsWith("Your biggest spending in October 2026 was Groceries at "), top.sentence)
            assertTrue(top.sentence.contains(", then Dining at "), top.sentence)
            assertTrue(top.text.startsWith("Groceries: "), top.text)
            val average = answer(AutomationQuestion("average", "Groceries", averageMonths = 1))
            assertTrue(average.sentence.contains("120.00 on Groceries this month, "), average.sentence)
            assertTrue(average.sentence.contains("60.00 more than your 1-month average of "), average.sentence)
            val total = answer(AutomationQuestion("average", averageMonths = 3))
            assertTrue(total.sentence.contains("180.00 this month, "), total.sentence)
            assertTrue(total.sentence.contains("90.00 more than your 1-month average of "), total.sentence)
            assertTrue(total.text.contains(" · average "), total.text)
        }

    @Test
    fun spendingFollowsTheWhatCountsChoices() =
        withBudget { database ->
            val plan = PLAN.copy(options = CountingOptions(hiddenCategoriesInSpending = false))
            val spent = answerAutomationQuestion(database, BUDGET, AutomationQuestion("spent"), TODAY, plan).sentence
            assertTrue(spent.endsWith("120.00 this month."), spent)
            val month = readAutomationBudget(database, BUDGET, AutomationReadInput(), TODAY, plan)
            assertEquals(12_000L, month.spentMinor)
        }

    @Test
    fun periodAnswersExplainWhatIsMissing() =
        withBudget { database ->
            val missing = failure { automationPeriodSpending(database, BUDGET, null, "2025", TODAY, PLAN) }
            assertEquals(AutomationErrorCode.NOT_ON_DEVICE, missing.code)
            assertEquals("This device has no budget for that time yet. Open Tandem to sync it.", missing.loadMessage(maskNames = false))
            val noHistory = failure { automationAverage(database, BUDGET, null, "last", 3, TODAY, PLAN) }
            assertEquals(
                "This device has no earlier months to compare with yet. Open Tandem to sync them.",
                noHistory.loadMessage(maskNames = false),
            )
            val noMonth = failure { automationAverage(database, BUDGET, null, "2026-09", 3, TODAY, PLAN) }
            assertEquals(
                "This device has no budget for September 2026 yet. Open Tandem to sync it.",
                noMonth.loadMessage(maskNames = false),
            )
            val category = failure { automationPeriodSpending(database, BUDGET, "Rent", "year", TODAY, PLAN) }
            assertEquals(AutomationErrorCode.CATEGORY, category.code)
            val less = automationAverage(database, BUDGET, "Dining", "last", 1, "2026-12-01", PLAN)
            assertTrue(less.comparison.differenceMinor < 0)
            assertTrue(less.answer.sentence.contains("on Dining in November 2026, "), less.answer.sentence)
            assertTrue(less.answer.sentence.contains(" less than your 1-month average of "), less.answer.sentence)
            val now = automationOverBudget(database, BUDGET, null, TODAY, PLAN)
            assertEquals(AutomationAnswer("Groceries", "Groceries is over budget this month."), now.answer)
            assertEquals(1, automationTopCategories(database, BUDGET, "last-2", 1, TODAY, PLAN).categories.size)
        }

    private fun withBudget(block: suspend (TandemDatabase) -> Unit) =
        withDatabase { database ->
            repository(database).applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, budgetRecords())
            block(database)
        }

    private fun budgetRecords() =
        listOf(
            record("account", "checking", """{"id":"checking","name":"Checking","offbudget":false,"closed":false}"""),
            record("account", "savings", """{"id":"savings","name":"Savings","offbudget":true,"closed":false}"""),
            record("account", "old", """{"id":"old","name":"Old card","offbudget":false,"closed":true}"""),
            record("category", "groceries", """{"id":"groceries","name":"Groceries","hidden":false}"""),
            record("category", "hidden", """{"id":"hidden","name":"Archive","hidden":true}"""),
            record("category", "dining", """{"id":"dining","name":"Dining","hidden":true}"""),
            spend("october-food", "groceries", "2026-10-05", -6_000),
            spend("october-meal", "dining", "2026-10-06", -3_000),
            spend("november-food", "groceries", "2026-11-05", -12_000),
            spend("november-old", "hidden", "2026-11-06", -6_000),
            record("payee", "cafe", """{"id":"cafe","name":"Corner Café"}"""),
            record("payee", "to-savings", """{"id":"to-savings","name":"Transfer: Savings","transfer_acct":"savings"}"""),
            record("schedule", "pay", """{"name":"Pay","next_date":"$TODAY","amount":250000}"""),
            record("schedule", "bonus", """{"name":"Bonus","next_date":"$TODAY","amount":{"num1":100,"num2":200}}"""),
            record(
                "transaction",
                "synced",
                """{"id":"synced","account":"checking","amount":-1000,"date":"2026-11-02"}""",
                accountId = "checking",
                amount = -1000,
            ),
            record(
                "budget-month",
                "2026-10",
                """{"month":"2026-10","toBudget":0,"totalBudgeted":40000,"totalSpent":-9000,"totalBalance":31000,""" +
                    """"categoryGroups":[{"id":"food","name":"Food","categories":[""" +
                    """{"id":"groceries","name":"Groceries","budgeted":10000,"spent":-6000,"balance":4000},""" +
                    """{"id":"dining","name":"Dining","budgeted":0,"spent":-3000,"balance":-3000}]}]}""",
            ),
            record(
                "budget-month",
                "2026-11",
                """{"month":"2026-11","toBudget":7525,"totalBudgeted":50000,"totalSpent":-18000,"totalBalance":32000,""" +
                    """"categoryGroups":[{"id":"food","name":"Food","categories":[""" +
                    """{"id":"groceries","name":"Groceries","budgeted":10000,"spent":-12000,"balance":-2000}]}]}""",
            ),
        )

    private fun spend(
        id: String,
        categoryId: String,
        date: String,
        amount: Long,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-1",
        bodyJson = """{"id":"$id","account":"checking","category":"$categoryId","amount":$amount,"date":"$date"}""",
        generation = "generation-1",
        recordDate = date,
        accountId = "checking",
        categoryId = categoryId,
        amountMinor = amount,
        budgetMonth = date.take(7),
    )

    private fun record(
        type: String,
        id: String,
        body: String,
        accountId: String? = null,
        amount: Long? = null,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = type,
        recordId = id,
        revision = "revision-1",
        bodyJson = body,
        generation = "generation-1",
        recordDate = "2026-11-02".takeIf { type == "transaction" },
        accountId = accountId,
        amountMinor = amount,
        budgetMonth = "2026-11".takeIf { type == "transaction" },
    )
}

private val PLAN = CountingPlan.actual(MonthStart(1, false), "USD")
