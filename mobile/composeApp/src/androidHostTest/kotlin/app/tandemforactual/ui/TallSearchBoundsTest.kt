package app.tandemforactual.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollToIndex
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.shell.QuickJumpItem
import app.tandemforactual.ui.app.shell.QuickJumpKind
import app.tandemforactual.ui.app.shell.QuickJumpPanel
import app.tandemforactual.ui.app.shell.QuickJumpTarget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.IconPickerSheet
import app.tandemforactual.ui.core.ui.accountIconLibrary
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.SettingsScreen
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val NAMES = (1..30).map { "Household account $it" }

/** A tall window looks as it did before search pages and sheets learned to make room for the keyboard. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp")
class TallSearchBoundsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent { TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() } }
        composeTestRule.waitForIdle()
    }

    /** Where each node stands, seen from the first one, so that only spacing and sizes count. */
    private fun spacing(vararg matchers: SemanticsMatcher): String {
        val bounds = matchers.map { composeTestRule.onAllNodes(it)[0].getUnclippedBoundsInRoot() }
        val (left, top) = bounds.first().let { it.left to it.top }
        return bounds.joinToString(" ") {
            "${(it.left - left).value.toInt()},${(it.top - top).value.toInt()}-" +
                "${(it.right - left).value.toInt()},${(it.bottom - top).value.toInt()}"
        }
    }

    private fun places(vararg matchers: SemanticsMatcher) =
        matchers.joinToString(" ") { matcher ->
            val bounds = composeTestRule.onAllNodes(matcher)[0].getUnclippedBoundsInRoot()
            "${bounds.left.value.toInt()},${bounds.top.value.toInt()}-${bounds.right.value.toInt()},${bounds.bottom.value.toInt()}"
        }

    @Test
    fun theMultiSelectSheetKeepsItsSpacing() {
        show { ChoiceSheet("Accounts", NAMES.map { it to it }, emptySet(), onDismiss = {}) {} }

        assertEquals(MULTI_SELECT, spacing(hasText("Accounts"), hasSetTextAction(), hasText(NAMES[0]), hasText("Done")))
    }

    @Test
    fun theQuickJumpSheetKeepsItsSpacing() {
        val items = NAMES.map { QuickJumpItem(it, QuickJumpKind.SCREEN, QuickJumpTarget.Screen(AppRoute.SETTINGS)) }
        show { QuickJumpPanel(visible = true, items = items, onClose = {}, onRun = {}) }

        assertEquals(QUICK_JUMP, spacing(hasSetTextAction(), hasText(NAMES[0]) and hasClickAction()))
    }

    @Test
    fun theIconPickerKeepsItsExtraControlsAboveTheSearch() {
        show {
            IconPickerSheet(
                visible = true,
                itemName = "Checking",
                choices = accountIconLibrary,
                selectedKey = null,
                automaticIcon = Lucide.WalletCards,
                tint = null,
                onPick = {},
                onDismiss = {},
                extra = { BasicText("Colour") },
            )
        }

        assertEquals(ICON_PICKER, places(hasText("Colour"), hasSetTextAction()))
    }

    private fun payeePage() =
        show {
            SelectorScreen(
                NAMES.map { SelectorItem(it, it) },
                selected = "",
                searchLabel = "Search payees",
                searchPlaceholder = "Find a payee",
                onSelect = {},
            )
        }

    @Test
    fun thePayeePageKeepsItsFieldOnTopOfItsList() {
        payeePage()

        assertEquals(PAYEE_PAGE, places(hasSetTextAction(), hasText(NAMES[0]) and hasClickAction()))
    }

    @Test
    fun thePayeeSearchScrollsAwayWithTheList() {
        payeePage()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        composeTestRule.waitForIdle()

        val field = composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
        assertEquals(0, field.count { it.boundsInRoot.bottom > 0f && it.boundsInRoot.height > 0f })
    }

    @Test
    fun settingsKeepsItsSearchAboveItsCards() {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        val state = AppState().apply { selectedBudgetId = "budget" }
        show { SettingsScreen(state, navigation, session) }

        assertEquals(SETTINGS, places(hasSetTextAction(), hasText("Support")))
    }
}

private const val MULTI_SELECT = "0,0-280,36 16,109-320,145 0,169-336,229 172,589-336,640"
private const val QUICK_JUMP = "0,0-280,48 -44,62-292,150"
private const val ICON_PICKER = "32,205-38,240 76,251-356,299"
private const val PAYEE_PAGE = "36,67-364,103 20,129-380,193"
private const val SETTINGS = "36,67-364,103 36,3044-44,3080"
