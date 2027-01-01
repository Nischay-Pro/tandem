@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.sampleState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.TransactionItem
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LOW = "w891dp-h360dp-land"
private const val LOWER = "w891dp-h320dp-land"
private const val NARROW = "w480dp-h360dp-land"
private const val LARGEST = 2f
private const val ROW_ROOM = 48f
private const val LATER_MILLIS = 500L
private const val SOON_MILLIS = 100L

/** A landscape phone or a folded screen: the page under the header still shows what it is for. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LowWindowContentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private lateinit var shell: AppShellState

    @Test
    @Config(qualifiers = LOW)
    fun theTransactionUnderReviewShowsAt360() = assertReviewShows()

    @Test
    @Config(qualifiers = LOWER)
    fun theTransactionUnderReviewShowsAt320() = assertReviewShows()

    @Test
    @Config(qualifiers = LOW)
    fun theTransactionUnderReviewCanBeReadAt360AtTheLargestText() = assertReviewReachable()

    @Test
    @Config(qualifiers = LOWER)
    fun theTransactionUnderReviewCanBeReadAt320AtTheLargestText() = assertReviewReachable()

    @Test
    @Config(qualifiers = NARROW)
    fun aNarrowLowWindowScrollsTheCardAndItsButtonsTogether() = assertReviewReachable(1f)

    @Test
    @Config(qualifiers = LOW)
    fun aCategoryCanBeReachedAt360() = assertCategoryReachable(1f)

    @Test
    @Config(qualifiers = LOWER)
    fun aCategoryCanBeReachedAt320() = assertCategoryReachable(1f)

    @Test
    @Config(qualifiers = LOW)
    fun aCategoryCanBeReachedAt360AtTheLargestText() = assertCategoryReachable(LARGEST)

    @Test
    @Config(qualifiers = LOWER)
    fun aCategoryCanBeReachedAt320AtTheLargestText() = assertCategoryReachable(LARGEST)

    @Test
    @Config(qualifiers = NARROW)
    fun theNextTransactionArrivesAtTheTopAfterSkipping() {
        showReview(LARGEST)
        bringClear(button("Skip for now"))
        composeTestRule.onNode(button("Skip for now")).performClick()
        composeTestRule.waitForIdle()
        assertAtTheTop("23.00")
    }

    @Test
    @Config(qualifiers = NARROW)
    fun theNextTransactionArrivesAtTheTopWhenASyncRemovesThisOne() {
        showReview(LARGEST)
        bringClear(button("Skip for now"))
        composeTestRule.runOnIdle { shell.liveUncategorized = shell.liveUncategorized.drop(1) }
        composeTestRule.waitForIdle()
        assertAtTheTop("23.00")
    }

    @Test
    @Config(qualifiers = LOW)
    fun theSecondTapOfADoubleTapLeavesTheNextTransactionAlone() {
        showReview(1f)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNode(button("Skip for now")).performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNode(button("Categorize")).performClick()
        // Long enough for a picker to have opened, well short of a double tap's length.
        composeTestRule.mainClock.advanceTimeBy(SOON_MILLIS)
        composeTestRule.onNode(isDialog()).assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(LATER_MILLIS)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.onNode(button("Categorize")).performClick()
        composeTestRule.onNode(isDialog()).assertExists()
    }

    @Test
    @Config(qualifiers = LOW)
    fun addGroupEndsTheCategoriesInALowWindow() {
        showBudget(1f)
        val add = button("Add group")
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToNode(add)
        composeTestRule.onAllNodes(add).assertCountEquals(1)
        bringClear(add)
    }

    private fun assertAtTheTop(amount: String) {
        val page = composeTestRule.onNode(hasScrollAction()).fetchSemanticsNode()
        assertEquals(0f, page.config[SemanticsProperties.VerticalScrollAxisRange].value())
        composeTestRule.onNode(text(amount), useUnmergedTree = true).assertIsDisplayed()
    }

    private fun assertReviewShows() {
        showReview(1f)
        assertClear(text("Corner Bakery"), inCard = true)
        assertClear(text("12.50"), inCard = true)
        listOf("Skip for now", "Categorize", "Open transaction").forEach { bringClear(button(it)) }
        composeTestRule.onNode(text("Corner Bakery")).performTouchInput { swipeLeft() }
        composeTestRule.onNode(text("Hillside Pharmacy")).assertExists()
    }

    private fun assertReviewReachable(fontScale: Float = LARGEST) {
        showReview(fontScale)
        bringClear(text("12.50"), inCard = true)
        bringClear(text("Corner Bakery"), inCard = true)
        listOf("Categorize", "Open transaction", "Skip for now").forEach { bringClear(button(it)) }
        composeTestRule.onNode(button("Skip for now")).performClick()
        composeTestRule.onNode(text("Hillside Pharmacy")).assertExists()
    }

    private fun showBudget(fontScale: Float) {
        show(AppRoute.BUDGET, fontScale)
        val categories = listOf("Groceries", "Electricity").map { LiveCategorySummary(it, it, 45_000, -12_000, 33_000) }
        val groups = listOf(LiveCategoryGroupSummary("bills", "Household", categories))
        composeTestRule.runOnIdle { shell.liveBudgetMonth = LiveBudgetMonthSummary(120_000, 500_000, 90_000, -24_000, groups) }
        composeTestRule.waitForIdle()
    }

    private fun assertCategoryReachable(fontScale: Float) {
        showBudget(fontScale)
        val row = text("Groceries") and hasClickAction()
        val list = composeTestRule.onNode(hasScrollToIndexAction())
        // Scrolling a list with no room never ends, so the room is checked first.
        val room = list.fetchSemanticsNode().boundsInRoot.height
        assertTrue(room >= ROW_ROOM, "The category list is $room high")
        list.performScrollToNode(row)
        bringClear(row)
    }

    private fun showReview(fontScale: Float) {
        show(AppRoute.REVIEW_TRANSACTIONS, fontScale)
        composeTestRule.runOnIdle {
            shell.liveUncategorized =
                listOf(
                    TransactionItem("Corner Bakery", "", "Nov 19", -1_250L, "C", recordId = "t1"),
                    TransactionItem("Hillside Pharmacy", "", "Nov 20", -2_300L, "H", recordId = "t2"),
                )
        }
        composeTestRule.waitForIdle()
    }

    private fun show(
        route: AppRoute,
        fontScale: Float,
    ) {
        val state = sampleState().apply { selectedBudget = "Maple Court household" }
        // The review is opened from Home, which keeps the bottom bar under it.
        val below = listOfNotNull(AppRoute.HOME.takeIf { route == AppRoute.REVIEW_TRANSACTIONS })
        val backStack = mutableStateListOf<AppRouteEntry>()
        (below + route).forEachIndexed { index, shown -> backStack.add(AppRouteEntry(shown, index + 1L)) }
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                ShellUnderTest(state, session, backStack) { shell = it }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun text(value: String) = hasText(value, substring = true)

    private fun button(label: String) = hasText(label) and hasClickAction()

    private fun barTop() =
        composeTestRule
            .onNode(button("Activity"))
            .fetchSemanticsNode()
            .boundsInRoot.top

    /** The card reads as one node, so a line [inCard] is looked for in the unmerged tree. */
    private fun node(
        matcher: SemanticsMatcher,
        inCard: Boolean,
    ) = composeTestRule.onNode(matcher, useUnmergedTree = inCard).fetchSemanticsNode()

    /** Whole, and above the bottom bar. */
    private fun assertClear(
        matcher: SemanticsMatcher,
        inCard: Boolean = false,
    ) {
        val node = node(matcher, inCard)
        val bounds = node.boundsInRoot
        assertTrue(
            bounds.height >= node.size.height - 1f && bounds.bottom <= barTop() + 1f,
            "${matcher.description}: $bounds of height ${node.size.height} with the bottom bar at ${barTop()}",
        )
    }

    /** Scrolls the page as far as [matcher] needs to stand between the header and the bottom bar. */
    private fun bringClear(
        matcher: SemanticsMatcher,
        inCard: Boolean = false,
    ) {
        val node = node(matcher, inCard)
        val page = composeTestRule.onNode(hasScrollAction()).fetchSemanticsNode()
        val below = node.positionInRoot.y + node.size.height - barTop()
        val above = node.positionInRoot.y - page.boundsInRoot.top
        val by = if (below > 0) below else above.coerceAtMost(0f)
        if (by != 0f) {
            composeTestRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
            composeTestRule.waitForIdle()
        }
        assertClear(matcher, inCard)
    }
}
