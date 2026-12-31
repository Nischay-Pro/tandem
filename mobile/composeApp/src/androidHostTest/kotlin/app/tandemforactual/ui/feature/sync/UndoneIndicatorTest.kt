package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.noteUndone
import app.tandemforactual.ui.core.session.planning.undoneChanges
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Tall enough for the list to compose every row.
@Config(qualifiers = "w411dp-h2000dp")
@RunWith(RobolectricTestRunner::class)
class UndoneIndicatorTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private var now = 1_000L

    // Stands for the key a device keeps between starts.
    private val keyring = PlanningKeyring(null)
    private var session by mutableStateOf(newSession())
    private var opened by mutableStateOf(0)
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val house = SavingsGoal("g", "House", 1_000_000, "EUR")
    private val change = "Savings goal ‘House’ target changed from"

    private fun newSession() = TandemMobileSession(TandemApiClient(), database, { now }).also { it.planning.keyring = keyring }

    private fun show(
        fontScale: Float = 1f,
        content: @Composable () -> Unit = { ChangeHistoryScreen(state, session) },
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    key(opened) { content() }
                }
            }
        }
    }

    private fun changeTheGoal() =
        runBlocking {
            session.planning.saveSavingsGoal(BUDGET, house)
            now = 60_000
            session.planning.saveSavingsGoal(BUDGET, house.copy(targetMinor = 1_200_000))
        }

    private fun texts(part: String) = composeTestRule.onAllNodes(hasText(part, substring = true)).fetchSemanticsNodes().size

    /** Rows read as one sentence that says [state]. */
    private fun rows(state: String) =
        composeTestRule.onAllNodes(hasContentDescription(". $state. ", substring = true)).fetchSemanticsNodes().size

    private fun await(condition: () -> Boolean) = composeTestRule.waitUntil(5_000, condition)

    /** Opens the first row whose title holds [title] as text, and undoes it. */
    private fun undo(
        title: String,
        at: Long,
    ) {
        // Loading ends by putting this card above the rows, which moves them from under a tap aimed before it.
        await { texts(title) > 0 && texts("Couldn’t read the change history") > 0 }
        composeTestRule.onAllNodes(hasText(title, substring = true))[0].performClick()
        composeTestRule.onNodeWithText("Undo this change").performScrollTo().performClick()
        now = at
        composeTestRule.onNodeWithText("Undo").performClick()
    }

    @Test
    fun anUndoneChangeStaysMarkedAfterReopeningThePageAndRestarting() {
        changeTheGoal()
        show()
        undo(change, at = 120_000)

        await { rows("Undone") == 1 && texts("Undid: $change") == 1 }
        composeTestRule.runOnIdle { opened++ }
        await { rows("Undone") == 1 && texts("Undid: $change") == 1 }
        composeTestRule.runOnIdle {
            session = newSession()
            opened++
        }
        await { rows("Undone") == 1 && texts("Undid: $change") == 1 }

        state.actualUnsupported = true
        composeTestRule.runOnIdle { opened++ }
        await { rows("Undone") == 1 }
    }

    @Test
    fun undoingTheUndoUnmarksTheChange() {
        changeTheGoal()
        show()
        undo(change, at = 120_000)
        await { rows("Undone") == 1 }

        undo("Undid: $change", at = 180_000)

        // The first change reads as usual again, and the undo is now the row read as undone.
        await { texts("Redid: $change") == 1 && texts(change) == 2 && rows("Undone") == 1 }
    }

    @Test
    fun atTwiceTheTextSizeTheMarkAndTitlesAreStillThere() {
        changeTheGoal()
        show(fontScale = 2f)
        undo(change, at = 120_000)

        await { rows("Undone") == 1 && texts("Undid: $change") == 1 }
    }

    @Test
    fun aPartlyUndoneChangeSaysSoAndOneThatKeptEverythingIsNotMarked() {
        changeTheGoal()
        val changed =
            runBlocking {
                session.planning
                    .planningStore(BUDGET)!!
                    .history(10)
                    .changes
                    .first()
            }

        fun note(result: UndoResult) =
            runBlocking {
                result.wrote = LATER to LATEST
                session.planning.noteUndone(BUDGET, changed.id, true, result)
                session.planning.undoneChanges(BUDGET).first()
            }

        assertEquals(emptyList(), note(UndoResult(0, 0, kept = 2)))
        assertEquals(listOf(true), note(UndoResult(1, 0, kept = 1)).map { it.partly })
        show()

        await { rows("Partly undone") == 1 }
    }

    private companion object {
        const val LATER = "2027-01-01T00:00:00.000Z-0000-00000000000000AA"
        const val LATEST = "2027-01-01T00:00:01.000Z-0000-00000000000000AA"
    }
}
