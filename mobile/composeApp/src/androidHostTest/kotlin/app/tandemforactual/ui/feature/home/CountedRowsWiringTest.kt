package app.tandemforactual.ui.feature.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.ui.app.shell.BudgetChangeEffect
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.observeLocalRecords
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BuiltCounting
import app.tandemforactual.ui.core.state.rememberBuiltCounting
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CountedRowsWiringTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private var built by mutableStateOf<BuiltCounting?>(null)
    private lateinit var session: TandemMobileSession

    @After
    fun closeDatabase() = database.close()

    @Test
    fun offlineAddsEditsAndDeletesMoveTheFigureAndASwitchNeverShowsTheOtherBudgets() {
        val repository = LocalBudgetRepository(database) { 1_000L }
        runBlocking {
            seed(repository, "household", -77_700)
            seed(repository, "private", -5_000)
        }
        session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val state = AppState().apply { selectedBudgetId = "household" }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetChangeEffect(state, session)
                LaunchedEffect(state.selectedBudgetId) { session.observeLocalRecords(state.selectedBudgetId) }
                val value = rememberBuiltCounting(state, session)
                SideEffect { built = value }
            }
        }
        awaitFigure("first figure", "household", -77_700)
        val first = session.countedRowsVersion

        runBlocking { repository.enqueueWrite(create("household", "t2", -12_500)) }
        awaitFigure("after adding offline", "household", -90_200)
        runBlocking { repository.enqueueWrite(update("household", "t2", -15_000)) }
        awaitFigure("after editing offline", "household", -92_700)
        runBlocking { repository.enqueueWrite(delete("household", "household-txn", -77_700)) }
        awaitFigure("after deleting offline", "household", -15_000)
        assertTrue(session.countedRowsVersion >= first + 3, "version ${session.countedRowsVersion} after $first")

        composeTestRule.runOnUiThread { state.selectedBudgetId = "private" }
        awaitDrawn {
            val showing = built
            assertTrue(showing == null || showing.budgetId == "private", "showing ${showing?.budgetId}")
            showing?.todayBalances?.byAccount?.get("private-account") == -5_000L
        }
        composeTestRule.runOnUiThread { state.selectedBudgetId = "household" }
        awaitDrawn {
            val showing = built
            assertTrue(showing == null || showing.budgetId == "household", "showing ${showing?.budgetId}")
            showing?.todayBalances?.byAccount?.get("household-account") == -15_000L
        }
        assertEquals("household", built?.budgetId)
    }

    /** Draws what changed on every look: [built] isn't read from the composition, so waiting alone never shows a new figure. */
    private fun awaitDrawn(condition: () -> Boolean) =
        composeTestRule.waitUntil(WAIT_MS) {
            composeTestRule.waitForIdle()
            condition()
        }

    private fun awaitFigure(
        step: String,
        budgetId: String,
        minor: Long,
    ) {
        try {
            awaitDrawn { built?.todayBalances?.byAccount?.get("$budgetId-account") == minor }
        } catch (timeout: ComposeTimeoutException) {
            fail(
                "step '$step': wanted $minor, showing ${built?.todayBalances?.byAccount}, budget ${built?.budgetId}, " +
                    "countedRowsBudgetId '${session.countedRowsBudgetId}', version ${session.countedRowsVersion}, " +
                    "failure ${session.counting.failure}, cause ${timeout.message}",
            )
        }
    }

    private suspend fun seed(
        repository: LocalBudgetRepository,
        budgetId: String,
        amount: Long,
    ) {
        repository.applyFullSnapshot(
            budgetId = budgetId,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    RemoteBudgetRecord(
                        budgetId,
                        "account",
                        "$budgetId-account",
                        "revision-1",
                        """{"id":"$budgetId-account","name":"Joint checking"}""",
                        "generation-1",
                    ),
                    RemoteBudgetRecord(
                        budgetId,
                        "transaction",
                        "$budgetId-txn",
                        "revision-1",
                        """{"id":"$budgetId-txn","amount":$amount,"account":"$budgetId-account","date":20261201}""",
                        "generation-1",
                        recordDate = "2026-12-01",
                        accountId = "$budgetId-account",
                        amountMinor = amount,
                    ),
                ),
        )
    }

    private fun projection(
        budgetId: String,
        amount: Long,
    ) = LocalRecordProjection("2026-12-02", "$budgetId-account", null, null, amount, null)

    private fun body(
        budgetId: String,
        id: String,
        amount: Long,
    ) = """{"id":"$id","amount":$amount,"account":"$budgetId-account","date":20261202}"""

    private fun create(
        budgetId: String,
        id: String,
        amount: Long,
    ) = LocalWriteRequest(
        operationId = "create-$id",
        idempotencyKey = "key-create-$id",
        budgetId = budgetId,
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = body(budgetId, id, amount),
        optimisticJson = body(budgetId, id, amount),
        createdAtEpochMs = 2_000L,
        optimisticProjection = projection(budgetId, amount),
    )

    private fun update(
        budgetId: String,
        id: String,
        amount: Long,
    ) = LocalWriteRequest(
        operationId = "update-$id",
        idempotencyKey = "key-update-$id",
        budgetId = budgetId,
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.UPDATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = """{"amount":$amount}""",
        optimisticJson = body(budgetId, id, amount),
        createdAtEpochMs = 3_000L,
        optimisticProjection = projection(budgetId, amount),
    )

    private fun delete(
        budgetId: String,
        id: String,
        amount: Long,
    ) = LocalWriteRequest(
        operationId = "delete-$id",
        idempotencyKey = "key-delete-$id",
        budgetId = budgetId,
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.DELETE,
        baseRevision = "revision-1",
        baseSnapshotJson = body(budgetId, id, amount),
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 4_000L,
    )

    private companion object {
        const val WAIT_MS = 15_000L
    }
}
