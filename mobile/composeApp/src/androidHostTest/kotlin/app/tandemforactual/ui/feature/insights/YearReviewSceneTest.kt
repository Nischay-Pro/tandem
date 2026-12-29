@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The landscape as the pages turn and the window changes. Sizes are in dp, one to a px. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewSceneTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = "budget" }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
    private val drawn = mutableMapOf<String, Rect>()

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    @Config(qualifiers = "w361dp-h399dp-mdpi")
    fun hillsGlideThroughEveryPageTurnOnACover() = assertHillsGlide()

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi")
    fun hillsGlideThroughEveryPageTurnOnAPhone() = assertHillsGlide()

    @Test
    @Config(qualifiers = "w700dp-h700dp-mdpi")
    fun aWideCoversWordsAreForgottenWhenTheWindowTurnsUpright() {
        var size by mutableStateOf(DpSize(640.dp, 360.dp))
        composeTestRule.setContent { Story(1f, true, 0, Modifier.requiredSize(size)) }
        capture()
        assertNotEquals(0f, drawn.getValue("words").width, "the wide cover has words beside the scene")

        composeTestRule.runOnIdle { size = DpSize(360.dp, 640.dp) }
        capture()

        assertEquals(0f, drawn.getValue("words").width)
    }

    @Test
    @Config(qualifiers = "w700dp-h700dp-mdpi")
    fun theYearShrinksWhenTheWindowBecomesACover() {
        var size by mutableStateOf(DpSize(360.dp, 640.dp))
        composeTestRule.setContent { Story(1f, true, 0, Modifier.requiredSize(size)) }
        val tall = yearHeight()

        composeTestRule.runOnIdle { size = DpSize(361.dp, 399.dp) }

        assertTrue(yearHeight() < tall / 2, "the year kept its size: ${yearHeight()} of $tall")
    }

    private fun yearHeight(): Int {
        composeTestRule.waitForIdle()
        return composeTestRule
            .onAllNodes(hasText("$LAYOUT_YEAR"), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .maxOf { it.size.height }
    }

    private fun capture() {
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureToImage()
    }

    @Composable
    private fun Story(
        scale: Float,
        reduceMotion: Boolean,
        page: Int,
        modifier: Modifier = Modifier,
        onPage: (Int) -> Unit = {},
    ) {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalYearReviewDrawn provides { what, box -> drawn[what] = box },
            ) {
                Box(modifier) {
                    val actions = YearReviewStoryActions(page, onPage, {}, {}, {})
                    YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, yearReviewLayoutReport(), actions)
                }
            }
        }
    }

    /** Drags from every page to each of its neighbours a fiftieth at a time, at twice the text size. */
    private fun assertHillsGlide() {
        var start by mutableIntStateOf(0)
        var run by mutableIntStateOf(0)
        var settled = 0
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            key(run) { Story(2f, false, start, onPage = { settled = it }) }
        }
        val jumps = mutableListOf<String>()
        val pages = YearReviewPageKind.entries.size
        val turns = (0 until pages - 1).flatMap { listOf(it to 1, it + 1 to -1) }
        turns.forEach { (from, step) ->
            start = from
            run++
            composeTestRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
            var last = heights()
            composeTestRule.onRoot().performTouchInput { down(Offset(width * if (step > 0) 0.9f else 0.1f, height * DRAG_AT)) }
            repeat(STEPS) { index ->
                composeTestRule.onRoot().performTouchInput { moveBy(Offset(-step * width * STEP, 0f)) }
                composeTestRule.mainClock.advanceTimeByFrame()
                last = compare(last, jumps, "step $index from page $from to ${from + step}")
            }
            composeTestRule.onRoot().performTouchInput { up() }
            repeat(SETTLING_FRAMES) { index ->
                composeTestRule.mainClock.advanceTimeByFrame()
                last = compare(last, jumps, "frame $index after page $from was let go")
            }
            composeTestRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
            compare(last, jumps, "rest after page $from")
            assertEquals(from + step, settled, "the drag did not turn page $from")
        }

        assertTrue(jumps.isEmpty(), jumps.joinToString("\n"))
    }

    /** The heights now, each held against [last] and written to [jumps] where it jumped. */
    private fun compare(
        last: Map<String, Float>,
        jumps: MutableList<String>,
        moment: String,
    ): Map<String, Float> {
        val now = heights()
        now.forEach { (what, height) ->
            val moved = abs(height - last.getValue(what))
            if (moved > MOST_PER_STEP) jumps += "$what moved $moved at $moment"
        }
        return now
    }

    private fun heights(): Map<String, Float> {
        composeTestRule.onRoot().captureToImage()
        return HILLS.associateWith { drawn.getValue(it).top }
    }

    private companion object {
        val HILLS = listOf("far hill", "middle hill")
        const val SETTLE_MILLIS = 2_000L
        const val SETTLING_FRAMES = 40
        const val STEPS = 48
        const val STEP = 0.02f
        const val DRAG_AT = 0.4f
        const val MOST_PER_STEP = 24f
    }
}
