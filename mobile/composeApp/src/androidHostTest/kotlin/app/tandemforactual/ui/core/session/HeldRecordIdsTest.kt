package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.api.client.manageBudgetSchedule
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.state.SplitEditLine
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Accounts, split edits and posted schedules the server takes long after the device gave up on sending them. */
@RunWith(RobolectricTestRunner::class)
internal class HeldRecordIdsTest : HeldChangeFixtures() {
    @Test
    fun anAccountWithAnOpeningBalanceStaysOne() =
        takenLate("accounts=1 amounts=[$OPENING]", {}) {
            queue(BudgetReorderKind.CREATE_ACCOUNT, "new-account", """{"name":"$SAVINGS","offbudget":false,"balance":$OPENING}""")
        }

    @Test
    fun closingAnAccountMovesItsBalanceOnce() =
        takenLate("accounts=1 amounts=[$EXPENSE, $EXPENSE, ${-EXPENSE}]", {
            queueExpense()
            checkNotNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
            transferPayee()
        }) {
            val savings = repository().findRecords(BUDGET, "account").single { SAVINGS in checkNotNull(it.remoteJson) }.recordId
            queue(BudgetReorderKind.CLOSE_ACCOUNT, account, """{"transferAccountId":"$savings","transferCategoryId":null}""")
        }

    @Test
    fun aLineAddedToASplitIsAddedOnce() {
        var parent = ""
        takenLate("accounts=0 amounts=[$EXPENSE, $FOOD_PART, $OTHER_PART, $LAST_PART]", {
            queueSplit()
            checkNotNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
            session.loadLocalRecords(BUDGET)
            parent = repository().findRecords(BUDGET, "transaction").single { it.amountMinor == EXPENSE }.recordId
        }) {
            val lines =
                listOf(
                    SplitEditLine(lineOf(FOOD_PART), FOOD_PART, food, ""),
                    SplitEditLine(lineOf(RENT_PART), OTHER_PART, rent, ""),
                    SplitEditLine(null, LAST_PART, food, ""),
                )
            assertTrue(session.transactions.updateSplit(BUDGET, SplitEdit(parent, lines, EXPENSE, "", null)))
        }
    }

    @Test
    fun aPostedTransferIsPostedOnce() =
        takenLate("accounts=1 amounts=[$BILL, ${-BILL}]", {
            val payee = transferPayee()
            val fields =
                buildJsonObject {
                    put("accountId", account)
                    put("payeeId", payee)
                    put("amountOp", "is")
                    put("amountMinor", BILL)
                    put("date", due)
                }
            tablet.manageBudgetSchedule(BUDGET, SWEEP, "create", "Monthly saving", SEALED_COPY_PASSWORD, fields)
            checkNotNull(session.synchronize(BUDGET, SEALED_COPY_PASSWORD))
            session.loadLocalRecords(BUDGET)
        }) {
            assertTrue(session.schedules.manageBudgetSchedule(BUDGET, SWEEP, POST_ACTION, null, SEALED_COPY_PASSWORD, posted, due))
        }

    private suspend fun Rig.lineOf(amount: Long) =
        repository().findRecords(BUDGET, "transaction").single { it.amountMinor == amount }.recordId

    private fun takenLate(
        once: String,
        prepare: suspend Rig.() -> Unit,
        queue: suspend Rig.() -> Unit,
    ) = withBudget {
        prepare()
        server.down = true
        queue()
        server.down = false
        val writes = markSending()
        server.holdsUploads = true
        keepInCopy(writes)
        server.holdsUploads = false
        assertCopy(CopyEdit.UNSENT, writes)
        server.syncFails = true
        assertNotNull(downloadAgain() ?: downloadAnyway())
        server.syncFails = false
        startAgain()
        // A posted schedule waits until the person asks for it again.
        repository().readPendingWrites(BUDGET).filter { it.recordType == "schedule-action" }.forEach { post ->
            session.schedules.retryScheduleActionStatus(post.operationId)
            sendUntil(listOf(post), locked = false) { statuses -> statuses.all { it == "committed" } }
        }
        askAgainWhereUnsure()
        assertEquals(emptyList(), repository().readPendingWrites(BUDGET).map { "${it.action} ${it.status}" })
        server.deliverLate()

        val records = elsewhere()
        val accounts = records.count { it.recordType == "account" && "\"$SAVINGS\"" in it.bodyJson }
        val amounts = records.filter { it.recordType == "transaction" }.mapNotNull { it.amountMinor }.filter { it != 0L }
        assertEquals(once, "accounts=$accounts amounts=${amounts.sorted()}")
    }

    private companion object {
        const val OPENING = 12_500L
        const val OTHER_PART = -200L
        const val LAST_PART = -77L
        const val SWEEP = "monthly-saving"
    }
}
