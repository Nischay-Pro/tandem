package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveUpcomingBillsCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<String>()

    private val rent =
        LiveScheduleSummary("rent", "Rent", "2000-01-15", "\"2000-01-15\"", "checking", "Checking", null, -1_000, null, "is", true)

    @Test
    fun tappingABillOpensItsActionsRightOverTheCard() {
        val navigation =
            AppNavigation(
                open = {},
                openSchedule = { opened.add(it) },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                LiveUpcomingBillsCard(AppState(), session, navigation, listOf(rent))
            }
        }

        composeTestRule.onNodeWithText("Rent").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Post now").assertExists()
        composeTestRule.onNodeWithText("Skip next date").assertExists()
        assertTrue(opened.isEmpty())

        composeTestRule.onNodeWithText("Edit schedule").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("rent"), opened)
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Post now")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theSheetForgetsItsScheduleOnceItHasSlidAway() {
        val sheet = ScheduleActionsSheetState()
        sheet.open("rent")
        sheet.confirmingDelete = true
        sheet.close()

        assertFalse(sheet.visible)
        assertEquals("rent", sheet.scheduleId)
        sheet.dismissed()
        assertNull(sheet.scheduleId)
        assertFalse(sheet.confirmingDelete)
    }
}
