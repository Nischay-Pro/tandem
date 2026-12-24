package app.tandemforactual.ui.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AppMenuTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<String>()
    private val state = AppState().apply { menuPins = toggleMenuPin("", "Change history") }

    private fun item(
        label: String,
        hint: String? = null,
        alert: Boolean = false,
        external: Boolean = false,
    ) = AppMenuItem(Lucide.Pin, label.asUiText(), hint?.asUiText(), alert, external) { opened += label }

    private var items =
        listOf(
            item("Change history", "Undo any edit"),
            item("Conflicts", "2 to review", alert = true),
            item("Bill calendar", "Bills and paydays by day"),
            item("Help", external = true),
        )

    private fun show(onSyncCenter: () -> Unit = {}) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AppMenu(
                    visible = true,
                    state = state,
                    syncStatus = MainCloudStatus.ERROR,
                    syncCaption = "Couldn’t reach the server",
                    syncUpdateAvailable = true,
                    items = items,
                    onClose = {},
                    onBudgetSettings = {},
                    onSwitchBudget = {},
                    onSyncCenter = onSyncCenter,
                    onAbout = {},
                    onLicenses = {},
                )
            }
        }
    }

    @Test
    fun pinnedFeaturesSitUnderAHeadingAndOpen() {
        show()

        composeTestRule
            .onNode(hasText("Pinned") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertExists()
        composeTestRule.onNodeWithText("2 to review").assertExists()
        composeTestRule.onNodeWithText("Change history").performScrollTo().performClick()
        assertEquals(listOf("Change history"), opened)
    }

    @Test
    fun theSyncRowOpensTheSyncCenter() {
        var syncCenter = 0
        show { syncCenter++ }

        composeTestRule.onNodeWithText("Update").assertExists()
        composeTestRule.onNodeWithText("Couldn’t reach the server").performClick()
        assertEquals(1, syncCenter)
    }

    @Test
    fun allFeaturesExpandToShowTheRest() {
        show()

        composeTestRule.onAllNodesWithText("Bill calendar").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription("Expand All features").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Bill calendar").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Help").assertExists()
        assertEquals(listOf("Bill calendar"), opened)
    }

    @Test
    fun editingPinsAndUnpinsFeatures() {
        show()

        composeTestRule.onNodeWithText("Edit").performClick()
        composeTestRule.onNodeWithText("Done").assertExists()
        composeTestRule.onNodeWithContentDescription("Pin Bill calendar").performScrollTo().performClick()
        assertEquals(listOf("Change history", "Bill calendar"), decodeMenuPins(state.menuPins))
    }

    @Test
    fun aSearchWithNoMatchSaysSo() {
        show()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("zzz")
        composeTestRule.onNodeWithText("Nothing matches “zzz”").assertExists()
        composeTestRule.onAllNodesWithText("Pinned").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aSearchInAShortWindowGivesTheRoomToTheResults() {
        show()

        composeTestRule.onNodeWithText("Couldn’t reach the server").assertExists()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("conf")
        composeTestRule.onNodeWithText("Conflicts").assertExists()
        composeTestRule.onAllNodesWithText("Couldn’t reach the server").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aSearchInATallWindowKeepsTheBudgetAndSyncRow() {
        show()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("conf")
        composeTestRule.onNodeWithText("Conflicts").assertExists()
        composeTestRule.onNodeWithText("Couldn’t reach the server").assertExists()
    }

    @Test
    fun aSearchFindsAnItemByItsRelatedWords() {
        items = items + item("Lock editing").copy(searchWords = "read-only mode".asUiText())
        show()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("read")
        composeTestRule.onNodeWithText("Lock editing").performClick()
        assertEquals(listOf("Lock editing"), opened)
    }

    @Test
    fun theAdvancedRowSwitchesTheInterface() {
        show()

        composeTestRule.onNodeWithText("Advanced").performScrollTo().performClick()
        assertEquals(InterfaceMode.ADVANCED, state.modeSwitchTarget)
    }

    @Test
    fun anEmptyPinnedSectionExplainsPinning() {
        state.menuPins = ""
        items = items.filterNot { it.hintIsAlert }
        show()

        composeTestRule.onNodeWithText("Pin the features you use most. Tap Edit, or search and tap the pin.").assertExists()
    }
}
