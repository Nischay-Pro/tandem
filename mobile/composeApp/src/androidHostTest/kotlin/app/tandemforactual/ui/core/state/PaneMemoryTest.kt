package app.tandemforactual.ui.core.state

import androidx.compose.material.Text
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.feature.accounts.AccountReconcileState
import app.tandemforactual.ui.feature.accounts.rememberAccountReconcileState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.TestTimeSource
import kotlin.time.toDuration
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PaneMemoryTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val clock = TestTimeSource()
    private val panes = PaneMemory(clock)

    @Test
    fun aValueIsKeptWhileShownAndForAMomentAfter() {
        panes.hold("draft", listOf("checking"), "12.50")
        clock += 60.toDuration(DurationUnit.SECONDS)
        assertEquals("12.50", panes.find("draft", listOf("checking")))
        assertNull(panes.find("draft", listOf("savings")))
        assertNull(panes.find("other", listOf("checking")))

        panes.hold("draft", listOf("checking"), "12.50")
        panes.release("draft", "12.50")
        clock += 60.toDuration(DurationUnit.SECONDS)
        assertEquals("12.50", panes.find("draft", listOf("checking")))

        panes.release("draft", "12.50")
        assertEquals("12.50", panes.find("draft", listOf("checking")))
        clock += 4.toDuration(DurationUnit.SECONDS)
        assertNull(panes.find("draft", listOf("checking")))
        panes.hold("other", emptyList(), "x")
        panes.release("draft", "12.50")
        panes.forget("other")
        assertNull(panes.find("other", emptyList()))
    }

    @Test
    fun theReconcileSheetSurvivesMovingFromThePageToThePane() {
        val state = AppState().apply { selectedBudgetId = "budget" }
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        var beside by mutableStateOf(false)
        val shown = mutableMapOf<Boolean, AccountReconcileState>()
        composeTestRule.setContent {
            if (beside) {
                shown[true] = rememberAccountReconcileState(state, null)
            } else {
                shown[false] = rememberAccountReconcileState(state, null)
            }
        }
        composeTestRule.runOnIdle {
            val page = shown.getValue(false)
            page.open(session, "100.00")
            page.statementBalance = "98.76"
            page.clearedChoices = mapOf("coffee" to true)
        }

        beside = true
        composeTestRule.waitForIdle()

        val pane = shown.getValue(true)
        assertTrue(pane.showDialog)
        assertEquals("98.76", pane.statementBalance)
        assertEquals(mapOf("coffee" to true), pane.clearedChoices)
    }

    @Test
    fun nothingIsHandedToAnotherBudgetOrKeptAfterSigningOut() {
        val state = AppState().apply { selectedBudgetId = "home" }
        lateinit var typed: MutableState<String>
        composeTestRule.setContent { typed = state.paneMemory.rememberAcrossPanes("draft", "checking") { mutableStateOf("") } }
        composeTestRule.runOnIdle {
            typed.value = "12.50"
            assertEquals(typed, state.paneMemory.find("draft", listOf("home", "checking")))
            state.selectedBudgetId = "work"
        }
        composeTestRule.runOnIdle {
            assertEquals("", typed.value)
            state.clearBudgetSession()
            assertNull(state.paneMemory.find("draft", listOf("work", "checking")))
        }
    }

    @Test
    fun aSavedValueOutlivesTheAppsProcess() {
        val restoration = StateRestorationTester(composeTestRule)
        var memory = panes
        var typed: MutableState<String>? = null
        var note: MutableState<Pair<String, String>>? = null
        restoration.setContent {
            val text = memory.rememberAcrossPanes("text", saver = autoSaver<MutableState<String>>()) { mutableStateOf("") }
            val pair = memory.rememberAcrossPanes("pair", saver = pairSaver.ofState()) { mutableStateOf("" to "") }
            typed = text
            note = pair
            Text(text.value + pair.value.second)
        }
        composeTestRule.runOnIdle {
            typed!!.value = "half "
            note!!.value = "a" to "typed"
            memory = PaneMemory(clock)
        }

        restoration.emulateSavedInstanceStateRestore()

        composeTestRule.onNodeWithText("half typed").assertExists()
    }

    private val pairSaver =
        listSaver<Pair<String, String>, String>(save = { listOf(it.first, it.second) }, restore = { it[0] to it[1] })
}
