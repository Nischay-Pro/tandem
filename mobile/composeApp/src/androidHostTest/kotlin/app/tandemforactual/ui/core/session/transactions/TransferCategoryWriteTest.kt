package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.app.shell.formCategoryEntries
import app.tandemforactual.ui.app.shell.savedCategoryEntries
import app.tandemforactual.ui.app.shell.selectedIsIncomingTransfer
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.feature.review.setReviewCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A transfer that leaves the budget keeps its category, as in Actual; one between budget accounts has none. */
@RunWith(RobolectricTestRunner::class)
class TransferCategoryWriteTest {
    private class Budget(
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
    ) {
        suspend fun patch(): JsonObject =
            Json
                .parseToJsonElement(repository.readPendingWrites("budget-1").single { it.recordType == "transaction" }.patchJson)
                .jsonObject
    }

    private fun withBudget(block: suspend Budget.() -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, records)
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                Budget(repository, session).block()
            } finally {
                database.close()
            }
        }

    private val records =
        listOf(
            cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Checking","offbudget":false}"""),
            cachedRecord("account", "savings", "r2", """{"id":"savings","name":"Savings","offbudget":false}"""),
            cachedRecord("account", "brokerage", "r3", """{"id":"brokerage","name":"Brokerage","offbudget":true}"""),
            cachedRecord("payee", "to-checking", "r4", """{"id":"to-checking","name":"Checking","transfer_acct":"checking"}"""),
            cachedRecord("payee", "to-savings", "r5", """{"id":"to-savings","name":"Savings","transfer_acct":"savings"}"""),
            cachedRecord("payee", "to-brokerage", "r6", """{"id":"to-brokerage","name":"Brokerage","transfer_acct":"brokerage"}"""),
            cachedRecord("category", "investing", "r7", """{"id":"investing","name":"Investing"}"""),
            cachedRecord(
                "transaction",
                "invested",
                "r8",
                """{"id":"invested","account":"checking","amount":-25000,"date":"2026-11-10","payee":"to-brokerage",""" +
                    """"category":"investing","notes":"monthly","transferId":"other"}""",
            ),
            cachedRecord(
                "transaction",
                "unlinked",
                "r9",
                """{"id":"unlinked","account":"checking","amount":4000,"date":"2026-11-10","payee":"to-brokerage",""" +
                    """"category":null,"notes":"sold","transferId":null}""",
            ),
        )

    private suspend fun Budget.add(
        accountId: String,
        payeeId: String,
    ) = session.transactions.createTransaction(
        budgetId = "budget-1",
        accountId = accountId,
        payeeId = payeeId,
        categoryId = "investing",
        amountText = "-250.00",
        dateText = "2026-11-12",
        notes = "monthly",
        encryptionPassword = null,
        isTransfer = true,
    )

    private suspend fun Budget.edit(
        amountText: String = "250.00",
        accountId: String = "checking",
        payeeId: String = "to-brokerage",
    ) = session.transactions.updateTransaction(
        budgetId = "budget-1",
        transactionId = "invested",
        amountText = amountText,
        notes = "monthly",
        originalAmountMinor = -25_000L,
        transactionType = TRANSFER,
        accountId = accountId,
        payeeId = payeeId,
        categoryId = "investing",
        date = "2026-11-10",
        updateDetails = true,
    )

    @Test
    fun aNewTransferToAnOffBudgetAccountIsSavedWithItsCategory() =
        withBudget {
            assertTrue(add("checking", "to-brokerage"), session.transactionWriteMessage?.toString())
            assertEquals(JsonPrimitive("investing"), patch()["category"])
            assertEquals(JsonPrimitive(-25_000L), patch()["amount"])
        }

    @Test
    fun aNewTransferBetweenBudgetAccountsIsSavedWithoutACategory() =
        withBudget {
            assertTrue(add("checking", "to-savings"), session.transactionWriteMessage?.toString())
            assertEquals(JsonNull, patch()["category"])
        }

    @Test
    fun aNewTransferFromAnOffBudgetAccountIsSavedWithoutACategory() =
        withBudget {
            assertTrue(add("brokerage", "to-checking"), session.transactionWriteMessage?.toString())
            assertEquals(JsonNull, patch()["category"])
        }

    @Test
    fun editingATransferThatLeavesTheBudgetKeepsItsCategory() =
        withBudget {
            assertTrue(edit(amountText = "300.00"), session.transactionWriteMessage?.toString())
            assertEquals(mapOf<String, Any>("amount" to JsonPrimitive(-30_000L)), patch().toMap())
        }

    @Test
    fun pointingItAtABudgetAccountClearsItsCategory() =
        withBudget {
            assertTrue(edit(payeeId = "to-savings"), session.transactionWriteMessage?.toString())
            assertEquals(mapOf("payee" to JsonPrimitive("to-savings"), "category" to JsonNull), patch().toMap())
        }

    @Test
    fun movingItToAnOffBudgetAccountClearsItsCategory() =
        withBudget {
            assertTrue(edit(accountId = "brokerage", payeeId = "to-savings"), session.transactionWriteMessage?.toString())
            assertEquals(JsonNull, patch()["category"])
        }

    @Test
    fun anUnlinkedTransferIsCategorizedFromTheQueueWithoutChangingItsDirection() =
        withBudget {
            val item =
                TransactionItem(
                    payee = "Brokerage",
                    category = "",
                    dateLabel = "",
                    amountMinorUnits = 4_000L,
                    icon = "B",
                    accountId = "checking",
                    recordId = "unlinked",
                    notes = "sold",
                    dateIso = "2026-11-10",
                    payeeId = "to-brokerage",
                )
            val state = AppState().apply { selectedBudgetId = "budget-1" }
            assertTrue(session.setReviewCategory(state, item, "investing"), session.transactionWriteMessage?.toString())
            assertEquals(mapOf<String, Any>("category" to JsonPrimitive("investing")), patch().toMap())
        }

    @Test
    fun theSaveNoticeCountsATransferThatLeavesTheBudget() =
        withBudget {
            val state =
                AppState().apply {
                    newTransactionAccountId = "checking"
                    newTransactionPayeeId = "to-brokerage"
                    newTransactionCategoryId = "investing"
                    transactionType = TRANSFER
                    transactionAmount = "250.00"
                    transactionDate = "2026-11-12"
                }
            assertEquals(listOf(CategoryEntry("investing", "2026-11", -25_000L)), state.formCategoryEntries(session))
            assertEquals(
                listOf(CategoryEntry("investing", "2026-11", 25_000L)),
                state.formCategoryEntries(session, incomingTransfer = true),
            )
            state.newTransactionPayeeId = "to-savings"
            assertEquals(emptyList(), state.formCategoryEntries(session))
            state.newTransactionAccountId = "brokerage"
            assertEquals(emptyList(), state.formCategoryEntries(session))
        }

    @Test
    fun theSaveNoticeComparesWithWhatTheTransferHadBefore() =
        withBudget {
            val state =
                AppState().apply {
                    selectedTransactionAccountId = "checking"
                    selectedTransactionPayeeId = "to-brokerage"
                    selectedTransactionCategoryId = "investing"
                    selectedTransactionIsTransfer = true
                    selectedTransactionAmountMinor = 25_000L
                    selectedTransactionDate = "2026-11-10"
                }
            assertTrue(state.selectedIsIncomingTransfer(session))
            state.selectedTransactionIsTransfer = false
            assertTrue(state.selectedIsIncomingTransfer(session), "an unsent transfer is told by its payee")
            assertEquals(listOf(CategoryEntry("investing", "2026-11", 25_000L)), state.savedCategoryEntries(session))
            state.selectedTransactionPayeeId = "to-savings"
            assertEquals(emptyList(), state.savedCategoryEntries(session))
        }

    @Test
    fun aSplitPartThatStaysInTheBudgetTouchesNoCategory() =
        withBudget {
            val state =
                AppState().apply {
                    newTransactionAccountId = "checking"
                    transactionType = SPENDING
                    transactionAmount = "50.00"
                    transactionDate = "2026-11-12"
                    transactionSplit =
                        TransactionSplitDraft(
                            listOf(SplitLine(1, "30.00", "investing", "Investing"), SplitLine(2, "20.00", budgetTransfer = true)),
                        )
                }
            assertEquals(listOf(CategoryEntry("investing", "2026-11", -3_000L)), state.formCategoryEntries(session))
        }
}
