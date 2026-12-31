package app.tandemforactual.ui

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.readScheduleActionQueue
import app.tandemforactual.ui.core.EMPTY_BUDGET
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SplitDeleteFlowTest
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDiscoverySheet
import app.tandemforactual.ui.feature.schedules.components.ScheduleDiscoveryState
import app.tandemforactual.ui.feature.settings.importOnce
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val BUDGET = "budget-1"
private const val ADD_ALL = "Add 3 schedules"
private val PAYEES = listOf("City Gym" to -4_500L, "Netflix" to -1_599L, "State Farm" to -11_820L)

/** Work of several steps that goes on after its page is left can't be started a second time meanwhile. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class StartedOnceTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val server = SplitDeleteFlowTest.PlainActualServer(budgetWithRecurringPayments())
    private val session =
        databases.track(
            TandemMobileSession(
                TandemApiClient(http = server.http, budgetFiles = SplitDeleteFlowTest.FilesOnDisk()),
                database,
                { 1_000L },
                memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
            ),
        )
    private val repository = LocalBudgetRepository(database) { 1_000L }
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val discovery = ScheduleDiscoveryState()
    private val release = CompletableDeferred<Unit>()

    @Test
    fun foundSchedulesAreNotAddedAgainByAReopenedSearch() {
        searchAndChooseAll()
        holdTheDatabase()
        composeTestRule.onNodeWithText(ADD_ALL).performScrollTo().performClick()
        composeTestRule.runOnIdle { discovery.visible = false }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { discovery.open() }
        // Whatever the reopened sheet offers while the first run waits is taken.
        if (offersPaymentsWithin(5_000)) {
            chooseAll()
            composeTestRule.onNodeWithText(ADD_ALL).performScrollTo().performClick()
        }
        release.complete(Unit)

        assertEquals(3, addedSchedules())
        // The reopened search runs once the adding ends, and leaves out what is now queued.
        composeTestRule.waitUntil(30_000) {
            composeTestRule.onAllNodesWithText("No recurring payments found").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun aSecondTapAddsNothingMore() {
        searchAndChooseAll()
        holdTheDatabase()
        composeTestRule.onNodeWithText(ADD_ALL).performScrollTo().performClick()
        composeTestRule.onNodeWithText(ADD_ALL).performClick()
        release.complete(Unit)

        assertEquals(3, addedSchedules())
    }

    @Test
    fun anImportIsRunOnceAndSaysItsSummaryOnceItsWizardIsGone() =
        runBlocking {
            val end = CompletableDeferred<Unit>()
            val first =
                databases.scope().launch {
                    session.importOnce("missing.csv", wizardGone = { true }) {
                        end.await()
                        Result.success("Imported 42 transactions" to null)
                    }
                }
            while (session.runningWork.keys.value
                    .isEmpty()
            ) {
                yield()
            }

            assertNull(session.importOnce("missing.csv", wizardGone = { true }) { error("started twice") })

            end.complete(Unit)
            first.join()
            assertEquals("Imported 42 transactions", (session.transactions.undoNotice?.message as? UiText.Plain)?.text)
        }

    private fun searchAndChooseAll() {
        runBlocking { session.restoreStoredSession() }
        composeTestRule.setContent {
            val schedules =
                liveScheduleSummaries(
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                    session.schedules.pendingScheduleActions,
                    "Unnamed",
                )
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ScheduleDiscoverySheet(state, session, discovery, schedules) { found -> found.payeeId to "Joint checking" }
            }
        }
        composeTestRule.runOnIdle { discovery.open() }
        composeTestRule.waitUntil(30_000) { paymentsOffered() }
        chooseAll()
    }

    private fun paymentsOffered(): Boolean = composeTestRule.onAllNodesWithText(PAYEES.first().first).fetchSemanticsNodes().isNotEmpty()

    private fun offersPaymentsWithin(millis: Long): Boolean =
        try {
            composeTestRule.waitUntil(millis) { paymentsOffered() }
            true
        } catch (_: ComposeTimeoutException) {
            false
        }

    private fun chooseAll() {
        PAYEES.forEach { (payee) -> composeTestRule.onNodeWithText(payee).performScrollTo().performClick() }
    }

    /** How many were queued once no more arrive. */
    private fun addedSchedules(): Int {
        composeTestRule.waitUntil(30_000) { queued() >= PAYEES.size }
        // The save resumes on the composition's test dispatcher, which stops running once the test ends.
        composeTestRule.waitUntil(30_000) {
            session.runningWork.keys.value
                .isEmpty()
        }
        composeTestRule.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        composeTestRule.waitForIdle()
        return queued()
    }

    private fun queued(): Int = runBlocking { repository.readScheduleActionQueue().size }

    private fun holdTheDatabase() {
        val held = CompletableDeferred<Unit>()
        databases.scope().launch {
            database.useWriterConnection { connection ->
                connection.immediateTransaction {
                    held.complete(Unit)
                    release.await()
                }
            }
        }
        runBlocking { held.await() }
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
    }
}

/** An empty budget with three payments that came every month, which Find schedules offers. */
private fun budgetWithRecurringPayments(): ByteArray {
    val file = File.createTempFile("recurring", ".sqlite")
    file.writeBytes(File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes())
    val connection = AndroidSQLiteDriver().open(file.path)
    connection.execSQL("INSERT INTO accounts (id, name) VALUES ('checking', 'Joint checking')")
    PAYEES.forEach { (name, amount) ->
        connection.execSQL("INSERT INTO payees (id, name) VALUES ('$name', '$name')")
        connection.execSQL("INSERT INTO payee_mapping (id, targetId) VALUES ('$name', '$name')")
        (1L..MONTHS).forEach { back ->
            val day = LocalDate.now().minusMonths(back).withDayOfMonth(PAYMENT_DAY)
            val date = day.year * 10_000 + day.monthValue * 100 + day.dayOfMonth
            connection.execSQL(
                "INSERT INTO transactions (id, acct, description, amount, date) " +
                    "VALUES ('$name-$back', 'checking', '$name', $amount, $date)",
            )
        }
    }
    connection.close()
    return file.readBytes().also { file.delete() }
}

private const val MONTHS = 5L
private const val PAYMENT_DAY = 5
