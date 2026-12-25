package app.tandemforactual.ui.app

import android.graphics.Insets
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LANDSCAPE_PHONE = "w923dp-h411dp-land"
private const val KEYBOARD_DP = 200

@RunWith(RobolectricTestRunner::class)
class LandscapeSearchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var closed = 0

    private val items =
        listOf("Change history", "Conflicts", "Budget templates", "Plan notes", "Help").map {
            AppMenuItem(Lucide.Pin, it.asUiText(), null, false, false) {}
        }

    private fun showMenu() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AppMenu(
                    visible = true,
                    state = AppState(),
                    syncStatus = MainCloudStatus.ERROR,
                    syncCaption = null,
                    syncUpdateAvailable = false,
                    items = items,
                    onClose = { closed += 1 },
                    onBudgetSettings = {},
                    onSwitchBudget = {},
                    onSyncCenter = {},
                    onAbout = {},
                    onLicenses = {},
                )
            }
        }
    }

    private fun raiseKeyboard() {
        val density = composeTestRule.activity.resources.displayMetrics.density
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (KEYBOARD_DP * density).toInt()))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
        composeTestRule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(composeTestRule.activity.window.decorView, insets) }
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = LANDSCAPE_PHONE)
    fun twoMenuSearchResultsShowAboveTheKeyboard() {
        showMenu()
        raiseKeyboard()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("c")

        val above = (411 - KEYBOARD_DP).dp
        listOf("Change history", "Conflicts").forEach {
            assertTrue(composeTestRule.onNodeWithText(it).getUnclippedBoundsInRoot().bottom <= above, it)
        }
    }

    @Test
    @Config(qualifiers = LANDSCAPE_PHONE)
    fun backClearsTheSearchBeforeItClosesTheMenu() {
        showMenu()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("conf")
        composeTestRule.onNodeWithText("Conflicts").assertExists()

        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(0, closed)
        composeTestRule.onNodeWithText("Plan notes").assertExists()

        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()

        assertEquals(1, closed)
    }
}
