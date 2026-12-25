package app.tandemforactual.ui.app.shell

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.claimNextWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.markWriteCommitted
import app.tandemforactual.data.store.markWriteRejected
import app.tandemforactual.data.store.markWriteUncertain
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.blockedTransactionEditMessage
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.budget.remapCreatedIds
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_already_saved
import app.tandemforactual.ui.generated.resources.transaction_already_saved_changed
import app.tandemforactual.ui.generated.resources.transaction_already_saved_waiting
import app.tandemforactual.ui.generated.resources.transaction_saved_earlier_differs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetActionsDraftIdTest {
    private object NoHaptics : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    private class Rig(
        val repository: LocalBudgetRepository,
        val session: TandemMobileSession,
        val state: AppState,
        val job: Job,
    ) {
        var backs = 0
        lateinit var actions: BudgetActions

        suspend fun transactionWrites() = repository.budgetWrites("budget-1").filter { it.recordType == "transaction" }

        suspend fun savedAmount() =
            repository
                .findRecord("budget-1", "transaction", "draft-1")
                ?.recordBody()
                ?.longValue("amount")

        /** The notice in front; the first save's own may still be behind it. */
        fun closingNotice(): UiText? = session.transactions.undoNotice?.message

        suspend fun saveFromTheForm() {
            actions.createTransaction(confirmedFutureDate = null, addAnother = false)
            job.children.forEach { it.join() }
        }
    }

    private val records =
        listOf(
            cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Everyday Checking","offbudget":false}"""),
            cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}"""),
            cachedRecord("payee", "acme", "r4", """{"id":"acme","name":"Acme Market"}"""),
            cachedRecord("category", "dining", "r3", """{"id":"dining","name":"Dining"}"""),
        )

    private fun withRig(block: suspend Rig.() -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, records)
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                val state =
                    AppState().apply {
                        selectedBudgetId = "budget-1"
                        newTransactionAccountId = "checking"
                        newTransactionCategoryId = "groceries"
                        transactionDate = "2026-11-12"
                        transactionAmount = "42.50"
                        newTransactionSubmissionId = "draft-1"
                    }
                val job = Job()
                val rig = Rig(repository, session, state, job)
                val feedback = session.feedback.budgetActionFeedbackState
                feedback.changeRoute(AppRouteEntry(AppRoute.NEW_TRANSACTION, 1))
                val navigation =
                    AppNavigation(
                        open = {},
                        reset = {},
                        replaceTop = {},
                        newTransaction = {},
                        selectTab = {},
                        back = {
                            rig.backs += 1
                            feedback.changeRoute(AppRouteEntry(AppRoute.ACTIVITY, 1L + rig.backs + 1))
                        },
                        backToList = {},
                    )
                val scope = CoroutineScope(currentCoroutineContext() + job)
                rig.actions = BudgetActions(state, session, navigation, scope, TandemHaptics(NoHaptics, true))
                rig.block()
                job.cancel()
            } finally {
                database.close()
            }
        }

    private suspend fun Rig.writeDraftOnce(splitLines: List<NewSplitPart>? = null) =
        assertTrue(
            session.transactions.createTransaction(
                budgetId = "budget-1",
                accountId = "checking",
                payeeId = null,
                categoryId = "groceries",
                amountText = "-42.50",
                dateText = "2026-11-12",
                notes = "",
                encryptionPassword = null,
                transactionId = "draft-1",
                operationId = "draft-1",
                splitLines = splitLines,
            ),
        )

    private suspend fun Rig.commitDraft(
        body: String =
            """{"id":"draft-1","account":"checking","amount":-4250,"date":"2026-11-12",""" +
                """"payee":null,"category":"groceries","notes":""}""",
    ) {
        repository.claimNextWrite("budget-1")
        repository.markWriteCommitted("draft-1", cachedRecord("transaction", "draft-1", "r9", body))
        session.loadLocalRecords("budget-1")
    }

    private fun splitOf(vararg lines: Pair<String, String>) =
        TransactionSplitDraft(lines.mapIndexed { index, (amount, category) -> SplitLine(index + 1, amount, category) })

    private fun Rig.assertClosedWith(message: StringResource) {
        assertEquals(1, backs)
        assertEquals("", state.newTransactionSubmissionId)
        assertEquals(uiText(message), closingNotice())
    }

    @Test
    fun aDraftSavedAgainWithTheSameDetailsClosesWithoutAnotherWrite() =
        withRig {
            writeDraftOnce()

            saveFromTheForm()

            assertEquals(1, transactionWrites().size)
            assertClosedWith(Res.string.transaction_already_saved_waiting)
        }

    @Test
    fun aQueuedEntryTakesTheCorrectionAsAnEditAndStaysOne() =
        withRig {
            writeDraftOnce()
            state.transactionAmount = "19.00"

            saveFromTheForm()

            assertEquals(-1_900L, savedAmount())
            assertEquals(1, transactionWrites().size)
            assertClosedWith(Res.string.transaction_already_saved_changed)
        }

    @Test
    fun anUncertainEntryRefusesTheCorrectionAndKeepsTheFormOpen() =
        withRig {
            writeDraftOnce()
            repository.claimNextWrite("budget-1")
            repository.markWriteUncertain("draft-1", "network-error")
            state.transactionAmount = "19.00"

            saveFromTheForm()

            assertEquals(-4_250L, savedAmount())
            assertEquals(0, backs)
            assertEquals("19.00", state.transactionAmount)
            assertEquals("draft-1", state.newTransactionSubmissionId)
            assertEquals(blockedTransactionEditMessage(UNCERTAIN_STATUS), session.transactionWriteMessage)
        }

    @Test
    fun changedSplitLinesWithTheSameTotalKeepTheFormOpen() =
        withRig {
            writeDraftOnce(listOf(NewSplitPart(-3_000L, "groceries"), NewSplitPart(-1_250L, "dining")))
            state.transactionSplit = splitOf("20.00" to "groceries", "22.50" to "dining")

            saveFromTheForm()

            assertEquals(0, backs)
            assertEquals(uiText(Res.string.transaction_saved_earlier_differs), session.transactionWriteMessage)
            assertEquals(1, transactionWrites().size)
        }

    private val serverSplit =
        """{"id":"draft-1","account":"checking","amount":-4250,"date":"2026-11-12","payee":"acme","category":null,"notes":"",""" +
            """"is_parent":true,"subtransactions":[""" +
            """{"id":"draft-1/a","amount":-3000,"category":"groceries","payee":"acme","notes":""},""" +
            """{"id":"draft-1/b","amount":-1250,"category":"dining","payee":"acme","notes":""}]}"""

    private suspend fun Rig.commitSplitWithPayee() {
        writeDraftOnce(listOf(NewSplitPart(-3_000L, "groceries"), NewSplitPart(-1_250L, "dining")))
        commitDraft(serverSplit)
        state.newTransactionPayeeId = "acme"
    }

    @Test
    fun aCommittedSplitWithTheParentsPayeeSavedAgainUnchangedSaysAlreadySaved() =
        withRig {
            commitSplitWithPayee()
            state.transactionSplit = splitOf("30.00" to "groceries", "12.50" to "dining")

            saveFromTheForm()

            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved), closingNotice())
        }

    @Test
    fun aSplitWhoseNewPayeeGotItsRealIdMeanwhileIsTheSameEntry() =
        withRig {
            commitSplitWithPayee()
            val temporaryId = checkNotNull(session.budgetEdits.createBudgetPayee("budget-1", "Corner Bakery", null))
            val create =
                QueuedBudgetReorder(
                    "budget-1",
                    "payees",
                    BudgetReorderKind.CREATE_PAYEE,
                    temporaryId,
                    null,
                    emptyList(),
                    null,
                    name = "Corner Bakery",
                )
            session.budgetQueue.remapCreatedIds(create, null, null, "acme", null)
            session.loadLocalRecords("budget-1")
            state.newTransactionPayeeId = temporaryId
            state.transactionSplit = splitOf("30.00" to "groceries", "12.50" to "dining")

            saveFromTheForm()

            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved), closingNotice())
        }

    @Test
    fun aCommittedSplitWithTheParentsPayeeStaysOpenWhenOneLineChanged() =
        withRig {
            commitSplitWithPayee()
            state.transactionSplit = splitOf("20.00" to "groceries", "22.50" to "dining")

            saveFromTheForm()

            assertEquals(0, backs)
            assertEquals(uiText(Res.string.transaction_saved_earlier_differs), session.transactionWriteMessage)
        }

    @Test
    fun aCommittedEntrySavedAgainWithTheSameDetailsSaysAlreadySaved() =
        withRig {
            writeDraftOnce()
            commitDraft()

            saveFromTheForm()

            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved), closingNotice())
        }

    @Test
    fun aCommittedEntryStoredWithAnEmptySplitListIsTheSameEntry() =
        withRig {
            writeDraftOnce()
            commitDraft(
                """{"id":"draft-1","account":"checking","amount":-4250,"date":"2026-11-12","payee":null,""" +
                    """"category":"groceries","notes":"","is_parent":false,"subtransactions":[]}""",
            )

            saveFromTheForm()

            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved), closingNotice())
        }

    @Test
    fun aDateTheEditNormalisesIsTheSameEntry() =
        withRig {
            writeDraftOnce()
            commitDraft()
            state.transactionDate = " 2026-11-12 "

            saveFromTheForm()

            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved), closingNotice())
        }

    @Test
    fun aCommittedEntryTakesTheCorrectionAsAnEdit() =
        withRig {
            writeDraftOnce()
            commitDraft()
            state.transactionAmount = "19.00"

            saveFromTheForm()

            assertEquals(-1_900L, savedAmount())
            assertEquals(1, backs)
            assertEquals(uiText(Res.string.transaction_already_saved_changed), closingNotice())
        }

    @Test
    fun aWriteTheServerTurnedDownLetsTheSameSaveWriteASecondEntryUnderANewId() =
        withRig {
            writeDraftOnce()
            repository.claimNextWrite("budget-1")
            repository.markWriteRejected("draft-1", INVALID_REQUEST_ERROR_CODE)
            state.transactionAmount = "19.00"

            saveFromTheForm()

            val writes = transactionWrites()
            assertEquals(2, writes.size)
            assertEquals(1, writes.count { it.operationId == "draft-1" })
            assertNotEquals("draft-1", writes.single { it.operationId != "draft-1" }.operationId)
            assertEquals(1, backs)
        }
}
