@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import android.graphics.Bitmap
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** A fact's sheet over the scene, the month chart in a view of its own, and what a screen reader is told. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewSheetAndChartTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = "budget" }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val explaining = mutableStateOf(false)
    private var page by mutableIntStateOf(YearReviewPageKind.FACTS.ordinal)
    private var report = yearReviewLayoutReport()

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun theSceneWakesHoweverAFactsSheetGoes() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalYearReviewCovered provides explaining.value,
                LocalYearReviewExplaining provides explaining,
            ) {
                key(page) { Story(1f, reduceMotion = false) }
            }
        }
        settle()
        assertTrue(sceneMoves(), "the scene stands still before any sheet")

        openSheet()
        composeTestRule.onNode(hasContentDescription("Close") and hasAnyAncestor(isDialog())).performClick()
        assertAwake("closed")

        openSheet()
        composeTestRule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        assertAwake("closed by back")

        openSheet()
        composeTestRule.runOnIdle { page = YearReviewPageKind.COVER.ordinal }
        assertAwake("the page was left")
    }

    @Test
    // The cover screen less its status and gesture bars.
    @Config(qualifiers = "w361dp-h349dp-mdpi")
    fun theMonthChartStaysInViewWhicheverMonthIsTapped() {
        page = YearReviewPageKind.RIDE.ordinal
        composeTestRule.setContent { Story(2f, reduceMotion = true) }
        composeTestRule.waitForIdle()
        repeat(MOST_VIEWS) {
            val cues = composeTestRule.onAllNodes(hasContentDescription(CUE))
            if (cues.fetchSemanticsNodes().isNotEmpty()) cues[0].performClick()
            composeTestRule.waitForIdle()
        }
        assertChartInView("May: $5,400.00")
        val views = scrollEnd()

        tapMonth(JUNE)
        assertChartInView("Jun: $3,800.00")
        assertEquals(views, scrollEnd(), "June changed how many views there are")

        tapMonth(MAY)
        assertChartInView("May: $5,400.00")
        assertEquals(views, scrollEnd(), "May changed how many views there are")
    }

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun theChapterSegmentsSpeakNoPercent() {
        composeTestRule.setContent { Story(1f, reduceMotion = true) }
        val segments =
            composeTestRule
                .onNode(hasContentDescription("Chapter ", substring = true))
                .fetchSemanticsNode()
                .config
        assertFalse(SemanticsProperties.ProgressBarRangeInfo in segments, "a percent is spoken")
        assertEquals(LiveRegionMode.Polite, segments[SemanticsProperties.LiveRegion])
        assertEquals(
            listOf("Previous chapter", "Next chapter"),
            segments[SemanticsActions.CustomActions].map { it.label },
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun theBusiestDayAndItsSentenceAreOneStop() {
        page = YearReviewPageKind.MOMENTS.ordinal
        composeTestRule.setContent { Story(1f, reduceMotion = true) }
        composeTestRule.onNode(hasText("Sunday") and hasText(HABIT)).assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun thePageOfTheLargestPurchaseIsNamedForIt() {
        page = YearReviewPageKind.MOMENTS.ordinal
        composeTestRule.setContent { Story(1f, reduceMotion = true) }
        assertTrue(composeTestRule.onAllNodes(hasText("Purchases that stood out")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w361dp-h349dp-mdpi")
    fun theSentenceInItsOwnViewNamesTheDay() {
        page = YearReviewPageKind.MOMENTS.ordinal
        composeTestRule.setContent { Story(2f, reduceMotion = true) }
        composeTestRule.onNode(hasContentDescription("Sunday: $HABIT")).assertExists()
    }

    @Test
    // The words stand over the chart here, with little to spare.
    @Config(qualifiers = "w361dp-h399dp-mdpi")
    fun aShorterAmountIsDrawnNoBiggerThanThePeaks() {
        page = YearReviewPageKind.RIDE.ordinal
        val months =
            report.months.mapIndexed { index, month ->
                when (index) {
                    MAY -> month.copy(spendingMinor = SEVEN_FIGURES)
                    JUNE -> month.copy(spendingMinor = 0L)
                    else -> month
                }
            }
        report = report.copy(months = months)
        composeTestRule.setContent { Story(2f, reduceMotion = true) }
        composeTestRule.waitForIdle()
        val figure = figureHeight("$1,234,567.89")
        val chart = chart().size.height
        val views = scrollEnd()

        tapMonth(JUNE)
        assertEquals(figure, figureHeight("$0.00"), "June's figure is not May's size")
        // "Jun" is a shorter sentence than the peak's, so the chart may gain a line but never lose one.
        assertTrue(chart().size.height >= chart, "June squeezed the chart")
        assertEquals(chart().size.height.toFloat(), chart().boundsInRoot.height, "the chart is not all in view")
        assertEquals(views, scrollEnd(), "June changed how many views there are")
    }

    private fun figureHeight(amount: String): Int =
        composeTestRule
            .onNode(hasContentDescription(amount))
            .fetchSemanticsNode()
            .size.height

    private fun settle() = composeTestRule.mainClock.advanceTimeBy(SETTLE_MILLIS)

    private fun openSheet() {
        composeTestRule.runOnIdle { page = YearReviewPageKind.FACTS.ordinal }
        settle()
        composeTestRule.onNodeWithContentDescription("About this height").performClick()
        settle()
        assertTrue(explaining.value, "the open sheet covers nothing")
    }

    private fun assertAwake(how: String) {
        // Lets a write made outside the test's own gestures reach the composition.
        composeTestRule.waitForIdle()
        settle()
        assertFalse(explaining.value, "still covered after the sheet was $how")
        assertTrue(sceneMoves(), "the scene stands still after the sheet was $how")
    }

    private fun sceneMoves(): Boolean {
        val before = picture()
        composeTestRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        return !picture().sameAs(before)
    }

    private fun picture(): Bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()

    private fun chart() =
        composeTestRule
            .onAllNodes(hasContentDescription("Spending by month", substring = true))
            .fetchSemanticsNodes()
            .single { it.layoutInfo.isPlaced }

    private fun tapMonth(month: Int) {
        val bounds = chart().boundsInRoot
        val cell = (bounds.width - SIDE_INSET * 2) / MONTHS
        composeTestRule.onRoot().performTouchInput {
            down(bounds.bottomLeft.copy(x = bounds.left + SIDE_INSET + cell * (month + 0.5f), y = bounds.bottom - BARS_UP))
            advanceEventTime(HOLD_MILLIS)
            up()
        }
        composeTestRule.waitForIdle()
    }

    private fun assertChartInView(chosen: String) {
        val node = chart()
        assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, "the chart is not all in view")
        val name = chosen.substringBefore(':')
        assertTrue(node.config[SemanticsProperties.StateDescription].startsWith(name), "$name is not chosen")
        composeTestRule.onNode(hasText(chosen)).assertExists()
    }

    private fun scrollEnd(): Float =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes()
            .sumOf { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue().toDouble() }
            .toFloat()

    @Composable
    private fun Story(
        scale: Float,
        reduceMotion: Boolean,
    ) {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                val actions = YearReviewStoryActions(page, {}, {}, {}, {})
                YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
            }
        }
    }

    private companion object {
        const val CUE = "Show more"
        const val HABIT = "65 purchases, more than any other day"
        const val MOST_VIEWS = 4
        const val MONTHS = 12
        const val SEVEN_FIGURES = 123_456_789L
        const val MAY = 4
        const val JUNE = 5
        const val SETTLE_MILLIS = 2_000L
        const val HOLD_MILLIS = 700L
        const val SIDE_INSET = 16f
        const val BARS_UP = 30f
    }
}
