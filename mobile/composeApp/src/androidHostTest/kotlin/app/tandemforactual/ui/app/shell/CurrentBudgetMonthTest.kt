package app.tandemforactual.ui.app.shell

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.session.ANA
import app.tandemforactual.ui.core.session.PeopleRig
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.ownerOf
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.feature.reports.shiftReportMonthId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrentBudgetMonthTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val thisMonth = currentMonthId()
    private val nextMonth = assertNotNull(shiftReportMonthId(thisMonth, 1))
    private val thisRecord = month(thisMonth, 156_000)
    private val nextRecord = month(nextMonth, 170_000)
    private val state = AppState().apply { selectedBudgetId = "budget" }
    private val session = TandemMobileSession(TandemApiClient(), databases.open().also(::store), { 0L })
    private lateinit var shell: AppShellState

    private fun month(
        id: String,
        balance: Long,
    ) = record(
        "budget-month",
        id,
        json =
            """{"month":"$id","toBudget":0,"categoryGroups":[{"id":"fun","name":"Fun","is_income":false,"categories":[""" +
                """{"id":"gifts","name":"Gifts","budgeted":0,"spent":0,"balance":$balance}]}]}""",
    )

    private fun store(database: TandemDatabase) =
        runBlocking {
            database.budgetRecordDao().put(thisRecord)
            database.budgetRecordDao().put(nextRecord)
        }

    private fun show(session: TandemMobileSession = this.session) =
        composeTestRule.setContent {
            shell = rememberAppShellState()
            LiveBudgetMonthEffect(state, shell, session)
        }

    private fun LiveBudgetMonthSummary?.gifts() =
        this
            ?.groups
            ?.flatMap { it.categories }
            ?.firstOrNull { it.id == "gifts" }
            ?.balanceMinor

    /** Waits with the app idle, so a change the test made reaches the composition first. */
    private fun waitFor(condition: () -> Boolean) =
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.waitForIdle()
            condition()
        }

    @Test
    fun thisMonthStaysThisMonthWhileBudgetShowsAnother() {
        session.selectedBudgetMonthRecord = thisRecord
        show()
        waitFor { shell.currentBudgetMonth.gifts() == 156_000L }

        state.selectedMonthId = nextMonth
        session.selectedBudgetMonthRecord = nextRecord
        waitFor { shell.liveBudgetMonth.gifts() == 170_000L }
        composeTestRule.waitForIdle()
        assertEquals(156_000L, shell.currentBudgetMonth.gifts())
    }

    @Test
    fun thisMonthIsReadEvenWhenBudgetNeverShowedIt() {
        state.selectedMonthId = nextMonth
        session.selectedBudgetMonthRecord = nextRecord
        show()
        waitFor { shell.currentBudgetMonth.gifts() == 156_000L }
        waitFor { shell.liveBudgetMonth.gifts() == 170_000L }
    }

    @Test
    fun thisMonthIsReadForASavedSignInWithTheServerOutOfReach() {
        val rig = PeopleRig(databases.open())
        val reopened =
            runBlocking {
                assertTrue(rig.signIn(ANA))
                store(rig.database)
                rig.preferences.claimBudgets(ownerOf(ANA), listOf("budget"))
                PeopleRig(rig.database, savedSession = assertNotNull(rig.credentials.read())).apply {
                    server.answers = false
                    session.restoreStoredSession()
                }
            }
        assertTrue(runBlocking { reopened.session.isCurrentIdentityCacheOwner() })
        state.selectedMonthId = nextMonth
        show(reopened.session)

        waitFor { shell.currentBudgetMonth.gifts() == 156_000L }
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
