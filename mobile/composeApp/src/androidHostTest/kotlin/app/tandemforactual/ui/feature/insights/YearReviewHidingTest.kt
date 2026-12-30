package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.hiddenPurchases
import app.tandemforactual.data.planning.hidePurchase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.YearReviewToggle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val REPAIR =
    YearReviewPurchase("Auto Repair Shop", "Car maintenance", "2026-06-14", 128_400, false, false, id = "repair", oneOff = true)
private val LAPTOP =
    YearReviewPurchase("Electronics Store", "Electronics", "2026-03-02", 94_900, false, false, id = "laptop", oneOff = true)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h923dp-mdpi")
class YearReviewHidingTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val navigation =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    @Before
    fun observe(): Unit =
        runBlocking {
            database.useReaderConnection { }
            with(session.planning) { observing.observe(BUDGET) }
            withTimeout(5_000) { while (!session.planning.yearReviewLoaded(BUDGET)) delay(10) }
        }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun hidingTheLargestBringsTheNextAndCanBeUndone() {
        showPage()

        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performScrollTo().performClick()

        waitForStored(setOf("repair"))
        composeTestRule.onNodeWithText("Hide").assertDoesNotExist()
        composeTestRule.onNodeWithText("Electronics Store", substring = true).assertExists()
        composeTestRule.onNodeWithText("Auto Repair Shop", substring = true).assertDoesNotExist()
        composeTestRule
            .onNodeWithText("Hidden. Still counts in your totals.")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeTestRule.onNodeWithText("Show hidden").assertDoesNotExist()

        composeTestRule.onNodeWithText("Undo").performScrollTo().performClick()

        waitForStored(emptySet())
        composeTestRule.onNodeWithText("Auto Repair Shop", substring = true).assertExists()
        composeTestRule.onNodeWithText("Hidden. Still counts in your totals.").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).assertExists()
    }

    @Test
    fun theMessageGivesWayToHideForTheNextPurchase() {
        showPage()
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performScrollTo().performClick()
        waitForStored(setOf("repair"))
        composeTestRule.onNodeWithText("Show hidden").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(UNDO_ACTION_NOTICE_MILLIS + 1_000)

        composeTestRule.onNodeWithText("Hidden. Still counts in your totals.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Undo").assertDoesNotExist()
        composeTestRule.onNodeWithText("Show hidden").assertExists()
        composeTestRule.onNodeWithContentDescription("Hide Electronics Store, \$949.00").assertExists()
    }

    @Test
    fun theMenuBringsHiddenPurchasesBack() {
        hide("repair")
        showPage(story = true)
        composeTestRule.onNodeWithText("Show hidden purchases").assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Show hidden purchases").performClick()

        waitForStored(emptySet())
        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review").assertExists()
        composeTestRule.onNodeWithText("Show hidden purchases").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun undoStaysReachableOnASmallPhoneWithLargeText() {
        showPage(fontScale = 2f)
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performSemanticsAction(SemanticsActions.OnClick)
        waitForStored(setOf("repair"))

        composeTestRule.onNodeWithText("Hidden. Still counts in your totals.").assertExists()
        composeTestRule.onNodeWithText("Undo").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun theCardKeepsWordsWholeOnASmallPhoneWithLargeText() {
        showPage(fontScale = 2f)

        listOf("Auto Repair Shop", "Car maintenance").forEach { assertWordsWhole(it) }
    }

    private fun assertWordsWhole(text: String) {
        // A page composes its parts more than once to measure them.
        val nodes = composeTestRule.onAllNodesWithText(text, useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        repeat(nodes.fetchSemanticsNodes().size) { index ->
            nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        }
        assertTrue(results.isNotEmpty(), "$text is not shown")
        results.forEach { layout ->
            (1 until layout.lineCount).forEach {
                val start = layout.getLineStart(it)
                assertTrue(text[start - 1].isWhitespace(), "$text breaks before '${text.substring(start)}'")
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun theMessageAndUndoShareALine() {
        showPage()
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performSemanticsAction(SemanticsActions.OnClick)
        waitForStored(setOf("repair"))

        val message = composeTestRule.onNodeWithText("Hidden. Still counts in your totals.").getUnclippedBoundsInRoot()
        val undo = composeTestRule.onNodeWithText("Undo").getUnclippedBoundsInRoot()

        assertTrue(message.right <= undo.left, "$message overlaps $undo")
        assertTrue(message.top >= undo.top && message.bottom <= undo.bottom, "$message is not beside $undo")
    }

    @Test
    fun hidingTheLastOneOffersOnlyUndoForAWhile() {
        showPage(report(listOf(REPAIR)))
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performScrollTo().performClick()
        waitForStored(setOf("repair"))

        composeTestRule.onNodeWithText("Undo").assertExists()
        composeTestRule.onNodeWithText("Show hidden").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(UNDO_ACTION_NOTICE_MILLIS + 1_000)

        composeTestRule.onNodeWithText("Show hidden").assertExists()
    }

    @Test
    fun onceSomethingIsHiddenShowHiddenStandsBesideHide() {
        hide("repair")
        showPage()

        val first = composeTestRule.onNodeWithText("Hide").getUnclippedBoundsInRoot()
        val second = composeTestRule.onNodeWithText("Show hidden").getUnclippedBoundsInRoot()
        assertTrue(first.right <= second.left && first.top == second.top, "$first $second")
        composeTestRule
            .onNodeWithContentDescription("Show hidden purchases")
            .assertHeightIsAtLeast(48.dp)
            .performScrollTo()
            .performClick()

        waitForStored(emptySet())
        composeTestRule.onNodeWithText("Show hidden").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun withLargeTextShowHiddenStandsBelowHide() {
        hide("repair")
        showPage(fontScale = 2f)

        val first = composeTestRule.onNodeWithText("Hide").assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val second = composeTestRule.onNodeWithText("Show hidden").assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()

        assertTrue(first.bottom <= second.top, "$first $second")
    }

    @Test
    fun theCardStaysWhereItWas() {
        showPage(story = true)
        val card = { composeTestRule.onNodeWithText("Largest one-off purchase", substring = true).getUnclippedBoundsInRoot() }
        val before = card()

        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performSemanticsAction(SemanticsActions.OnClick)
        waitForStored(setOf("repair"))

        assertEquals(before, card())
    }

    @Test
    fun withNoPurchaseLeftTheTicketGoesAndThePageStays() {
        hide("repair")
        hide("laptop")
        showPage()

        composeTestRule.onNodeWithText("Purchases that stood out").assertExists()
        composeTestRule.onNodeWithText("Largest", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Show hidden").assertExists()
    }

    @Test
    fun withoutAWeekdayHabitAndNothingLeftThePageStillStands() {
        hide("repair")
        showPage(report(listOf(REPAIR)).copy(weekdayPurchaseCounts = List(7) { 0 }))

        composeTestRule.onNodeWithText("Purchases that stood out").assertExists()
        composeTestRule.onNodeWithText("Show hidden").assertExists()
    }

    @Test
    fun aHiddenPurchaseThatIsGoneIsNotOfferedBack() {
        hide("deleted")
        showPage()

        composeTestRule.onNodeWithText("Auto Repair Shop", substring = true).assertExists()
        composeTestRule.onNodeWithText("Show hidden purchases").assertDoesNotExist()
    }

    @Test
    fun theMenuDoesNotOfferBackAPurchaseThatIsGone() {
        hide("deleted")
        showPage(story = true)

        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()

        composeTestRule.onNodeWithText("Turn off Year in review").assertExists()
        composeTestRule.onNodeWithText("Show hidden purchases").assertDoesNotExist()
    }

    @Test
    fun hideSaysNothingPrivateWhileNamesAreHidden() {
        state.privacyModeEnabled = true
        showPage()

        composeTestRule.onNodeWithContentDescription("Hide this purchase").assertExists()
    }

    @Test
    fun theButtonsAreLargeEnoughAtTwiceTheTextSize() {
        showPage(fontScale = 2f)
        composeTestRule.onNodeWithText("Hide").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription(HIDE_REPAIR).performSemanticsAction(SemanticsActions.OnClick)
        waitForStored(setOf("repair"))

        composeTestRule.onNodeWithText("Undo").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun nothingShowsBeforeTheBudgetsChoicesHaveLoaded() {
        state.selectedBudgetId = "not-loaded"
        showPage()

        composeTestRule.onNodeWithText("Purchases that stood out").assertDoesNotExist()

        with(session.planning) { observing.observe("not-loaded") }

        composeTestRule.waitUntil(5_000) {
            runCatching { composeTestRule.onNodeWithText("Purchases that stood out").assertExists() }.isSuccess
        }
    }

    @Test
    fun aLockedBudgetOffersNeitherHidingNorTurningOff() {
        state.lockEditing = true
        runBlocking { AppPreferencesStore(database).putValue("readOnlyMode", "true") }
        showPage(story = true)

        composeTestRule.onNodeWithText("Purchases that stood out").assertExists()
        composeTestRule.onNodeWithText("Hide").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Year in review options").assertDoesNotExist()
    }

    @Test
    fun theSampleBudgetOffersNeitherHidingNorTurningOff() {
        state.selectedBudgetId = SAMPLE
        with(session.planning) { observing.observe(SAMPLE) }
        showPage(story = true)

        composeTestRule.waitUntil(5_000) { session.planning.yearReviewLoaded(SAMPLE) }
        composeTestRule.onNodeWithText("Purchases that stood out").assertExists()
        composeTestRule.onNodeWithText("Hide").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Year in review options").assertDoesNotExist()
    }

    @Test
    fun theMenuButtonFitsAtTwiceTheTextSize() = assertMenuButtonFits()

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun theMenuButtonFitsInALowWindow() = assertMenuButtonFits()

    @Test
    fun theSettingsSwitchHasADividerAboveIt() {
        show { Column { YearReviewToggle(state, session) } }

        val top = composeTestRule.onNode(isToggleable() and hasText("Year in review")).getUnclippedBoundsInRoot().top

        assertTrue(top > 0.dp, "The switch starts at $top")
    }

    private fun assertMenuButtonFits() {
        showPage(story = true, fontScale = 2f)

        val options = composeTestRule.onNodeWithContentDescription("Year in review options")
        options.assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        val menu = options.getUnclippedBoundsInRoot()
        val close = composeTestRule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot()
        val window = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        assertTrue(menu.right <= close.left, "$menu overlaps $close")
        assertTrue(close.right <= window.right && menu.top >= window.top, "$menu $close in $window")
    }

    private fun report(purchases: List<YearReviewPurchase> = listOf(REPAIR, LAPTOP)) =
        yearReviewLayoutReport().copy(largestPurchases = purchases)

    private fun showPage(
        report: YearReviewFigures = report(),
        fontScale: Float = 1f,
        story: Boolean = false,
    ) = show {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            YearReviewSwitchable(state, navigation, session) {
                if (story) {
                    val actions = YearReviewStoryActions(YearReviewPageKind.MOMENTS.ordinal, {}, {}, {}, {})
                    YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
                } else {
                    YearReviewMomentsPage(state, report)
                }
            }
        }
    }

    private fun hide(id: String) {
        runBlocking {
            checkNotNull(session.planning.planningStore(BUDGET)).hidePurchase(id)
            withTimeout(5_000) { while (id !in session.planning.hiddenPurchases(BUDGET)) delay(10) }
        }
    }

    private fun waitForStored(ids: Set<String>) {
        val store = checkNotNull(session.planning.planningStore(BUDGET))
        composeTestRule.waitUntil(5_000) {
            composeTestRule.waitForIdle()
            runBlocking { store.hiddenPurchases().first() } == ids && session.planning.hiddenPurchases(BUDGET) == ids
        }
        composeTestRule.waitForIdle()
    }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { content() }
        }
    }

    private companion object {
        const val BUDGET = "budget"
        const val SAMPLE = "demo-sample"
        const val HIDE_REPAIR = "Hide Auto Repair Shop, \$1,284.00"
    }
}
