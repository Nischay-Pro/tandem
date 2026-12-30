package app.tandemforactual.ui.core.session.transactions

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.ActualBudgetEdits
import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualMessageStore
import app.tandemforactual.data.actual.ActualTransactionOperations
import app.tandemforactual.data.actual.ActualWriter
import app.tandemforactual.data.actual.OperationStatus
import app.tandemforactual.data.actual.RULES_SET_CATEGORY
import app.tandemforactual.data.actual.TEACHES_CATEGORIES
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.bulkGroupOf
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.completeBudgetMutation
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findUncategorizedTransactions
import app.tandemforactual.data.store.findWrite
import app.tandemforactual.data.store.markWriteRejected
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.data.store.remapPendingPayeeReferences
import app.tandemforactual.data.store.teachesCategories
import app.tandemforactual.ui.app.shell.BudgetActions
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.automation.AutomationAmountFormat
import app.tandemforactual.ui.core.automation.AutomationTransactionInput
import app.tandemforactual.ui.core.automation.addAutomatedTransaction
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.testMissingNames
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.session.whileOpen
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.core.state.findSplit
import app.tandemforactual.ui.core.state.uncategorized
import app.tandemforactual.ui.core.ui.activityTransactionSubtitle
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.feature.accounts.LoanPayment
import app.tandemforactual.ui.feature.accounts.LoanPaymentAttempt
import app.tandemforactual.ui.feature.accounts.LoanPaymentStep
import app.tandemforactual.ui.feature.accounts.writeLoanPaymentStep
import app.tandemforactual.ui.feature.review.setReviewCategory
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_split_transfer
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** New transactions changed before they sync, sent to a real Actual budget as the next sync would. */
@RunWith(RobolectricTestRunner::class)
class UnsentTransactionEditTest {
    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    private class ActualBudget(
        path: String,
    ) {
        val db = ActualDatabase(AndroidSQLiteDriver().open(path))
        private val store = ActualMessageStore(db)
        private val writer = ActualWriter(store, store.loadClock().also(store::resetNode), { NOW }) { UUID.randomUUID().toString() }
        private val edits = ActualBudgetEdits(writer, { TODAY })
        val checking = edits.createAccount("Checking", false, null)
        val savings = edits.createAccount("Savings", false, null)
        val brokerage = edits.createAccount("Brokerage", true, null)
        val shop = edits.createPayee("Corner shop")
        val toSavings = text("SELECT id AS value FROM payees WHERE transfer_acct = ?", savings)
        val toBrokerage = text("SELECT id AS value FROM payees WHERE transfer_acct = ?", brokerage)
        val food = text("SELECT id AS value FROM categories WHERE name = ?", "Food")
        val bills = text("SELECT id AS value FROM categories WHERE name = ?", "Bills")
        val salary = text("SELECT id AS value FROM categories WHERE name = ?", "Income")

        fun text(
            sql: String,
            arg: String,
        ) = checkNotNull(db.first(sql, arg))["value"] as String

        fun createPayee(name: String): String = edits.createPayee(name)

        fun transaction(id: String): JsonObject = checkNotNull(ActualBudgetReader(db).transaction(id))

        fun apply(write: OutboxOperationEntity): JsonObject {
            assertEquals("CREATE", write.action)
            val sent = write.patchJson.toJson()
            val outcome =
                ActualTransactionOperations(writer).submit(
                    write.operationId,
                    write.recordId,
                    "create",
                    JsonObject(sent - TEACHES_CATEGORIES),
                    null,
                    learnCategories = TEACHES_CATEGORIES in sent,
                )
            assertEquals(OperationStatus.COMMITTED, outcome.status, outcome.toString())
            return transaction(write.recordId)
        }

        fun records(): List<RemoteBudgetRecord> =
            listOf(
                cachedRecord("account", checking, "a1", """{"id":"$checking","name":"Checking","offbudget":false}"""),
                cachedRecord("account", savings, "a2", """{"id":"$savings","name":"Savings","offbudget":false}"""),
                cachedRecord("account", brokerage, "a3", """{"id":"$brokerage","name":"Brokerage","offbudget":true}"""),
                cachedRecord("payee", shop, "p1", """{"id":"$shop","name":"Corner shop"}"""),
                cachedRecord("payee", toSavings, "p2", """{"id":"$toSavings","name":"Savings","transfer_acct":"$savings"}"""),
                cachedRecord("payee", toBrokerage, "p3", """{"id":"$toBrokerage","name":"Brokerage","transfer_acct":"$brokerage"}"""),
                cachedRecord("category", food, "c1", """{"id":"$food","name":"Food"}"""),
                cachedRecord("category", bills, "c2", """{"id":"$bills","name":"Bills"}"""),
                cachedRecord("category", salary, "c3", """{"id":"$salary","name":"Income"}"""),
                cachedRecord(
                    "transaction",
                    "received",
                    "t1",
                    """{"id":"received","account":"$checking","amount":3000,"date":"$TODAY","payee":"$toSavings","category":null,""" +
                        """"notes":null,"cleared":true,"transferId":"sent","subtransactions":[]}""",
                ),
                cachedRecord(
                    "transaction",
                    "withdrawn",
                    "t2",
                    """{"id":"withdrawn","account":"$checking","amount":3000,"date":"$TODAY","payee":"$toBrokerage","category":"$food",""" +
                        """"notes":null,"cleared":true,"transferId":"sold","subtransactions":[]}""",
                ),
            )
    }

    private class Phone(
        val actual: ActualBudget,
        val database: TandemDatabase,
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
    ) {
        suspend fun queued(): OutboxOperationEntity =
            repository.readPendingWrites(BUDGET).single { it.recordType == "transaction" && it.status == "queued" }

        suspend fun send(): JsonObject = actual.apply(checkNotNull(repository.claimNextWrite(BUDGET)))

        suspend fun add(
            amount: String = "-10.00",
            payeeId: String? = actual.shop,
            categoryId: String? = actual.food,
            splitLines: List<NewSplitPart>? = null,
            isTransfer: Boolean = false,
            rulesSetCategory: Boolean = false,
        ): String {
            val added =
                session.transactions.createTransaction(
                    budgetId = BUDGET,
                    accountId = actual.checking,
                    payeeId = payeeId,
                    categoryId = categoryId,
                    amountText = amount,
                    dateText = TODAY,
                    notes = "before",
                    encryptionPassword = null,
                    isTransfer = isTransfer,
                    splitLines = splitLines,
                    rulesSetCategory = rulesSetCategory,
                )
            assertTrue(added, session.transactionWriteMessage?.toString())
            return queued().recordId
        }

        suspend fun edit(
            amount: String,
            notes: String,
            type: String = SPENDING,
            payeeId: String? = actual.shop,
            categoryId: String? = actual.food,
            removeSplit: Boolean = false,
            shownAmount: Long? = null,
            learnCategories: Boolean = false,
        ) {
            val write = queued()
            val saved =
                session.transactions.updateTransaction(
                    budgetId = BUDGET,
                    transactionId = write.recordId,
                    amountText = amount,
                    notes = notes,
                    originalAmountMinor = shownAmount ?: checkNotNull(write.optimisticAmountMinor),
                    transactionType = type,
                    accountId = actual.checking,
                    payeeId = payeeId,
                    categoryId = categoryId,
                    date = TODAY,
                    updateDetails = true,
                    removeSplit = removeSplit,
                    learnCategories = learnCategories,
                )
            assertTrue(saved, session.transactionWriteMessage?.toString())
            val after = queued()
            if (bulkGroupOf(write.idempotencyKey) == null) {
                assertEquals(write.operationId, after.operationId)
            } else {
                assertNotEquals(write.operationId, after.operationId)
                assertEquals("superseded", repository.findWrite(write.operationId)?.status)
            }
        }

        suspend fun editSplit(edit: SplitEdit) =
            assertTrue(session.transactions.updateSplit(BUDGET, edit), session.transactionWriteMessage?.toString())

        /** Fails the queued add as an older build did after an edit, then asks for it to be sent again. */
        suspend fun rejectAndRetry() {
            val write = holdWholeRecord()
            repository.claimNextWrite(BUDGET)
            repository.markWriteRejected(write.operationId, INVALID_REQUEST_ERROR_CODE)
            assertNull(repository.findRecord(BUDGET, "transaction", write.recordId)?.localJson)

            session.conflicts.retryUncertainWrite(BUDGET, write.operationId, null)

            assertEquals(write.operationId, queued().operationId)
            assertNotNull(repository.findRecord(BUDGET, "transaction", write.recordId)?.localJson)
        }

        /** Leaves the queued add as editing it used to: its patch is the whole local record. */
        suspend fun holdWholeRecord(): OutboxOperationEntity {
            val write = queued()
            val whole = write.copy(patchJson = checkNotNull(write.optimisticJson))
            database.outboxDao().put(whole)
            return whole
        }
    }

    private fun withPhone(block: suspend Phone.() -> Unit) =
        runBlocking {
            val file = File.createTempFile("unsent-edits", ".sqlite")
            file.writeBytes(File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes())
            val actual = ActualBudget(file.path)
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, actual.records())
                val session = signedOutSession(database)
                session.whileOpen {
                    session.loadLocalRecords(BUDGET)
                    Phone(actual, database, repository, session).block()
                }
            } finally {
                database.close()
                actual.db.close()
                file.delete()
            }
        }

    @Test
    fun aFormSaveTeachesOnlyWhatItGivesAnUnsentTransactionToLearnFrom() =
        withPhone {
            add()
            edit("12.50", "after", learnCategories = true)
            assertFalse(queued().patchJson.teachesCategories())

            edit("12.50", "after", categoryId = actual.bills, learnCategories = true)
            assertTrue(queued().patchJson.teachesCategories())

            edit("13.00", "twice", categoryId = actual.bills, learnCategories = true)
            assertTrue(queued().patchJson.teachesCategories())
        }

    @Test
    fun editingANewTransactionTwiceSendsTheLastVersion() =
        withPhone {
            add(rulesSetCategory = true)
            edit("12.50", "after", payeeId = null, categoryId = actual.bills)
            edit("13.00", "twice", payeeId = null, categoryId = actual.bills)

            assertEquals(JsonPrimitive(true), queued().patchJson.toJson()[RULES_SET_CATEGORY])
            val sent = send()
            assertEquals(JsonPrimitive(-1_300), sent["amount"])
            assertEquals(JsonPrimitive("twice"), sent["notes"])
            assertEquals(JsonNull, sent["payee"])
            assertEquals(JsonPrimitive(actual.bills), sent["category"])
            assertEquals(JsonPrimitive(actual.checking), sent["account"])
            assertEquals(JsonPrimitive(TODAY), sent["date"])
        }

    @Test
    fun aNewPayeeItsOriginalTextAndTheClearedMarkSurviveAnEdit() =
        withPhone {
            val input =
                AutomationTransactionInput(
                    amount = "-4.20",
                    payee = "SQ *BLUE BOTTLE 1234",
                    category = "Food",
                    account = "Checking",
                    cleared = "true",
                    amountFormat = AutomationAmountFormat.PLAIN,
                )
            val added = addAutomatedTransaction(database, BUDGET, input, "test", TODAY, NOW)
            session.loadLocalRecords(BUDGET)
            edit("5.00", "flat white", payeeId = null)

            val sent = send()
            assertEquals(added.transactionId, sent.text("id"))
            assertEquals(JsonPrimitive(-500), sent["amount"])
            assertEquals(JsonPrimitive("flat white"), sent["notes"])
            assertEquals(JsonPrimitive(true), sent["cleared"])
            assertEquals(JsonPrimitive(actual.food), sent["category"])
            assertEquals("SQ *BLUE BOTTLE 1234", sent.text("importedPayee"))
            assertEquals("BLUE BOTTLE", actual.text("SELECT name AS value FROM payees WHERE id = ?", sent.text("payee")))
        }

    @Test
    fun editingANewSplitKeepsEachPartsNotesAndPayee() =
        withPhone {
            val id = add(categoryId = null, payeeId = null, splitLines = parts())
            val record = checkNotNull(repository.findRecord(BUDGET, "transaction", id))
            val split = checkNotNull(findSplit(listOf(record), id, { it }, { amountText(it) }))
            val lines =
                TransactionSplitDraft(split.lines)
                    .setAmount(1, "7.00")
                    .setAmount(2, "3.00")
                    .editedLines({ it.replace(".", "").toLong() }, income = false)
            editSplit(SplitEdit(id, lines, -1_000L, "after", null))

            val sent = send()
            assertEquals(JsonPrimitive(true), sent["isParent"])
            assertEquals(JsonPrimitive("after"), sent["notes"])
            val sentParts = sent.getValue("subtransactions").jsonArray.map { it.jsonObject }
            val food = sentParts.single { it["category"] == JsonPrimitive(actual.food) }
            assertEquals(JsonPrimitive(-700), food["amount"])
            assertEquals(JsonPrimitive("milk"), food["notes"])
            assertEquals(JsonPrimitive(actual.shop), food["payee"])
            val bills = sentParts.single { it["category"] == JsonPrimitive(actual.bills) }
            assertEquals(JsonPrimitive(-300), bills["amount"])
            assertEquals(JsonNull, bills["payee"])
        }

    @Test
    fun aNewSplitCanBecomeOneTransactionOrATransfer() =
        withPhone {
            val id = add(categoryId = null, splitLines = parts())
            editSplit(SplitEdit(id, emptyList(), -1_000L, "whole", actual.shop, unsplitCategoryId = actual.food))
            val whole = send()
            assertEquals(JsonPrimitive(false), whole["isParent"])
            assertEquals(JsonPrimitive(actual.food), whole["category"])
            assertEquals(JsonPrimitive(actual.shop), whole["payee"])

            add(categoryId = null, splitLines = parts())
            edit("10.00", "moved", type = TRANSFER, payeeId = actual.toSavings, categoryId = null, removeSplit = true)
            val moved = send()
            assertEquals(JsonPrimitive(false), moved["isParent"])
            assertEquals(JsonPrimitive(1_000), actual.transaction(moved.text("transferId"))["amount"])
        }

    @Test
    fun editedNewTransfersKeepTheirDirection() =
        withPhone {
            add(amount = "-20.00", payeeId = actual.toSavings, categoryId = null, isTransfer = true)
            edit("25.00", "out", type = TRANSFER, payeeId = actual.toSavings, categoryId = null)
            val out = send()
            assertEquals(JsonPrimitive(-2_500), out["amount"])
            assertEquals(JsonPrimitive(2_500), actual.transaction(out.text("transferId"))["amount"])

            assertTrue(session.transactions.duplicateTransactions(BUDGET, listOf("received")))
            edit("35.00", "in", type = TRANSFER, payeeId = actual.toSavings, categoryId = null)
            edit("35.00", "in twice", type = TRANSFER, payeeId = actual.toSavings, categoryId = null, shownAmount = -3_500L)
            val received = send()
            assertEquals(JsonPrimitive(3_500), received["amount"])
            assertEquals(JsonPrimitive(-3_500), actual.transaction(received.text("transferId"))["amount"])
        }

    @Test
    fun editedNewTransfersThatCrossTheBudgetKeepTheirCategoryAndDirection() =
        withPhone {
            add(amount = "-20.00", payeeId = actual.toBrokerage, isTransfer = true)
            edit("25.00", "out", type = TRANSFER, payeeId = actual.toBrokerage)
            edit("25.00", "out twice", type = TRANSFER, payeeId = actual.toBrokerage, categoryId = actual.bills)
            val out = send()
            assertEquals(JsonPrimitive(-2_500), out["amount"])
            assertEquals(JsonPrimitive(actual.bills), out["category"])
            val bought = actual.transaction(out.text("transferId"))
            assertEquals(JsonPrimitive(2_500), bought["amount"])
            assertEquals(JsonNull, bought["category"])

            assertTrue(session.transactions.duplicateTransactions(BUDGET, listOf("withdrawn")))
            edit("35.00", "in", type = TRANSFER, payeeId = actual.toBrokerage)
            val received = send()
            assertEquals(JsonPrimitive(3_500), received["amount"])
            assertEquals(JsonPrimitive(actual.food), received["category"])
            assertEquals(JsonPrimitive(-3_500), actual.transaction(received.text("transferId"))["amount"])

            add(amount = "-20.00", payeeId = actual.toBrokerage, isTransfer = true)
            edit("20.00", "saved instead", type = TRANSFER, payeeId = actual.toSavings)
            assertEquals(JsonNull, queued().patchJson.toJson()["category"])
            assertEquals(JsonNull, send()["category"])
        }

    @Test
    fun bulkEditsAndUndoStillSendAfterAnEdit() =
        withPhone {
            val id = add()
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf(id), BulkTransactionEdit.SetCleared(true)))
            edit("11.00", "after")
            assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf(id), BulkTransactionEdit.SetCategory(actual.bills)))
            checkNotNull(session.transactions.undoNotice?.undo).invoke()
            assertTrue(session.transactions.deleteTransactionsWithUndo(BUDGET, setOf(id)))
            session.transactions.undoTransactionDeletes(checkNotNull(session.transactions.undoNotice))

            val sent = send()
            assertEquals(JsonPrimitive(-1_100), sent["amount"])
            assertEquals(JsonPrimitive("after"), sent["notes"])
            assertEquals(JsonPrimitive(true), sent["cleared"])
            assertEquals(JsonPrimitive(actual.food), sent["category"])
        }

    @Test
    fun aRefundInASpendingCategoryKeepsItsSignAndCategoryWhenEditedAndSent() =
        withPhone {
            add(amount = "25.00", categoryId = actual.food)
            assertEquals(2_500L, queued().optimisticAmountMinor)
            edit("30.00", "refund", type = INCOME, categoryId = actual.food)
            assertEquals(JsonPrimitive(actual.food), queued().patchJson.toJson()["category"])

            val sent = send()

            assertEquals(JsonPrimitive(3_000), sent["amount"])
            assertEquals(JsonPrimitive(actual.food), sent["category"])
        }

    @Test
    fun aChargeInAnIncomeCategoryKeepsItsSignAndCategoryWhenEditedAndSent() =
        withPhone {
            add(amount = "-25.00", categoryId = actual.salary)
            edit("30.00", "correction", type = SPENDING, categoryId = actual.salary)

            val sent = send()

            assertEquals(JsonPrimitive(-3_000), sent["amount"])
            assertEquals(JsonPrimitive(actual.salary), sent["category"])
        }

    @Test
    fun anAddHeldAsAWholeRecordCanBeEditedAndSent() =
        withPhone {
            add()
            holdWholeRecord()
            edit("14.00", "again")

            val sent = send()
            assertEquals(JsonPrimitive(-1_400), sent["amount"])
            assertEquals(JsonPrimitive("again"), sent["notes"])
            assertEquals(JsonPrimitive(actual.shop), sent["payee"])
        }

    @Test
    fun aRejectedAddWithAnExistingPayeeComesBackAndSends() =
        withPhone {
            add()
            edit("10.50", "edited")
            rejectAndRetry()

            val sent = send()
            assertEquals(JsonPrimitive(-1_050), sent["amount"])
            assertEquals(JsonPrimitive("edited"), sent["notes"])
            assertEquals(JsonPrimitive(actual.shop), sent["payee"])
            assertEquals(JsonPrimitive(actual.food), sent["category"])
        }

    @Test
    fun aRejectedAddWithAPayeeTypedByNameComesBackAndSends() =
        withPhone {
            val typed = checkNotNull(session.budgetEdits.createBudgetPayee(BUDGET, "Night market", null))
            add(payeeId = typed)
            edit("10.50", "edited", payeeId = typed)
            holdWholeRecord()
            val created = actual.createPayee("Night market")
            val creation = repository.readBudgetMutationQueue().items.single { it.action == "CREATE_PAYEE" }
            assertTrue(repository.beginBudgetMutation(creation.operationId))
            repository.completeBudgetMutation(creation.operationId)
            repository.remapPendingPayeeReferences(BUDGET, typed, created)
            rejectAndRetry()

            val sent = send()
            assertEquals(JsonPrimitive(created), sent["payee"])
            assertEquals(JsonPrimitive("edited"), sent["notes"])
        }

    @Test
    fun aRejectedAutomationAddKeepsItsNewPayeesName() =
        withPhone {
            val input =
                AutomationTransactionInput(
                    amount = "-4.20",
                    payee = "Night market",
                    account = "Checking",
                    amountFormat = AutomationAmountFormat.PLAIN,
                )
            addAutomatedTransaction(database, BUDGET, input, "test", TODAY, NOW)
            session.loadLocalRecords(BUDGET)
            edit("5.00", "edited", payeeId = null, categoryId = null)
            rejectAndRetry()

            val sent = send()
            assertEquals("Night market", actual.text("SELECT name AS value FROM payees WHERE id = ?", sent.text("payee")))
            assertEquals(JsonPrimitive("edited"), sent["notes"])
        }

    @Test
    fun aRejectedTwoPartSplitComesBackAndSends() =
        withPhone {
            val id = add(categoryId = null, splitLines = parts())
            val lines = listOf(SplitEditLine(null, -700L, actual.food, "milk"), SplitEditLine(null, -300L, actual.bills))
            editSplit(SplitEdit(id, lines, -1_000L, "edited", actual.shop))
            rejectAndRetry()

            val sent = send()
            assertEquals(JsonPrimitive(true), sent["isParent"])
            assertEquals(JsonPrimitive("edited"), sent["notes"])
            val sentParts = sent.getValue("subtransactions").jsonArray.map { it.jsonObject }
            assertEquals(
                setOf(JsonPrimitive(actual.food) to JsonPrimitive(-700), JsonPrimitive(actual.bills) to JsonPrimitive(-300)),
                sentParts.map { it["category"] to it["amount"] }.toSet(),
            )
            assertEquals(JsonPrimitive("milk"), sentParts.single { it["category"] == JsonPrimitive(actual.food) }["notes"])
        }

    @Test
    fun clearingThePayeeDoesNotBringBackANewPayeesName() =
        withPhone {
            suspend fun addNamed(): String {
                val input =
                    AutomationTransactionInput(
                        amount = "-4.20",
                        payee = "Night market",
                        account = "Checking",
                        amountFormat = AutomationAmountFormat.PLAIN,
                    )
                return addAutomatedTransaction(database, BUDGET, input, "test", TODAY, NOW)
                    .transactionId
                    .also { session.loadLocalRecords(BUDGET) }
            }
            addNamed()
            edit("4.20", "picked", categoryId = null)
            edit("4.20", "cleared", payeeId = null, categoryId = null)
            assertEquals(JsonNull, send()["payee"])

            val id = addNamed()
            for (payeeId in listOf(actual.shop, null)) {
                assertTrue(session.transactions.applyBulkEdit(BUDGET, listOf(id), BulkTransactionEdit.SetPayee(payeeId)))
            }
            assertEquals(JsonNull, send()["payee"])
        }

    @Test
    fun savingAnIncomingTransferTwiceFromOneScreenKeepsItsDirection() =
        withPhone {
            assertTrue(session.transactions.duplicateTransactions(BUDGET, listOf("received")))
            val state =
                AppState().apply {
                    selectedBudgetId = BUDGET
                    selectedTransactionRecordId = queued().recordId
                    selectedTransactionAmountMinor = 3_000L
                    selectedTransactionPayeeId = actual.toSavings
                    newTransactionPayeeId = actual.toSavings
                    newTransactionAccountId = actual.checking
                    transactionDate = TODAY
                    transactionType = TRANSFER
                }
            val navigation =
                AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
            val job = Job()
            val scope = CoroutineScope(currentCoroutineContext() + job)
            val actions = BudgetActions(state, session, navigation, scope, TandemHaptics(NoHaptics, enabled = true))
            for (notes in listOf("once", "twice")) {
                state.transactionAmount = "35.00"
                state.transactionNotes = notes
                val results = mutableListOf<Boolean>()
                actions.saveTransaction(null) { results += it }
                job.children.forEach { it.join() }
                assertEquals(listOf(true), results, session.transactionWriteMessage?.toString())
                assertEquals(3_500L, state.selectedTransactionAmountMinor)
            }
            job.cancel()

            val sent = send()
            assertEquals(JsonPrimitive(3_500), sent["amount"])
            assertEquals(JsonPrimitive("twice"), sent["notes"])
        }

    private suspend fun Phone.shownItem(id: String) =
        buildLiveTransactionItems(
            listOf(checkNotNull(repository.findRecord(BUDGET, "transaction", id))),
            session.accountRecords,
            session.payeeRecords,
            session.categoryRecords,
            null,
            null,
            TODAY,
            ENGLISH_TRANSACTION_DATE_LABELS,
            testMissingNames(),
        ).single()

    @Test
    fun anUnsentTransferOpensAsATransferAndSavesWithoutPickingItsAccountAgain() =
        withPhone {
            val id = add(amount = "-20.00", payeeId = actual.toSavings, categoryId = null, isTransfer = true)
            val item = shownItem(id)
            assertTrue(item.isTransfer)
            assertEquals(TRANSFER, activityTransactionSubtitle(item.copy(notes = ""), showAccount = false, TRANSFER))
            val state = AppState().apply { selectedBudgetId = BUDGET }
            val navigation =
                AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
            openTransaction(state, navigation, item, isLive = true, navigate = false)
            assertEquals(TRANSFER, state.transactionType)
            assertEquals("Savings", state.transactionPayee)

            state.transactionAmount = "25.00"
            val job = Job()
            val scope = CoroutineScope(currentCoroutineContext() + job)
            val results = mutableListOf<Boolean>()
            val actions = BudgetActions(state, session, navigation, scope, TandemHaptics(NoHaptics, enabled = true))
            actions.saveTransaction(null) { results += it }
            job.children.forEach { it.join() }
            job.cancel()
            assertEquals(listOf(true), results, session.transactionWriteMessage?.toString())

            val sent = send()
            assertEquals(JsonPrimitive(-2_500), sent["amount"])
            assertEquals(JsonPrimitive(false), sent["isParent"])
            assertEquals(JsonPrimitive(2_500), actual.transaction(sent.text("transferId"))["amount"])
        }

    @Test
    fun aTransferIsNeverSplitIntoTransfers() =
        withPhone {
            val id = add(amount = "-10.00", payeeId = actual.toSavings, categoryId = null, isTransfer = true)
            val lines = listOf(SplitEditLine(null, -700L, actual.food), SplitEditLine(null, -300L, actual.bills))
            assertFalse(session.transactions.updateSplit(BUDGET, SplitEdit(id, lines, -1_000L, "split", actual.toSavings)))
            assertEquals(uiText(Res.string.session_split_transfer), session.transactionWriteMessage)
            editSplit(SplitEdit(id, lines, -1_000L, "bought", actual.shop))

            val sent = send()
            assertEquals(JsonPrimitive(true), sent["isParent"])
            assertEquals(JsonNull, sent["transferId"])
            assertEquals(JsonPrimitive(actual.shop), sent["payee"])
        }

    @Test
    fun anUncategorizedTransferThatLeavesTheBudgetIsReviewedAndSentWithItsCategory() =
        withPhone {
            val id = add(amount = "-20.00", payeeId = actual.toBrokerage, categoryId = null, isTransfer = true)
            assertTrue(repository.findUncategorizedTransactions(BUDGET).any { it.recordId == id })
            val item = shownItem(id)
            assertEquals(listOf(item), listOf(item).uncategorized())
            val state = AppState().apply { selectedBudgetId = BUDGET }
            assertTrue(session.setReviewCategory(state, item, actual.food), session.transactionWriteMessage?.toString())
            assertTrue(repository.findUncategorizedTransactions(BUDGET).none { it.recordId == id })

            val sent = send()
            assertEquals(JsonPrimitive(-2_000), sent["amount"])
            assertEquals(JsonPrimitive(actual.food), sent["category"])
            assertEquals(JsonPrimitive(2_000), actual.transaction(sent.text("transferId"))["amount"])
        }

    @Test
    fun aLoanPaymentsTransferTakesTheChosenCategory() =
        withPhone {
            val attempt = LoanPaymentAttempt(actual.checking, LoanPayment(9_000, 1_000, 0), categoryId = actual.bills)
            val recorded =
                writeLoanPaymentStep(
                    AppState(),
                    session,
                    BUDGET,
                    actual.brokerage,
                    actual.toBrokerage,
                    attempt,
                    LoanPaymentStep.TRANSFER,
                    TODAY,
                )
            assertTrue(recorded, session.transactionWriteMessage?.toString())

            val sent = send()
            assertEquals(JsonPrimitive(-10_000), sent["amount"])
            assertEquals(JsonPrimitive(actual.bills), sent["category"])
            assertEquals(JsonNull, actual.transaction(sent.text("transferId"))["category"])
        }

    private fun Phone.parts() = listOf(NewSplitPart(-600L, actual.food, "milk", actual.shop), NewSplitPart(-400L, actual.bills))

    private companion object {
        const val BUDGET = "budget-1"
        const val TODAY = "2026-11-12"
        const val NOW = 1_794_470_400_000L

        fun String.toJson(): JsonObject = Json.parseToJsonElement(this).jsonObject

        fun JsonObject.text(field: String): String = getValue(field).jsonPrimitive.content

        fun amountText(minor: Long): String = "${abs(minor) / 100}.${(abs(minor) % 100).toString().padStart(2, '0')}"
    }
}
