package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.CopyEdit
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Imports, payees, categories and schedules the server takes after the device gave up on sending them. */
@RunWith(RobolectricTestRunner::class)
internal class HeldImportIdsTest : HeldChangeFixtures() {
    @Test
    fun aStatementTakenLateIsImportedOnce() = assertImportedOnce(arrived = false)

    @Test
    fun aStatementThatArrivedUnansweredIsImportedOnce() = assertImportedOnce(arrived = true)

    @Test
    fun aPayeeStaysOne() =
        takenLate("payee=1", { records -> "payee=${records.named("payee", PAYEE)}" }) {
            queue(BudgetReorderKind.CREATE_PAYEE, "new-payee", "{}", PAYEE)
        }

    @Test
    fun aCategoryGroupStaysOne() =
        takenLate("category-group=1", { records -> "category-group=${records.named("category-group", GROUP)}" }) {
            queue(BudgetReorderKind.CREATE_CATEGORY_GROUP, "new-group", "{}", GROUP)
        }

    @Test
    fun aCategoryStaysOne() =
        takenLate("category=1", { records -> "category=${records.named("category", CATEGORY)}" }) {
            val home = repository().findRecords(BUDGET, "category-group").single { "\"Home\"" in checkNotNull(it.remoteJson) }.recordId
            queue(BudgetReorderKind.CREATE_CATEGORY, "new-category", "{}", CATEGORY, home)
        }

    @Test
    fun aScheduleAndItsRuleStayOne() =
        takenLate("schedule=1 rules=2", { records ->
            "schedule=${records.named("schedule", SCHEDULE_NAME)} rules=${records.count { it.recordType == "rule" }}"
        }) {
            val fields =
                buildJsonObject {
                    put("accountId", account)
                    put("amountOp", "is")
                    put("amountMinor", BILL)
                    put("date", due)
                }
            assertTrue(
                session.schedules.manageBudgetSchedule(BUDGET, "gym", "create", SCHEDULE_NAME, SEALED_COPY_PASSWORD, fields),
            )
        }

    private fun assertImportedOnce(arrived: Boolean) {
        val amounts = (1..STATEMENT_ROWS - 1).map { -100L - it } + -101L
        val once = "amounts=${amounts.sorted()} balance=${amounts.sum()} payees=1"
        takenLate(
            once,
            { records ->
                val read =
                    records.filter { it.recordType == "transaction" }.mapNotNull { it.amountMinor }.filter { it != 0L }
                "amounts=${read.sorted()} balance=${read.sum()} payees=${records.named("payee", PAYEE)}"
            },
            arrived,
        ) {
            queue(BudgetReorderKind.IMPORT_STATEMENT, account, statement(account, amounts))
        }
    }

    /** One row per amount, the last a copy of the first, all for a payee the budget doesn't have yet. */
    private fun statement(
        account: String,
        amounts: List<Long>,
    ): String =
        buildJsonObject {
            put("accountId", account)
            put("reviewed", true)
            putJsonArray("transactions") {
                amounts.forEach { amount ->
                    addJsonObject {
                        put("date", due)
                        put("amountMinor", amount)
                        put("fileAmountMinor", amount)
                        put("payeeName", PAYEE)
                    }
                }
            }
        }.toString()

    private fun List<RemoteBudgetRecord>.named(
        type: String,
        name: String,
    ) = count { it.recordType == type && "\"name\":\"$name\"" in it.bodyJson }

    /**
     * Sends what [queue] queues without an answer, downloads the budget again and sends once more. With [arrived] the
     * server took the first send at once; otherwise it takes it only at the end.
     */
    private fun takenLate(
        once: String,
        read: (List<RemoteBudgetRecord>) -> String,
        arrived: Boolean = false,
        queue: suspend Rig.() -> Unit,
    ) = withBudget {
        server.down = true
        queue()
        server.down = false
        val writes = markSending()
        server.holdsUploads = !arrived
        server.answersLost = arrived
        keepInCopy(writes)
        server.holdsUploads = false
        server.answersLost = false
        assertCopy(CopyEdit.UNSENT, writes)
        server.syncFails = true
        assertNotNull(downloadAgain() ?: downloadAnyway())
        server.syncFails = false
        startAgain()
        repository().readPendingWrites(BUDGET).filter { it.recordType == "schedule-action" }.forEach { action ->
            session.schedules.retryScheduleActionStatus(action.operationId)
            sendUntil(listOf(action), locked = false) { statuses -> statuses.all { it == "committed" } }
        }
        askAgainWhereUnsure()
        assertEquals(emptyList(), repository().readPendingWrites(BUDGET).map { "${it.action} ${it.status}" })
        if (!arrived) server.deliverLate()

        assertEquals(once, read(elsewhere()))
    }

    private companion object {
        const val STATEMENT_ROWS = 20
        const val PAYEE = "Hillside Bakery"
        const val GROUP = "Travel"
        const val CATEGORY = "Flights"
        const val SCHEDULE_NAME = "Gym membership"
    }
}
