package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PaymentCandidate
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.PendingBillTags
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sharedbills.SuggestedPayments
import app.tandemforactual.ui.feature.sharedbills.confirmShare
import app.tandemforactual.ui.feature.sharedbills.dismissShare
import app.tandemforactual.ui.feature.sharedbills.shareTarget
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_marked_not_a_share
import app.tandemforactual.ui.generated.resources.shared_bills_tagged_share
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Confirming or dismissing a "Might be a share" suggestion is saved, counts for the person and can be undone. */
@RunWith(RobolectricTestRunner::class)
class SharedBillSuggestionsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val today = platformTodayIsoDate()
    private val budgetId = "shared-bill-suggestions-${System.nanoTime()}"
    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 100L }
    private val session = TandemMobileSession(TandemApiClient(), database, { 100L })
    private val state = AppState().apply { selectedBudgetId = budgetId }
    private val sam = SharedBillMember("Sam", "sam", 3_000, "Zelle from Sam")
    private val bill = SharedBill("bill-1", "Zzphone", "zzphone", listOf(sam), startMonth = today.take(7))
    private val payment = PaymentCandidate("t1", today, 3_000, "Zelle from Sam", "")
    private val live =
        listOf(
            TransactionItem(
                payee = "Zelle from Sam",
                category = "",
                dateLabel = "",
                amountMinorUnits = 3_000,
                icon = "Z",
                recordId = "t1",
                dateIso = today,
            ),
        )

    @After
    fun stopSessionWork() =
        runBlocking {
            session.sessionScope.coroutineContext.job
                .cancelAndJoin()
        }

    private fun seed() =
        runBlocking {
            repository.applyFullSnapshot(
                budgetId,
                "generation-1",
                "cursor-1",
                null,
                listOf(
                    RemoteBudgetRecord(
                        budgetId = budgetId,
                        recordType = "transaction",
                        recordId = "t1",
                        revision = "revision-t1",
                        bodyJson = """{"id":"t1","date":"$today","account":"checking","amount":3000,"notes":null}""",
                        generation = "generation-1",
                        recordDate = today,
                        accountId = "checking",
                        amountMinor = 3_000,
                        budgetMonth = today.take(7),
                    ),
                ),
            )
            session.loadLocalRecords(budgetId)
        }

    private fun queuedNotes(): String? =
        runBlocking {
            repository
                .readPendingWrites(budgetId)
                .firstOrNull { it.recordId == "t1" }
                ?.let {
                    Json
                        .parseToJsonElement(it.patchJson)
                        .jsonObject["notes"]
                        ?.jsonPrimitive
                        ?.content
                }
        }

    private fun samsState(): ShareState {
        val shown = PendingBillTags.shown(budgetId, bill.tag, emptyList())
        return SharedBills.month(bill, shown, today.take(7), today).single().state
    }

    private fun show(bill: SharedBill = this.bill) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SuggestedPayments(state, session, bill, live)
            }
        }
    }

    @Test
    fun confirmingTheOnlySuggestionTagsThePaymentAndMarksThemPaid() {
        seed()
        show()

        composeTestRule.onNodeWithText("Sam’s").performClick()

        composeTestRule.waitUntil(5_000) { queuedNotes() == "#zzphone #sam" && samsState() == ShareState.PAID }
    }

    @Test
    fun notAShareIsSavedWithTheBill() {
        val store = checkNotNull(session.planning.planningStore(budgetId))
        runBlocking { store.save(bill) }
        show()

        composeTestRule.onNodeWithText("Not a share").performClick()

        composeTestRule.waitUntil(5_000) {
            runBlocking {
                store
                    .sharedBills()
                    .first()
                    .single()
                    .notShares == listOf("t1")
            }
        }
    }

    @Test
    fun suggestionsAreHiddenInReadOnlyMode() {
        state.lockEditing = true
        show()

        composeTestRule.onNodeWithText("Might be a share").assertDoesNotExist()
    }

    @Test
    fun confirmingAShareCanBeUndone(): Unit =
        runBlocking {
            seed()

            assertTrue(session.confirmShare(state.shareTarget(), bill, sam, payment))
            assertEquals("#zzphone #sam", queuedNotes())
            assertEquals(ShareState.PAID, samsState())
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(uiText(Res.string.shared_bills_tagged_share, "Sam"), notice.message)

            checkNotNull(notice.undo).invoke()
            assertEquals(ShareState.MISSING, samsState())
        }

    @Test
    fun aPaymentThatCantBeTaggedSaysWhy(): Unit =
        runBlocking {
            seed()

            assertFalse(session.confirmShare(state.shareTarget(), bill, sam, payment.copy(id = "missing")))
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(InlineMessageKind.ERROR, notice.kind)
            assertEquals(session.transactionWriteMessage, notice.message)
        }

    @Test
    fun notAShareCanBeUndone(): Unit =
        runBlocking {
            val store = checkNotNull(session.planning.planningStore(budgetId))
            store.save(bill)

            assertTrue(session.dismissShare(state.selectedBudgetId, bill, "t1"))
            assertEquals(
                listOf("t1"),
                store
                    .sharedBills()
                    .first()
                    .single()
                    .notShares,
            )
            val notice = checkNotNull(session.transactions.undoNotice)
            assertEquals(uiText(Res.string.shared_bills_marked_not_a_share), notice.message)

            checkNotNull(notice.undo).invoke()
            assertEquals(
                emptyList(),
                store
                    .sharedBills()
                    .first()
                    .single()
                    .notShares,
            )
        }

    @Test
    fun twoPaymentsMarkedFromTheSameScreenAreBothRemembered(): Unit =
        runBlocking {
            val store = checkNotNull(session.planning.planningStore(budgetId))
            store.save(bill)

            assertTrue(session.dismissShare(state.selectedBudgetId, bill, "t1"))
            assertTrue(session.dismissShare(state.selectedBudgetId, bill, "t2"))
            assertEquals(
                listOf("t1", "t2"),
                store
                    .sharedBills()
                    .first()
                    .single()
                    .notShares,
            )
        }
}
