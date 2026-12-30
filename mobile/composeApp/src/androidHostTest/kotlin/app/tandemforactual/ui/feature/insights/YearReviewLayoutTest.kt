package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalTabletopFold
import app.tandemforactual.ui.design.theme.TabletopFold
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every page of the story at each kind of window: all of it can be read and touched. Sizes are in dp, one to a px. */
@RunWith(RobolectricTestRunner::class)
class YearReviewLayoutTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = "budget" }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    /** The in-memory tables are made before the page's queries can race each other to them. */
    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun smallPhone() = assertEveryPageReadable()

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun tallPhone() = assertEveryPageReadable()

    @Test
    @Config(qualifiers = "w923dp-h411dp-land-mdpi")
    fun landscape() = assertEveryPageReadable(shareInView = true)

    @Test
    @Config(qualifiers = "w600dp-h960dp-mdpi")
    fun tablet() = assertEveryPageReadable()

    @Test
    @Config(qualifiers = "w960dp-h600dp-land-mdpi")
    fun tabletOnItsSide() = assertEveryPageReadable()

    @Test
    @Config(qualifiers = "w852dp-h883dp-mdpi")
    fun unfoldedWithAHinge() = assertEveryPageReadable(hinge = WindowHinge(420f, 432f))

    @Test
    @Config(qualifiers = "w411dp-h1005dp-mdpi")
    fun flipHalfOpen() = assertEveryPageReadable(fold = TabletopFold(495f, 510f, 1005f))

    @Test
    @Config(qualifiers = "w360dp-h380dp-mdpi")
    fun flipCover() = assertEveryPageReadable()

    @Test
    @Config(qualifiers = "w360dp-h380dp-mdpi")
    fun theCueJumpsWithReducedMotion() {
        show(YearReviewPageKind.CATEGORIES, scale = 2f)
        val scroller = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

        fun at() =
            composeTestRule
                .onAllNodes(scroller)
                .fetchSemanticsNodes()
                .sumOf { it.config[SemanticsProperties.VerticalScrollAxisRange].value().toDouble() }
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription(CUE).performClick()
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        val soon = at()
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertTrue(soon > 0, "the cue did nothing")
        assertEquals(at(), soon, "the view was still moving")
    }

    @Test
    @Config(qualifiers = "w360dp-h380dp-mdpi")
    fun aSplitTicketIsReadAsTwoSentences() {
        show(YearReviewPageKind.MOMENTS, scale = 2f)

        composeTestRule.onNode(hasText("Largest purchase") and hasText("1,284", substring = true)).assertExists()
        composeTestRule.onNode(hasText("Car maintenance") and hasText("Jun 14, 2026", substring = true)).assertExists()
        composeTestRule.onNode(hasText("Largest purchase") and hasText("Car maintenance")).assertDoesNotExist()
    }

    private fun show(
        kind: YearReviewPageKind,
        scale: Float,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    val actions = YearReviewStoryActions(kind.ordinal, {}, {}, {}, {})
                    YearReviewStory(state, navigation, session, emptyList(), null, YEAR, yearReviewLayoutReport(), actions)
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun assertEveryPageReadable(
        hinge: WindowHinge? = null,
        fold: TabletopFold? = null,
        shareInView: Boolean = false,
    ) {
        var page by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, scale),
                    LocalWindowHinge provides hinge,
                    LocalTabletopFold provides fold,
                ) {
                    key(page, scale) {
                        val actions = YearReviewStoryActions(page, {}, {}, {}, {})
                        YearReviewStory(state, navigation, session, emptyList(), null, YEAR, yearReviewLayoutReport(), actions)
                    }
                }
            }
        }
        listOf(1f, 2f).forEach { size ->
            YearReviewPageKind.entries.indices.forEach { index ->
                composeTestRule.runOnIdle {
                    scale = size
                    page = index
                }
                composeTestRule.waitForIdle()
                val where = "page $index at text $size"
                assertRest(where)
                if (shareInView && size == 1f && YearReviewPageKind.entries[index] in WHOLE_IN_LANDSCAPE) assertNoCue(where)
                if (shareInView && size == 1f && YearReviewPageKind.entries[index] == YearReviewPageKind.FINISH) assertShareInView()
                assertAllText(where, hinge, fold)
                assertTouchTargets(where)
            }
        }
    }

    /** As the page arrives: nothing is cut by the lower edge of a view, and there is a cue exactly when there is more. */
    private fun assertRest(where: String) {
        val items =
            composeTestRule.onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or hasClickAction() or hasTestTag(YEAR_REVIEW_CLOSING_TAG),
                useUnmergedTree = true,
            )
        items.fetchSemanticsNodes().forEach { node ->
            val view = node.scrollingAncestor()?.boundsInRoot ?: return@forEach
            val top = node.positionInRoot.y
            val bottom = top + node.size.height
            val cut = top < view.bottom - 1 && bottom > view.bottom + 1
            val what = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: node.config.toString()
            assertTrue(!cut || node.size.height > view.height, "$where: $what is cut by the edge at $view")
        }
        val more =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .fetchSemanticsNodes()
                .count { node ->
                    val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
                    range.value() < range.maxValue()
                }
        val cues = composeTestRule.onAllNodes(hasContentDescription(CUE)).fetchSemanticsNodes().size
        assertEquals(more, cues, "$where: a cue for each part with more below")
    }

    private fun SemanticsNode.scrollingAncestor(): SemanticsNode? =
        generateSequence(parent) { it.parent }.firstOrNull { SemanticsProperties.VerticalScrollAxisRange in it.config }

    private fun assertNoCue(where: String) {
        val cues = composeTestRule.onAllNodes(hasContentDescription(CUE)).fetchSemanticsNodes().size
        val parts =
            composeTestRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .fetchSemanticsNodes()
                .joinToString { "${it.boundsInRoot} more ${it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue()}" }
        assertEquals(0, cues, "$where: scrolls; $parts")
    }

    private fun assertShareInView() {
        val share = composeTestRule.onNodeWithText(SHARE).fetchSemanticsNode()
        val window = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val view = share.scrollingAncestor()?.boundsInRoot ?: window
        assertTrue(share.positionInRoot.y + share.size.height <= view.bottom, "$SHARE is not in view: $view")
    }

    /**
     * Each text can be brought wholly into the window, clear of a hinge or a fold. What is read as one but is taller
     * than the view that scrolls it is checked line by line.
     */
    private fun assertAllText(
        where: String,
        hinge: WindowHinge?,
        fold: TabletopFold?,
    ) {
        val window = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val texts = composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        val tall = mutableSetOf<Int>()
        repeat(texts.fetchSemanticsNodes().size) { index ->
            val text = texts[index]
            // What doesn't scroll is already where it will be.
            runCatching { text.performScrollTo() }
            val node = text.fetchSemanticsNode()
            val view = node.scrollingAncestor()?.boundsInRoot
            if (view != null && node.size.height > view.height) {
                tall += node.id
            } else {
                assertWhole(where, node, window, hinge, fold)
            }
        }
        if (tall.isEmpty()) return
        val lines = composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        var checked = 0
        repeat(lines.fetchSemanticsNodes().size) { index ->
            val line = lines[index]
            if (generateSequence(line.fetchSemanticsNode()) { it.parent }.none { it.id in tall }) return@repeat
            runCatching { line.performScrollTo() }
            assertWhole(where, line.fetchSemanticsNode(), window, hinge, fold)
            checked++
        }
        assertTrue(checked > 0, "$where: nothing to read in what is taller than the view")
    }

    private fun assertWhole(
        where: String,
        node: SemanticsNode,
        window: Rect,
        hinge: WindowHinge?,
        fold: TabletopFold?,
    ) {
        val bounds = node.boundsInRoot
        val name = "$where: ${node.config.getOrNull(SemanticsProperties.Text)?.joinToString()}"
        val whole = bounds.height >= node.size.height - 1 && bounds.width >= node.size.width - 1
        assertTrue(whole, "$name is cut off: ${node.size} shows $bounds in $window")
        assertTrue(bounds.bottom <= window.bottom && bounds.right <= window.right, "$name is outside the window")
        if (hinge != null) assertTrue(bounds.right <= hinge.left || bounds.left >= hinge.right, "$name is on the hinge")
        if (fold != null) assertTrue(bounds.bottom <= fold.top || bounds.top >= fold.bottom, "$name is on the fold")
    }

    /** Each control is itself big enough to touch, whole once brought into view, and clear of every other one. */
    private fun assertTouchTargets(where: String) {
        val controls = composeTestRule.onAllNodes(hasClickAction())
        repeat(controls.fetchSemanticsNodes().size) { index ->
            val control = controls[index]
            runCatching { control.performScrollTo() }
            val node = control.fetchSemanticsNode()
            assertTrue(node.size.width >= TOUCH && node.size.height >= TOUCH, "$where: a control is small: ${node.size}")
            val shown = node.boundsInRoot
            val whole = shown.width >= node.size.width - 1 && shown.height >= node.size.height - 1
            assertTrue(whole, "$where: a control of ${node.size} shows only $shown")
            controls.fetchSemanticsNodes().filter { it.id != node.id }.forEach { other ->
                val over = shown.intersect(other.boundsInRoot)
                assertTrue(over.width < 1f || over.height < 1f, "$where: controls overlap at $over")
            }
        }
    }

    private companion object {
        const val YEAR = LAYOUT_YEAR
        const val TOUCH = 47.5f
        const val CUE = "Show more"
        val WHOLE_IN_LANDSCAPE =
            setOf(YearReviewPageKind.CATEGORIES, YearReviewPageKind.PAYEES, YearReviewPageKind.BALANCES, YearReviewPageKind.FINISH)
        const val SHARE = "Share Tandem"
    }
}

internal const val LAYOUT_YEAR = 2026

private val LAYOUT_CATEGORIES =
    listOf(
        YearReviewCategory("rent", "Rent", 2_220_000),
        YearReviewCategory("groceries", "Groceries", 716_881),
        YearReviewCategory("car", "Car payment", 384_000),
        YearReviewCategory("investing", "Investing", 360_000),
        YearReviewCategory("dining", "Dining out", 236_443),
    )

internal fun yearReviewLayoutReport(
    categories: List<YearReviewCategory> = LAYOUT_CATEGORIES,
    payees: List<String> = listOf("Corner Market", "Auto Repair Shop", "Airline", "Seaside Hotel", "Taco Stand"),
) = YearReviewFigures(
    year = LAYOUT_YEAR,
    throughDate = "2026-12-28",
    incomeMinor = 7_291_756,
    spendingMinor = 5_473_180,
    purchaseCount = 380,
    purchaseDayCount = 239,
    months = List(12) { YearReviewMonth(it + 1, 380_000L + it % 5 * 40_000L, 30, 600_000, 2) },
    categories = categories,
    allCategorySpending = categories,
    categoryPurchaseCounts = listOf(YearReviewCategoryPurchaseCount("coffee", "Coffee", 70)),
    debtBalanceReductionMinor = 309_987,
    cardDebtGrew = false,
    payees = payees.mapIndexed { index, name -> YearReviewPayee(name, name, 470_974L - index * 80_000L) },
    largestPurchases = listOf(YearReviewPurchase(payees[1], "Car maintenance", "2026-06-14", 128_400, false, false)),
    smallestPurchase = null,
    mostExpensiveDay = null,
    leastExpensiveDay = null,
    weekdayPurchaseCounts = listOf(44, 59, 48, 54, 50, 60, 65),
    busiestDay = null,
    previousYear = YearReviewComparison(5_100_000),
    netWorthChangeMinor = 2_633_416,
    accountClassChanges = emptyList(),
    unconvertedTransactionCurrencies = emptySet(),
    missingRateCurrencies = emptySet(),
)
