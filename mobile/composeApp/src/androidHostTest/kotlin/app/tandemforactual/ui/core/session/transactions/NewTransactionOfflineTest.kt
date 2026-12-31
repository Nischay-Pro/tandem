package app.tandemforactual.ui.core.session.transactions

import app.tandemforactual.api.client.closeBudgetAccount
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.observeLocalRecords
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.core.session.withSynchronizationLock
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.applyRejectedWrite
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.newEntryFormHolds
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.accounts.LoanPayment
import app.tandemforactual.ui.feature.accounts.LoanPaymentAttempt
import app.tandemforactual.ui.feature.accounts.LoanPaymentStep
import app.tandemforactual.ui.feature.accounts.writeLoanPaymentStep
import app.tandemforactual.ui.feature.sharedbills.recordPayment
import app.tandemforactual.ui.feature.sharedbills.shareTarget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_budget_data_unavailable
import app.tandemforactual.ui.generated.resources.session_transaction_add_rejected
import app.tandemforactual.ui.generated.resources.session_transaction_added
import app.tandemforactual.ui.generated.resources.session_transaction_already_replaced
import app.tandemforactual.ui.generated.resources.session_transaction_saved_waiting
import app.tandemforactual.ui.generated.resources.session_transactions_need_decision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET = OFFLINE_BUDGET
private const val WAIT_MILLIS = OFFLINE_WAIT_MILLIS
private const val SETTLE_MILLIS = 300L

@RunWith(RobolectricTestRunner::class)
class NewTransactionOfflineTest {
    private val server = EncryptedActualServer()

    @Test
    fun aSaveEndsAtOnceWhileTheServerNeverAnswersAndArrivesOnceItDoes() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }

            assertTrue(device.save(account, "Groceries"))

            assertFalse(device.session.isSavingTransaction)
            assertEquals(1, device.session.transactionRecords.size)
            assertEquals(1, device.session.pendingWrites.size)
            assertEquals(uiText(Res.string.session_transaction_saved_waiting), device.notices().single())
            server.held = null
            held.complete(Unit)
            device.awaitUntil { device.notices() == listOf(uiText(Res.string.session_transaction_added)) }
            device.awaitSent()
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            assertEquals(1, transactionsOnTheServer())
        }

    @Test
    fun savesMadeWhileASyncIsRunningEachArriveOnce() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }
            val running = async(Dispatchers.Default) { device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD) }

            assertTrue(device.save(account, "Groceries"))
            assertTrue(device.save(account, "Fuel"))

            server.held = null
            held.complete(Unit)
            running.await()
            device.awaitSent()
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            assertEquals(2, transactionsOnTheServer())
        }

    @Test
    fun openingAnotherBudgetRightAfterASaveKeepsTheChangeWithItsBudget() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }
            assertTrue(device.save(account, "Groceries"))

            val other = launch(Dispatchers.Default) { device.session.observeLocalRecords("budget-2") }
            device.awaitUntil { device.session.transactionRecords.isEmpty() }
            server.held = null
            held.complete(Unit)
            device.awaitUntil { checkNotNull(device.session.repository).readPendingWrites(BUDGET).isEmpty() }

            assertEquals(emptyList(), device.session.transactionRecords)
            assertEquals(1, transactionsOnTheServer())
            other.cancel()
        }

    @Test
    fun signingOutRightAfterASaveWaitsForTheChange() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }

            assertTrue(device.save(account, "Groceries"))

            assertFalse(device.session.signOutAndClearLocalData())
            assertNotNull(device.session.signOutError)
            server.held = null
            held.complete(Unit)
            device.awaitSent()
            assertEquals(1, transactionsOnTheServer())
            assertTrue(device.session.signOutAndClearLocalData())
        }

    /** The send gets its turn while the sign-out is still finding out that it has to be refused. */
    @Test
    fun aSendThatComesUpDuringARefusedSignOutStillGoesOut() =
        withAccount { device, account ->
            val turn = CompletableDeferred<Unit>()
            val taken = CompletableDeferred<Unit>()
            val holding =
                launch(Dispatchers.Default) {
                    device.session.withSynchronizationLock {
                        taken.complete(Unit)
                        turn.await()
                    }
                }
            taken.await()
            assertTrue(device.save(account, "Groceries"))
            // The sign-out's check for waiting changes stops here, so it stays under way.
            val queue = device.session.budgetQueue
            queue.budgetQueueRestoreMutex.lock()
            val signingOut = async(Dispatchers.Default) { device.session.signOutAndClearLocalData() }
            device.awaitUntil { device.session.isSigningOut }
            turn.complete(Unit)
            holding.join()
            delay(SETTLE_MILLIS)
            queue.budgetQueueRestoreMutex.unlock()

            assertFalse(signingOut.await())
            device.awaitSent()
            assertEquals(1, transactionsOnTheServer())
        }

    @Test
    fun aSyncTheServerRefusesLeavesTheChangeCountedAndSaysSo() =
        withAccount { device, account ->
            server.refusal = "file-has-reset"

            assertTrue(device.save(account, "Groceries"))
            device.awaitUntil { device.session.syncError != null }

            assertEquals(1, device.session.pendingWrites.size)
        }

    @Test
    fun theWaitingNoticeIsRewordedWhereItIsAndLaterNoticesStayInFront() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }
            assertTrue(device.save(account, "Groceries"))
            val waiting =
                device.session.transactions.undoNotices
                    .single()
                    .id
            device.session.transactions.showSaveNotice(
                BUDGET,
                null,
                uiText(Res.string.session_budget_data_unavailable),
                InlineMessageKind.INFO,
                null,
            )

            server.held = null
            held.complete(Unit)
            device.awaitSent()

            device.awaitUntil { device.notices().first() == uiText(Res.string.session_transaction_added) }
            assertEquals(
                waiting,
                device.session.transactions.undoNotices
                    .first()
                    .id,
            )
            assertEquals(uiText(Res.string.session_budget_data_unavailable), device.notices().last())
        }

    @Test
    fun aNoticeAlreadyGoneIsNotFollowedByAnother() =
        withAccount { device, account ->
            val held = CompletableDeferred<Unit>().also { server.held = it }
            assertTrue(device.save(account, "Groceries"))
            device.session.transactions.dismissUndoNotice(
                device.session.transactions.undoNotices
                    .single()
                    .id,
            )

            server.held = null
            held.complete(Unit)
            device.awaitSent()
            delay(SETTLE_MILLIS)

            assertEquals(emptyList(), device.notices())
        }

    @Test
    fun entriesTurnedDownShareOneNoticeThatGoesAsTheyAreResolved() =
        withAccount { device, account ->
            val savings = device.api.createBudgetAccount(BUDGET, "Savings", false, null, SEALED_COPY_PASSWORD)
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            device { other -> other.api.closeBudgetAccount(BUDGET, account, null, null, SEALED_COPY_PASSWORD) }
            val held = CompletableDeferred<Unit>().also { server.held = it }
            assertTrue(device.save(account, "Groceries"))
            assertTrue(device.save(account, "Fuel"))
            server.held = null
            held.complete(Unit)
            // Each waiting notice leaves as its own send returns, a moment after the entries show as turned down.
            device.awaitUntil { device.turnedDown()?.openRoute == AppRoute.PENDING_CHANGES && device.notices().isEmpty() }

            assertEquals(
                pluralUiText(Res.plurals.session_transactions_need_decision, 2, 2),
                device.turnedDown()?.message,
            )
            assertEquals(emptyList(), device.notices())
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            val (first, second) = device.session.pendingWrites.map { it.operationId }
            assertTrue(device.save(savings, "Groceries", replaces = first))

            assertEquals(second, device.turnedDown()?.openWriteId)
            assertEquals(uiText(Res.string.session_transaction_add_rejected), device.turnedDown()?.message)
            device.session.transactions.dismissUndoNotice(TURNED_DOWN_NOTICE_ID)
            assertNull(device.turnedDown())
        }

    @Test
    fun anEntryALaterSyncTurnsDownGetsTheNoticeToo() =
        withAccount { device, account ->
            device { other -> other.api.closeBudgetAccount(BUDGET, account, null, null, SEALED_COPY_PASSWORD) }
            server.down = true
            assertTrue(device.save(account, "Groceries"))
            device.awaitUntil { !device.session.isSyncing }
            delay(SETTLE_MILLIS)
            assertNull(device.turnedDown())

            server.down = false
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            device.session.loadLocalRecords(BUDGET)

            assertEquals(uiText(Res.string.session_transaction_add_rejected), device.turnedDown()?.message)
            device.session.transactions.dismissUndoNotice(TURNED_DOWN_NOTICE_ID)
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            assertNull(device.turnedDown())
        }

    @Test
    fun editFillsTheFormAndLeavesAGoneAccountEmptyAndMarked() =
        withAccount { device, account ->
            val write = device.rejected(account)
            val form = AppState().apply { selectedBudgetId = BUDGET }

            form.applyRejectedWrite(write, device.session)

            assertEquals("", form.newTransactionAccountId)
            assertEquals("", form.transactionAccount)
            assertFalse(form.replacedCategoryGone)
            assertEquals(form.formatAmount(1250L), form.transactionAmount)
            assertEquals("Groceries", form.transactionNotes)
            assertEquals("2026-11-12", form.transactionDate)
            assertEquals(write.operationId, form.replacesOperationId)
        }

    @Test
    fun onlySavingTheEditReplacesTheRejectedEntryAndOnlyOnce() =
        withAccount { device, account ->
            val savings = device.api.createBudgetAccount(BUDGET, "Savings", false, null, SEALED_COPY_PASSWORD)
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            val write = device.rejected(account)

            assertTrue(device.save(savings, "Something else"))
            device.awaitUntil { device.session.pendingWrites.map { it.operationId } == listOf(write.operationId) }
            assertTrue(device.save(savings, "Groceries", replaces = write.operationId))
            assertFalse(device.save(savings, "Groceries", replaces = write.operationId))

            assertEquals(uiText(Res.string.session_transaction_already_replaced), device.session.transactionWriteMessage)
            device.awaitSent()
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            assertEquals(2, transactionsOnTheServer())
        }

    @Test
    fun onlyAnEntryTheFormHoldsCompletelyCanBeEdited() =
        withAccount { device, account ->
            val savings = device.api.createBudgetAccount(BUDGET, "Savings", false, null, SEALED_COPY_PASSWORD)
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            val write = device.rejected(account)
            val payees = device.session.payeeRecords
            val patch = Json.parseToJsonElement(write.patchJson).jsonObject

            fun holds(
                field: String,
                value: JsonElement,
            ) = write.copy(patchJson = JsonObject(patch + (field to value)).toString()).newEntryFormHolds(payees)

            val text = JsonPrimitive("x")
            val yes = JsonPrimitive(true)
            val line = JsonObject(mapOf("amount" to JsonPrimitive(-1L), "category" to JsonNull))
            // Every field a new entry has, with a value of its own and whether the form keeps it.
            val fields =
                mapOf(
                    "account" to (text to true),
                    "amount" to (JsonPrimitive(-1L) to true),
                    "date" to (text to true),
                    "payee" to (JsonNull to true),
                    "category" to (text to true),
                    "notes" to (text to true),
                    "cleared" to (yes to false),
                    "subtransactions" to (JsonArray(listOf(line)) to true),
                    "rules_set_category" to (yes to true),
                    "teaches_categories" to (yes to true),
                    "id" to (text to false),
                    "reconciled" to (yes to false),
                    "importedId" to (text to false),
                    "importedPayee" to (text to false),
                    "payee_name" to (text to false),
                    "startingBalance" to (yes to false),
                    "schedule" to (text to false),
                    "transferId" to (text to false),
                    "isParent" to (yes to false),
                    "isChild" to (yes to false),
                    "parentId" to (text to false),
                )
            val known =
                newTransactionPatch(account, -1L, "2026-11-12", null, null, "").keys +
                    newTransactionOptimistic("id", account, -1L, "2026-11-12", null, null, "").keys

            assertEquals(emptySet(), known - fields.keys)
            fields.forEach { (field, case) -> assertEquals(case.second, holds(field, case.first), field) }
            assertFalse(holds("payee", JsonPrimitive(device.transferPayee(savings))))
            assertFalse(holds("payee", JsonPrimitive("gone")))
            assertFalse(holds("subtransactions", JsonArray(listOf(JsonObject(line + ("schedule" to text))))))
        }

    @Test
    fun editRestoresEveryLineOfASplitAndMarksAGoneCategory() =
        withAccount { device, account ->
            server.held = CompletableDeferred()
            val lines = listOf(NewSplitPart(-1000L, "", "first"), NewSplitPart(-250L, "", "second"))
            assertTrue(device.save(account, "Both", splitLines = lines))
            val write = device.session.pendingWrites.single()
            val form = AppState().apply { selectedBudgetId = BUDGET }

            form.applyRejectedWrite(write, device.session)

            val split = assertNotNull(form.transactionSplit)
            assertEquals(listOf(form.formatAmount(1000L), form.formatAmount(250L)), split.lines.map { it.amountText })
            assertEquals(listOf("first", "second"), split.lines.map { it.notes })

            form.applyRejectedWrite(
                write.copy(patchJson = write.patchJson.replaceFirst(""""category":null""", """"category":"gone"""")),
                device.session,
            )

            assertTrue(form.replacedCategoryGone)
        }

    @Test
    fun aLoanPaymentStopsWhenItsTransferIsTurnedDown() =
        withAccount { device, account ->
            val loan = device.api.createBudgetAccount(BUDGET, "Loan", false, null, SEALED_COPY_PASSWORD)
            device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
            device.session.loadLocalRecords(BUDGET)
            device { other -> other.api.closeBudgetAccount(BUDGET, loan, null, null, SEALED_COPY_PASSWORD) }
            val state =
                AppState().apply {
                    selectedBudgetId = BUDGET
                    encryptedPassword = SEALED_COPY_PASSWORD
                }
            val attempt = LoanPaymentAttempt(account, LoanPayment(1000L, 100L, 0L))
            val payee = device.transferPayee(loan)

            val written =
                withTimeout(WAIT_MILLIS) {
                    writeLoanPaymentStep(
                        state,
                        device.session,
                        BUDGET,
                        loan,
                        payee,
                        attempt,
                        LoanPaymentStep.TRANSFER,
                        "2026-11-12",
                    )
                }

            assertFalse(written)
            assertEquals(uiText(Res.string.session_transaction_add_rejected), device.session.transactionWriteMessage)
            assertNull(device.turnedDown())
        }

    @Test
    fun aSharedBillPaymentTurnedDownDoesNotShowAsPaid() =
        withAccount { device, account ->
            device { other -> other.api.closeBudgetAccount(BUDGET, account, null, null, SEALED_COPY_PASSWORD) }
            val state =
                AppState().apply {
                    selectedBudgetId = BUDGET
                    encryptedPassword = SEALED_COPY_PASSWORD
                }
            val member = SharedBillMember("Alex", "alex", 1000L)
            val bill = SharedBill("rent", "Rent", "rent", listOf(member), startMonth = "2026-11")

            val saved =
                withTimeout(
                    WAIT_MILLIS,
                ) { device.session.recordPayment(state.shareTarget(), bill, member, account, 1000L, "2026-11-12", "") }

            assertFalse(saved)
            assertEquals(emptyList(), PendingBillTags.shown(BUDGET, bill.tag, emptyList()))
        }

    private suspend fun <T> device(work: suspend (OfflineDevice) -> T): T = onOfflineDevice(server, work)

    private suspend fun transactionsOnTheServer(): Int = device { it.session.transactionRecords.size }

    private fun withAccount(work: suspend kotlinx.coroutines.CoroutineScope.(OfflineDevice, String) -> Unit) =
        runBlocking {
            device { device ->
                val account = device.api.createBudgetAccount(BUDGET, "Checking", false, null, SEALED_COPY_PASSWORD)
                device.session.synchronize(BUDGET, SEALED_COPY_PASSWORD)
                kotlinx.coroutines.coroutineScope { work(device, account) }
            }
        }
}
