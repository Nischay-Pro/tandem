package app.tandemforactual.ui.core.watch

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.markSyncFailed
import app.tandemforactual.data.store.markWatchEntryAttempted
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.upcomingBills
import app.tandemforactual.data.store.watchBudgetTag
import app.tandemforactual.data.store.watchEntryMayHaveBeenAdded
import app.tandemforactual.data.store.watchEntryWasAdded
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.NOW
import app.tandemforactual.ui.TODAY
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.WATCH_SOURCE
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.AutomationTarget
import app.tandemforactual.ui.core.automation.automatedTransactionSources
import app.tandemforactual.watch.WatchCodec
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.watch.WatchState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class WatchSummaryTest {
    private val open = mapOf("selectedBudgetId" to BUDGET, "selectedBudget" to "Household")

    @Test
    fun aVisibleSummaryCarriesCategoriesRecentSpendingAndBills() =
        withBudget { database ->
            val summary = assertNotNull(summary(database, open))

            assertEquals(WatchState.VISIBLE, summary.state)
            assertEquals("Household", summary.budgetName)
            assertEquals(7525, summary.toBudgetMinor)
            assertEquals(32000, summary.leftToSpendMinor)
            assertEquals(listOf("groceries", "dining"), summary.categories.map { it.id })
            val groceries = summary.categories.first()
            assertEquals(10000, groceries.budgetedMinor)
            assertEquals(12000, groceries.spentMinor)
            assertTrue(groceries.over)
            assertEquals(listOf("2026-11-20", "2026-11-18", "2026-11-10"), groceries.recent.map { it.date })
            assertEquals("Green Market", groceries.recent.first().payee)
            assertEquals(listOf("rent"), summary.quickCategories.map { it.id })
            assertEquals(listOf("Corner Café", "Green Market"), summary.recentPayees)
            assertEquals("Checking", summary.accountName)
            assertEquals(listOf("Internet"), summary.bills.map { it.name })
            assertEquals(-6000L, summary.bills.single().amountMinor)
            assertTrue(WatchCodec.encode(summary).size <= WatchCodec.MAX_SUMMARY_BYTES)
        }

    @Test
    fun wearUsesTheSharedBillWindow() =
        runBlocking {
            val database = memoryDatabase()
            try {
                val repository = LocalBudgetRepository(database) { NOW }
                val edges =
                    listOf(
                        record("schedule", "edge", """{"id":"edge","name":"Edge","next_date":"2026-12-25","amount":-100}"""),
                        record("schedule", "after", """{"id":"after","name":"After","next_date":"2026-12-26","amount":-100}"""),
                    )
                repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records() + edges)
                val summary = assertNotNull(summary(database, open))
                val expected = upcomingBills(repository, BUDGET, TODAY).map { it.name to it.date }
                assertEquals(expected, summary.bills.map { it.name to it.date })
                assertEquals(listOf("Internet", "Edge"), summary.bills.map { it.name })
            } finally {
                database.close()
            }
        }

    @Test
    fun theWatchsOwnPinsComeBeforeTheBudgetsPins() =
        withBudget { database ->
            val budgetPins = open + ("pinnedCategoryIds" to "other:groceries\u001f$BUDGET:dining")
            assertEquals(listOf("dining"), summary(database, budgetPins)?.categories?.map { it.id })

            val watchPins = budgetPins + WatchSettings(pinnedCategoryIds = listOf("rent", "groceries")).toPreferences()
            assertEquals(listOf("rent", "groceries"), summary(database, watchPins)?.categories?.map { it.id })
        }

    @Test
    fun hiddenAmountsNeverLeaveThePhone() =
        withBudget { database ->
            val summary = assertNotNull(summary(database, open + ("privacyModeEnabled" to "true")))
            val json = WatchCodec.encode(summary).decodeToString()

            assertEquals(WatchState.AMOUNTS_HIDDEN, summary.state)
            assertNull(summary.leftToSpendMinor)
            assertNull(summary.toBudgetMinor)
            assertTrue(summary.categories.all { it.budgetedMinor == null && it.spentMinor == null && it.leftMinor == null })
            assertTrue(summary.categories.all { it.recent.isEmpty() })
            assertNull(summary.bills.single().amountMinor)
            listOf("32000", "7525", "4500", "6000").forEach { assertFalse(it in json, json) }
        }

    @Test
    fun aLockedEncryptedBudgetSendsOnlyItsName() =
        withBudget { database ->
            val encrypted = open + ("selectedBudgetEncrypted" to "true")
            var opened = false
            val withoutReads =
                assertNotNull(
                    watchSummary(database, encrypted, TODAY, NOW) {
                        opened = true
                        database
                    },
                )
            assertEquals(WatchState.LOCKED, withoutReads.state)
            assertTrue(withoutReads.categories.isEmpty() && withoutReads.bills.isEmpty())
            assertFalse(opened)

            val withReads = encrypted + (AutomationAccess.READS to "true")
            val locked =
                watchSummary(database, withReads, TODAY, NOW) {
                    throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, "locked")
                }
            assertEquals(WatchState.LOCKED, locked?.state)
            assertTrue(locked?.quickAdd == true)
            assertEquals(WatchState.VISIBLE, summary(database, withReads)?.state)
        }

    @Test
    fun noOpenBudgetClearsTheWatch() =
        withBudget { database ->
            assertNull(summary(database, emptyMap()))
            assertNull(summary(database, mapOf("selectedBudgetId" to "")))
        }

    @Test
    fun aWatchEntryIsAddedOnceThroughTheOutbox() =
        withBudget { database ->
            val entry = WatchQuickAdd("entry-1", -1250, "groceries", "Corner Café", NOW)

            val first = add(database, open, entry)
            val again = add(database, open, entry)

            assertEquals(WatchQuickAddStatus.ADDED, first.result.status)
            assertEquals(WatchQuickAddStatus.REPEATED, again.result.status)
            val write = LocalBudgetRepository(database) { NOW }.readPendingWrites(BUDGET).single()
            val patch = Json.parseToJsonElement(write.patchJson).jsonObject
            assertEquals(JsonPrimitive(-1250), patch["amount"])
            assertEquals(JsonPrimitive("groceries"), patch["category"])
            assertEquals(JsonPrimitive("cafe"), patch["payee"])
            assertEquals(JsonPrimitive("checking"), patch["account"])
            assertEquals(JsonPrimitive("2026-11-25"), patch["date"])
            assertEquals(mapOf(write.recordId to WATCH_SOURCE), automatedTransactionSources(database, BUDGET))
        }

    @Test
    fun aWatchEntryReplyHidesTheAmountWhileAmountsAreHidden() =
        withBudget { database ->
            val hidden = add(database, open + ("privacyModeEnabled" to "true"), WatchQuickAdd("entry-4", -1250, "groceries", null, NOW))
            val shown = add(database, open, WatchQuickAdd("entry-5", -1250, "groceries", null, NOW))

            assertTrue(
                hidden.result.message
                    .orEmpty()
                    .startsWith("Transaction added"),
                hidden.result.message,
            )
            assertFalse(
                hidden.result.message
                    .orEmpty()
                    .contains("12.50"),
                hidden.result.message,
            )
            assertTrue(
                shown.result.message
                    .orEmpty()
                    .contains("12.50"),
                shown.result.message,
            )
        }

    @Test
    fun aWatchEntryIsRefusedOrHeldWithAReason() =
        withBudget { database ->
            val entry = WatchQuickAdd("entry-2", 900, null, null, NOW)
            val off = open + WatchSettings(quickAddEnabled = false).toPreferences()
            val refusedOff = add(database, off, entry).result
            assertEquals(WatchQuickAddStatus.REFUSED, refusedOff.status)
            assertEquals("Quick add is off. Turn it on in Tandem under Settings › Watch.", refusedOff.message)
            val readOnly = add(database, open + ("readOnlyMode" to "true"), entry).result
            assertEquals(WatchQuickAddStatus.REFUSED, readOnly.status)
            assertEquals("Lock editing is on in Tandem. Turn it off to add from your watch.", readOnly.message)

            val encrypted = open + ("selectedBudgetEncrypted" to "true")
            val lockedOpen: suspend (AutomationTarget) -> TandemDatabase = {
                throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, "locked")
            }
            val held = addFromWatch(database, encrypted, entry, "2026-11-25", NOW, lockedOpen)
            assertEquals(WatchQuickAddResult("entry-2", WatchQuickAddStatus.LOCKED, "Open Tandem to unlock"), held.result)

            val inbox =
                addFromWatch(database, encrypted, entry, "2026-11-25", NOW, lockedOpen) { _, locked ->
                    WatchQuickAddOutcome(WatchQuickAddResult(locked.entryId, WatchQuickAddStatus.ADDED))
                }
            assertEquals(WatchQuickAddStatus.ADDED, inbox.result.status)
            assertTrue(LocalBudgetRepository(database) { NOW }.readPendingWrites(BUDGET).isEmpty())
        }

    @Test
    fun anEncryptedBudgetUnlockedInTandemTakesTheEntryDirectly() =
        withBudget { vault ->
            val main = memoryDatabase()
            var changed = 0
            WatchPairing.unlockedBudget = { id -> vault.takeIf { id == BUDGET } }
            WatchPairing.unlockedBudgetChanged = { changed++ }
            try {
                val encrypted = open + ("selectedBudgetEncrypted" to "true")
                val locked: suspend (AutomationTarget) -> TandemDatabase = {
                    throw AutomationException(AutomationErrorCode.BUDGET_LOCKED, "locked")
                }
                val entry = WatchQuickAdd("entry-3", -700, "groceries", null, NOW)

                val added = addFromWatch(main, encrypted, entry, "2026-11-25", NOW, locked)
                val again = addFromWatch(main, encrypted, entry, "2026-11-25", NOW, locked)

                assertEquals(WatchQuickAddStatus.ADDED, added.result.status)
                assertEquals(WatchQuickAddStatus.REPEATED, again.result.status)
                assertEquals(1, LocalBudgetRepository(vault) { NOW }.readPendingWrites(BUDGET).size)
                assertTrue(LocalBudgetRepository(main) { NOW }.readPendingWrites(BUDGET).isEmpty())
                assertEquals(1, changed)
            } finally {
                WatchPairing.unlockedBudget = { null }
                WatchPairing.unlockedBudgetChanged = {}
                main.close()
            }
        }

    private suspend fun pending(database: TandemDatabase) = LocalBudgetRepository(database) { NOW }.readPendingWrites(BUDGET).size

    private fun withTag(
        entry: WatchQuickAdd,
        tag: String?,
    ) = entry.copy(budgetTag = tag)

    @Test
    fun anEntryEnteredUnderTheOpenBudgetIsAddedAndOneWithoutATagIsAddedAsBefore() =
        withBudget { database ->
            val tag = AppPreferencesStore(database).watchBudgetTag(BUDGET)

            val same = add(database, open, withTag(WatchQuickAdd("tag-same", -700, "groceries", null, NOW), tag)).result
            val old = add(database, open, WatchQuickAdd("tag-none", -300, "groceries", null, NOW)).result

            assertEquals(WatchQuickAddStatus.ADDED, same.status)
            assertEquals(WatchQuickAddStatus.ADDED, old.status)
            assertEquals(2, pending(database))
        }

    @Test
    fun anEntryEnteredUnderAnotherBudgetIsNotAddedAndTheWatchGetsAmountAndReason() =
        withBudget { database ->
            val tag = AppPreferencesStore(database).watchBudgetTag(BUDGET)
            val switched = open + ("selectedBudgetId" to "other-budget")

            val refused = add(database, switched, withTag(WatchQuickAdd("tag-other", -1_250, "groceries", null, NOW), tag)).result

            assertEquals(WatchQuickAddStatus.REFUSED, refused.status)
            assertTrue(refused.message.orEmpty().contains("12.50"), refused.message)
            assertTrue(refused.message.orEmpty().contains("another budget"), refused.message)
            assertEquals(0, pending(database))
        }

    @Test
    fun anEntryThatMayHaveBeenAddedBeforeACrashIsRefusedWithTheCarefulText() =
        withBudget { database ->
            val store = AppPreferencesStore(database)
            val tag = store.watchBudgetTag(BUDGET)
            val entry = withTag(WatchQuickAdd("tag-crash", -700, "groceries", null, NOW), tag)
            store.markWatchEntryAttempted(entry.entryId)

            val refused = add(database, open + ("selectedBudgetId" to "other-budget"), entry).result

            assertEquals(WatchQuickAddStatus.REFUSED, refused.status)
            assertTrue(refused.message.orEmpty().contains("may already be"), refused.message)
            assertEquals(0, pending(database))
        }

    @Test
    fun aRefusedAddLeavesNoMarkBehind() =
        withBudget { database ->
            val store = AppPreferencesStore(database)

            add(database, open, WatchQuickAdd("cat-gone-2", -700, "deleted-category", null, NOW))

            assertFalse(store.watchEntryMayHaveBeenAdded("cat-gone-2"))
            assertFalse(store.watchEntryWasAdded("cat-gone-2"))
        }

    @Test
    fun aLostConfirmationFollowedByABudgetSwitchNeitherAddsTwiceNorSaysNotAdded() =
        withBudget { database ->
            val tag = AppPreferencesStore(database).watchBudgetTag(BUDGET)
            val entry = withTag(WatchQuickAdd("tag-resent", -700, "groceries", null, NOW), tag)

            val first = add(database, open, entry).result
            val switched = open + ("selectedBudgetId" to "other-budget")
            val again = add(database, switched, entry).result

            assertEquals(WatchQuickAddStatus.ADDED, first.status)
            assertEquals(WatchQuickAddStatus.REPEATED, again.status)
            assertEquals(1, pending(database))
        }

    @Test
    fun theMemoryOfWhatWasAddedSurvivesARestartOfThePhone() =
        withBudget { database ->
            val tag = AppPreferencesStore(database).watchBudgetTag(BUDGET)
            val entry = withTag(WatchQuickAdd("tag-restart", -700, "groceries", null, NOW), tag)
            add(database, open, entry)

            val after = AppPreferencesStore(database)
            val again = add(database, open + ("selectedBudgetId" to "other-budget"), entry).result

            assertEquals(tag, after.watchBudgetTag(BUDGET))
            assertEquals(WatchQuickAddStatus.REPEATED, again.status)
            assertEquals(1, pending(database))
        }

    @Test
    fun aCategoryThatIsNotInTheBudgetIsRefusedButNoCategoryStaysAllowed() =
        withBudget { database ->
            val unknown = add(database, open, WatchQuickAdd("cat-gone", -700, "deleted-category", null, NOW)).result
            val none = add(database, open, WatchQuickAdd("cat-none", -700, null, null, NOW)).result

            assertEquals(WatchQuickAddStatus.REFUSED, unknown.status)
            assertTrue(unknown.message.orEmpty().contains("7.00"), unknown.message)
            assertEquals(WatchQuickAddStatus.ADDED, none.status)
            assertEquals(1, pending(database))
        }

    @Test
    fun aBudgetTheServerNoLongerHasShowsNoSyncTime() =
        withBudget { database ->
            assertEquals(NOW, summary(database, open)?.syncedAtEpochMs)

            LocalBudgetRepository(database) { NOW }.markSyncFailed(BUDGET, FILE_HAS_RESET_ERROR_CODE)

            assertNull(summary(database, open)?.syncedAtEpochMs)
        }

    @Test
    fun theSummaryCarriesTheBudgetsOwnTagAndNoOtherBudgetSharesIt() =
        withBudget { database ->
            val store = AppPreferencesStore(database)
            val tag = assertNotNull(summary(database, open)?.budgetTag)

            assertEquals(tag, store.watchBudgetTag(BUDGET))
            assertTrue(tag != store.watchBudgetTag("other-budget"))
        }

    private suspend fun summary(
        database: TandemDatabase,
        preferences: Map<String, String>,
    ) = watchSummary(database, preferences, TODAY, NOW) { database }

    private suspend fun add(
        database: TandemDatabase,
        preferences: Map<String, String>,
        entry: WatchQuickAdd,
    ) = addFromWatch(database, preferences, entry, "2026-11-25", NOW, openBudget = { database })

    private fun memoryDatabase() =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun withBudget(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database = memoryDatabase()
            try {
                LocalBudgetRepository(database) { NOW }.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
                block(database)
            } finally {
                database.close()
            }
        }

    @Test
    fun hidingNamesTooSendsNoNamesButTheBudgetsAndKeepsTheIds() =
        withBudget { database ->
            val hidden = open + ("privacyModeEnabled" to "true") + ("privacyMaskNames" to "true")
            val summary = assertNotNull(summary(database, hidden))
            val json = WatchCodec.encode(summary).decodeToString()

            assertEquals("Household", summary.budgetName)
            assertEquals(listOf("groceries", "dining"), summary.categories.map { it.id })
            assertTrue(summary.categories.all { it.name == "•••••" })
            assertTrue(summary.quickCategories.all { it.name == "•••••" })
            assertTrue(summary.recentPayees.isEmpty())
            assertEquals("•••••", summary.accountName)
            assertTrue(summary.namesHidden)
            assertEquals(listOf("•••••"), summary.bills.map { it.name })
            listOf(
                "Groceries",
                "Dining",
                "Rent",
                "Checking",
                "Internet",
                "Corner",
                "Green Market",
            ).forEach { assertFalse(it in json, json) }
        }

    @Test
    fun hidingAmountsAloneStillSendsTheNames() =
        withBudget { database ->
            val summary = assertNotNull(summary(database, open + ("privacyModeEnabled" to "true")))

            assertEquals(listOf("Groceries", "Dining"), summary.categories.map { it.name })
            assertEquals("Checking", summary.accountName)
            assertFalse(summary.namesHidden)
        }

    @Test
    fun theNameSettingDoesNothingWithoutPrivacyMode() =
        withBudget { database ->
            val summary = assertNotNull(summary(database, open + ("privacyMaskNames" to "true")))

            assertEquals(listOf("Groceries", "Dining"), summary.categories.map { it.name })
        }

    @Test
    fun billsBeyondTheThreeShownAreCountedAndRangesAndRoughAmountsAreMarked() =
        runBlocking {
            val database = memoryDatabase()
            try {
                val repository = LocalBudgetRepository(database) { NOW }
                val extra =
                    listOf(
                        record("schedule", "water", """{"id":"water","name":"Water","next_date":"2026-12-01","amount":-3000}"""),
                        record("schedule", "phone", """{"id":"phone","name":"Phone","next_date":"2026-12-02","amount":-4000}"""),
                        record("schedule", "gym", """{"id":"gym","name":"Gym","next_date":"2026-12-03","amount":-2000}"""),
                    )
                repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records() + extra)
                val summary = assertNotNull(summary(database, open))

                assertEquals(3, summary.bills.size)
                assertEquals(upcomingBills(repository, BUDGET, TODAY).size - 3, summary.billsMore)
                assertTrue(summary.billsMore >= 1)
            } finally {
                database.close()
            }
        }

    @Test
    fun aRangeAndARoughAmountReachTheWatchMarkedAndHiddenAmountsLeaveThemOut() =
        runBlocking {
            val database = memoryDatabase()
            try {
                val repository = LocalBudgetRepository(database) { NOW }
                val schedules =
                    listOf(
                        record(
                            "schedule",
                            "range",
                            """{"id":"range","name":"Power","next_date":"2026-11-29","amount":{"num1":-9000,"num2":-5000}}""",
                        ),
                        record(
                            "schedule",
                            "rough",
                            """{"id":"rough","name":"Water","next_date":"2026-11-29","amount":-4000,"_rule":"rule-rough","rule":"rule-rough"}""",
                        ),
                        record(
                            "rule",
                            "rule-rough",
                            """{"id":"rule-rough","conditions":[{"field":"amount","op":"isapprox","value":-4000}],"actions":[]}""",
                        ),
                    )
                repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records() + schedules)
                val bill = assertNotNull(summary(database, open)).bills.first { it.name == "Power" }

                assertEquals(-9000L, bill.amountMinor)
                assertEquals(-5000L, bill.amountHighMinor)
                assertFalse(bill.approximate)
                val rough = assertNotNull(summary(database, open)).bills.first { it.name == "Water" }
                assertTrue(rough.approximate)
                assertNull(rough.amountHighMinor)
                val hidden = assertNotNull(summary(database, open + ("privacyModeEnabled" to "true"))).bills.first { it.name == "Power" }
                assertNull(hidden.amountMinor)
                assertNull(hidden.amountHighMinor)
                assertFalse(hidden.approximate)
            } finally {
                database.close()
            }
        }

    private fun records() =
        listOf(
            record("account", "checking", """{"id":"checking","name":"Checking","offbudget":false,"closed":false}"""),
            record("account", "old", """{"id":"old","name":"Old card","offbudget":false,"closed":true}"""),
            record("category", "groceries", """{"id":"groceries","name":"Groceries"}"""),
            record("category", "dining", """{"id":"dining","name":"Dining"}"""),
            record("category", "rent", """{"id":"rent","name":"Rent"}"""),
            record("payee", "cafe", """{"id":"cafe","name":"Corner Café"}"""),
            record("payee", "market", """{"id":"market","name":"Green Market"}"""),
            transaction("t1", "groceries", "market", -4500, "2026-11-20"),
            transaction("t2", "groceries", "market", -1200, "2026-11-18"),
            transaction("t3", "dining", "cafe", -800, "2026-11-25"),
            transaction("t4", "groceries", "cafe", -300, "2026-11-10"),
            transaction("t5", "rent", "market", -100000, "2026-11-01"),
            record(
                "schedule",
                "internet",
                """{"id":"internet","name":"Internet","next_date":"2026-11-30","amount":-6000,"completed":false}""",
            ),
            record("schedule", "salary", """{"id":"salary","name":"Salary","next_date":"2026-11-28","amount":250000}"""),
            record(
                "budget-month",
                "2026-11",
                """{"month":"2026-11","toBudget":7525,"totalBalance":32000,"categoryGroups":[""" +
                    """{"id":"food","name":"Food","categories":[""" +
                    """{"id":"groceries","name":"Groceries","budgeted":10000,"spent":-12000,"balance":-2000},""" +
                    """{"id":"dining","name":"Dining","budgeted":5000,"spent":-800,"balance":4200}]},""" +
                    """{"id":"home","name":"Home","categories":[{"id":"rent","name":"Rent","budgeted":0,"spent":0,"balance":0}]},""" +
                    """{"id":"income","name":"Income","is_income":true,"categories":[{"id":"pay","name":"Pay","budgeted":0}]}]}""",
            ),
        )

    private fun transaction(
        id: String,
        category: String,
        payee: String,
        amount: Long,
        date: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-1",
        bodyJson =
            """{"id":"$id","account":"checking","category":"$category","payee":"$payee","amount":$amount,"date":"$date"}""",
        generation = "generation-1",
        recordDate = date,
        accountId = "checking",
        categoryId = category,
        payeeId = payee,
        amountMinor = amount,
        budgetMonth = date.take(7),
    )

    private fun record(
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = type,
        recordId = id,
        revision = "revision-1",
        bodyJson = body,
        generation = "generation-1",
    )
}
