package app.tandemforactual.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.sheets.ChoiceSheet
import app.tandemforactual.ui.design.templates.LocalSearchPageHost
import app.tandemforactual.ui.design.templates.SearchPageHost
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.review.ReviewCategoryPicker
import app.tandemforactual.ui.feature.rules.RuleChoiceField
import app.tandemforactual.ui.feature.settings.SettingsScreen
import app.tandemforactual.ui.feature.transactions.SelectorScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val STATUS_BAR = 24
private const val KEYBOARD_TOP = 140
private const val KEYBOARD = 271
private val PAYEES =
    listOf(
        "Trader Joe's",
        "Aldi Nord",
        "Rewe City",
        "Corner Bakery",
        "Shell Station",
        "City Pharmacy",
        "Water Utility",
        "Book Store",
        "Garden Centre",
        "Cinema",
    ).map { SelectorItem(it, it) }
private val ACCOUNTS =
    (listOf("Joint current", "Joint savings") + (1..10).map { "Household account $it" }).map { SelectorItem(it, it) }

/** A landscape phone while typing: 411 dp high, a 24 dp status bar and a keyboard over the lower 271 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w924dp-h411dp-land")
class SearchRoomWithKeyboardTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private var pageView: View? = null
    private var picked: String? = null

    private fun payeePage() {
        show {
            SelectorScreen(
                PAYEES,
                selected = "",
                groups =
                    listOf(
                        SelectorGroup("Recent", PAYEES.take(2), pinned = true),
                        SelectorGroup("Payees", PAYEES.drop(2)),
                    ),
                searchLabel = "Search payees",
                searchPlaceholder = "Find a payee",
                onSelect = { picked = it.label },
            )
        }
        typeAndCheck("Corner", hasText("Corner Bakery") and hasClickAction() and !hasSetTextAction(), "Corner Bakery")
    }

    private fun categoryPage() {
        val items =
            listOf("Groceries", "Dining out", "Rent", "Power", "Water", "Internet", "Travel", "Gifts", "Health", "Clothing").map {
                SelectorItem(it, it, 4_200)
            }
        show {
            SelectorScreen(
                items,
                selected = "",
                groups = listOf(SelectorGroup("Everyday spending", items)),
                searchLabel = "Search categories",
                searchPlaceholder = "Find a category",
                onSelect = { picked = it.label },
            )
        }
        typeAndCheck("Din", hasText("Dining out") and hasClickAction() and !hasSetTextAction(), "Dining out")
    }

    private fun accountSheet() {
        show {
            ChoicePickerSheet(
                visible = true,
                content = ChoicePickerContent("Choose account", "Search accounts", "Find an account", ACCOUNTS),
                selectedId = "",
                onSelect = { picked = it.label },
                onDismiss = {},
            )
        }
        typeAndCheck("Joint", hasText("Joint current") and hasClickAction() and !hasSetTextAction(), "Joint current", sheet = true)
    }

    private fun categoryDialog() {
        show {
            CategoryPickerDialog(
                visible = true,
                content =
                    CategoryPickerContent(
                        "Choose category",
                        "Search categories",
                        "Find a category",
                        "No matches",
                        ACCOUNTS,
                        emptyList(),
                        null,
                    ),
                selectedId = "",
                onSelect = { picked = it.label },
                onDismiss = {},
            )
        }
        typeAndCheck(
            "Joint",
            hasText("Joint current") and hasClickAction() and !hasSetTextAction(),
            "Joint current",
            sheet = true,
            choiceDialog = true,
        )
    }

    private fun reviewPicker() {
        show {
            ReviewCategoryPicker(visible = true, categories = ACCOUNTS.map { it.id to it.label }, onDismiss = {}) { picked = it }
        }
        typeAndCheck(
            "Joint",
            hasText("Joint current") and hasClickAction() and !hasSetTextAction(),
            "Joint current",
            sheet = true,
            choiceDialog = true,
        )
    }

    private fun ruleChoice() {
        show {
            RuleChoiceField("Account", "Any", ACCOUNTS.map { it.id to it.label }, emptySet()) { picked = it.single() }
        }
        composeTestRule.onNodeWithText("Any").performClick()
        composeTestRule.waitForIdle()
        typeAndCheck(
            "Joint",
            hasText("Joint current") and hasClickAction() and !hasSetTextAction(),
            "Joint current",
            sheet = true,
            choiceDialog = true,
        )
    }

    private fun filterSheet() {
        show {
            ChoiceSheet(
                title = "Accounts",
                options = ACCOUNTS.map { it.id to it.label },
                initial = emptySet(),
                onDismiss = {},
                onDone = { picked = it.single() },
            )
        }
        typeAndCheck("Joint", hasText("Joint current") and hasClickAction() and !hasSetTextAction(), expected = null, sheet = true)
    }

    private fun settingsSearch() {
        val navigation =
            AppNavigation(open = {
                picked = "Appearance"
            }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 0L }))
        val state = AppState().apply { selectedBudgetId = "budget" }
        show { SettingsScreen(state, navigation, session) }
        typeAndCheck("appear", hasText("Appearance") and hasClickAction() and !hasSetTextAction(), "Appearance")
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            pageView = LocalView.current
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val hidesHeader = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.runtime.CompositionLocalProvider(LocalSearchPageHost provides SearchPageHost(hidesHeader) {}) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content() }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun setKeyboard(
        up: Boolean,
        sheet: Boolean,
    ) {
        composeTestRule.runOnUiThread {
            val view = if (sheet) checkNotNull(ShadowDialog.getLatestDialog().window).decorView else checkNotNull(pageView).rootView
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, if (up) KEYBOARD else 0))
                    .setVisible(WindowInsetsCompat.Type.ime(), up)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    private fun typeAndCheck(
        typed: String,
        row: SemanticsMatcher,
        expected: String?,
        sheet: Boolean = false,
        choiceDialog: Boolean = false,
    ) {
        val field = composeTestRule.onNode(hasSetTextAction())
        setKeyboard(up = false, sheet)
        field.performClick()
        setKeyboard(up = true, sheet)
        field.assertIsFocused().performTextInput(typed)
        composeTestRule.waitForIdle()

        // One line of body text: enlarged text grows less than its scale.
        val textHeight = minOf(20 * RuntimeEnvironment.getFontScale(), 32f)
        assertWhollyAboveKeyboard("field", hasSetTextAction(), textHeight, choiceDialog)
        assertWhollyAboveKeyboard("first result", row, 40f, choiceDialog)

        setKeyboard(up = false, sheet)
        field.assertIsFocused().assertTextContains(typed)
        setKeyboard(up = true, sheet)
        composeTestRule.onAllNodes(row)[0].performClick()
        composeTestRule.waitForIdle()
        if (expected != null) assertEquals(expected, picked)
    }

    /**
     * A choice dialog's window may start under the status bar, which these tests don't draw, so its root has to clear the
     * keyboard with the status bar's height to spare.
     */
    private fun assertWhollyAboveKeyboard(
        what: String,
        matcher: SemanticsMatcher,
        leastHeight: Float,
        choiceDialog: Boolean,
    ) {
        val node = composeTestRule.onAllNodes(matcher)[0]
        val whole = node.getUnclippedBoundsInRoot()
        val seen = node.getBoundsInRoot()
        val place = "$what at ${whole.top}..${whole.bottom}, seen ${seen.top}..${seen.bottom}"
        val top = if (choiceDialog) 0 else STATUS_BAR
        val bottom = if (choiceDialog) KEYBOARD_TOP - STATUS_BAR else KEYBOARD_TOP
        assertTrue(whole.top >= top.dp && whole.bottom <= bottom.dp, "$place is not above the keyboard")
        assertTrue(seen.bottom - seen.top >= whole.bottom - whole.top, "$place is cut off")
        assertTrue(whole.bottom - whole.top >= leastHeight.dp, "$place is squashed")
    }

    private fun atScale(
        scale: Float,
        check: () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(scale)
        check()
    }

    /** Picks while typing where Done has the least room, and applies the pick without closing the keyboard first. */
    private fun pickAndApply(
        choiceDialog: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show(content)
        composeTestRule.onAllNodesWithText("Any").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let {
            composeTestRule.onNodeWithText("Any").performClick()
            composeTestRule.waitForIdle()
        }
        val field = composeTestRule.onNode(hasSetTextAction())
        setKeyboard(up = false, sheet = true)
        field.performClick()
        setKeyboard(up = true, sheet = true)
        field.performTextInput("Joint")
        composeTestRule.onAllNodes(hasText("Joint current") and !hasSetTextAction())[0].performClick()
        composeTestRule.waitForIdle()

        assertWhollyAboveKeyboard("Done", hasText("Done"), 20f, choiceDialog)
        composeTestRule.onNodeWithText("Done").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Joint current", picked)
    }

    private fun applyFilter() =
        pickAndApply {
            ChoiceSheet(
                title = "Accounts",
                options = ACCOUNTS.map { it.id to it.label },
                initial = emptySet(),
                onDismiss = {},
                onDone = { picked = it.single() },
            )
        }

    private fun applyRuleValues() =
        pickAndApply(choiceDialog = true) {
            RuleChoiceField("Account", "Any", ACCOUNTS.map { it.id to it.label }, emptySet(), multiple = true) { picked = it.single() }
        }

    @Test fun filterDoneIsReachableAtHugeText() = atScale(2f, ::applyFilter)

    @Test fun filterDoneIsReachableAtNormalText() = applyFilter()

    @Test
    @Config(qualifiers = "w340dp-h411dp")
    fun filterDoneIsReachableInANarrowWindow() = applyFilter()

    @Test fun ruleDoneIsReachableWhileTyping() = applyRuleValues()

    @Test fun ruleDoneIsReachableAtHugeText() = atScale(2f, ::applyRuleValues)

    @Test fun payeePageShowsFieldAndResult() = payeePage()

    @Test fun payeePageAtLargeText() = atScale(1.3f, ::payeePage)

    @Test fun payeePageAtHugeText() = atScale(2f, ::payeePage)

    @Test fun categoryPageShowsFieldAndResult() = categoryPage()

    @Test fun categoryPageAtLargeText() = atScale(1.3f, ::categoryPage)

    @Test fun categoryPageAtHugeText() = atScale(2f, ::categoryPage)

    @Test fun accountSheetShowsFieldAndResult() = accountSheet()

    @Test fun accountSheetAtLargeText() = atScale(1.3f, ::accountSheet)

    @Test fun accountSheetAtHugeText() = atScale(2f, ::accountSheet)

    @Test fun categoryDialogShowsFieldAndResult() = categoryDialog()

    @Test fun categoryDialogAtHugeText() = atScale(2f, ::categoryDialog)

    @Test fun reviewPickerShowsFieldAndResult() = reviewPicker()

    @Test fun reviewPickerAtHugeText() = atScale(2f, ::reviewPicker)

    @Test fun ruleChoiceShowsFieldAndResult() = ruleChoice()

    @Test fun ruleChoiceAtHugeText() = atScale(2f, ::ruleChoice)

    @Test fun filterSheetShowsFieldAndResult() = filterSheet()

    @Test fun filterSheetAtHugeText() = atScale(2f, ::filterSheet)

    @Test fun settingsSearchShowsFieldAndResult() = settingsSearch()

    @Test fun settingsSearchAtLargeText() = atScale(1.3f, ::settingsSearch)

    @Test fun settingsSearchAtHugeText() = atScale(2f, ::settingsSearch)
}
