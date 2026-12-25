package app.tandemforactual.ui.feature.residence

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.residence_move_removed
import app.tandemforactual.ui.numberFieldText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RelocationSavedMoveTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun showWithMoveSaved(edit: Boolean = false) {
        val home = JurisdictionPeriod("home", PeriodKind.RESIDENCE, Region.US, "2020-01")
        val tax = JurisdictionPeriod("tax", PeriodKind.TAX_RESIDENCE, Region.CA, LATER)
        val periods = JurisdictionTimeline.move(listOf(home), Region.CA, LATER, false, "move-1") { "away" } + tax
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveJurisdictionPeriods(BUDGET, periods)
            withTimeout(5_000) { while (planned() == null) delay(10) }
        }
        if (edit) state.selectedJurisdictionPeriodId = "away"
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (edit) PeriodEditScreen(state, session, navigation) else RelocationScreen(state, session, navigation)
            }
        }
    }

    @Test
    fun savingTheMovesResidenceUnchangedKeepsItsMarks() {
        showWithMoveSaved(edit = true)
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        assertNotNull(planned())
        assertEquals("move-1", planned()?.marks?.created)
    }

    private fun planned() = JurisdictionTimeline.plannedMove(session.planning.jurisdictionPeriods, "2026-01")

    private fun nodes(
        text: String,
        substring: Boolean = false,
    ) = composeTestRule.onAllNodesWithText(text, substring).fetchSemanticsNodes().size

    @Test
    fun theSavedMoveIsShownAndChangeFillsTheForm() {
        showWithMoveSaved()
        composeTestRule.onNodeWithText("Saved move").assertExists()
        assertFalse(LATER_YEAR in composeTestRule.numberFieldText("Year"))
        composeTestRule.onNodeWithText("Change").performClick()
        composeTestRule.waitForIdle()
        assertTrue(LATER_YEAR in composeTestRule.numberFieldText("Year"))
    }

    @Test
    fun removingTheMoveOffersAnUndoThatBringsItBack() {
        showWithMoveSaved()
        composeTestRule.onNodeWithText("Remove").performClick()
        composeTestRule.waitUntil(5_000) { session.transactions.undoNotice != null }
        composeTestRule.waitUntil(5_000) { planned() == null }
        val notice = checkNotNull(session.transactions.undoNotice)
        assertEquals(uiText(Res.string.residence_move_removed, "Canada"), notice.message)
        assertNull(planned())
        val left = session.planning.jurisdictionPeriods.associateBy { it.id }
        assertEquals(setOf("home", "tax"), left.keys)
        assertNull(left.getValue("home").through)

        runBlocking { checkNotNull(notice.undo).invoke() }
        composeTestRule.waitUntil(5_000) { planned() != null }
        assertNotNull(planned())
        assertEquals(
            "2099-02",
            session.planning.jurisdictionPeriods
                .first { it.id == "home" }
                .through,
        )
    }

    @Test
    fun theSavedMoveCannotBeChangedWhileEditingIsLocked() {
        state.lockEditing = true
        showWithMoveSaved()
        composeTestRule.onNodeWithText("Saved move").assertExists()
        assertEquals(0, nodes("Remove"))
        assertEquals(0, nodes("Change"))
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val LATER = "2099-03"
        const val LATER_YEAR = "2099"
    }
}
