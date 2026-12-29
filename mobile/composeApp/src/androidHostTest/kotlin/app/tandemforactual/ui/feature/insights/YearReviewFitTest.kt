package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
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
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Making a page fit leaves its text as it is, at the phone's own text size with its uneven large scaling. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewFitTest {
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
    @Config(qualifiers = "w360dp-h380dp-mdpi", fontScale = 1f)
    fun coverScreen() = assertTextUnchanged()

    @Test
    @Config(qualifiers = "w360dp-h380dp-mdpi", fontScale = 1.3f)
    fun coverScreenLargerText() = assertTextUnchanged()

    @Test
    @Config(qualifiers = "w360dp-h380dp-mdpi", fontScale = 2f)
    fun coverScreenLargestText() = assertTextUnchanged(uneven = true)

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi", fontScale = 2f)
    fun phoneLargestText() = assertTextUnchanged(uneven = true)

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi", fontScale = 1f)
    fun phone() = assertTextUnchanged()

    @Test
    @Config(qualifiers = "w411dp-h923dp-mdpi", fontScale = 1.3f)
    fun phoneLargerText() = assertTextUnchanged()

    private fun assertTextUnchanged(uneven: Boolean = false) {
        var page by mutableIntStateOf(0)
        var loose by mutableStateOf(true)
        var large = 0f
        composeTestRule.setContent {
            large = with(LocalDensity.current) { LARGE_TEXT.sp.toDp().value }
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val drawnIn = if (loose) 1f else LocalYearReviewCompactShare.current
                CompositionLocalProvider(LocalYearReviewCompactShare provides drawnIn) {
                    key(page, loose) {
                        val actions = YearReviewStoryActions(page, {}, {}, {}, {})
                        YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, yearReviewLayoutReport(), actions)
                    }
                }
            }
        }
        YearReviewPageKind.entries.indices.forEach { index ->
            val sizes =
                listOf(true, false).map { untightened ->
                    composeTestRule.runOnIdle {
                        loose = untightened
                        page = index
                    }
                    composeTestRule.waitForIdle()
                    textSizes(index)
                }
            assertEquals(sizes[0], sizes[1], "page $index: text changes when the page is drawn in")
        }
        // The phone's table for large text grows big text less than small; a plain factor would not show the fault.
        if (uneven) assertTrue(large < LARGE_TEXT * 2, "the font scaling is linear")
    }

    /** The height of each text's first line: how wide it may be, and so how it wraps, is left to the layout. */
    private fun textSizes(page: Int): Map<String, Float> =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .associate { node ->
                val text = node.config[SemanticsProperties.Text].joinToString()
                val layout = node.layout()
                if (text in HEROES) assertEquals(1, layout.lineCount, "page $page: $text is on more than one line")
                text to layout.getLineBottom(0) - layout.getLineTop(0)
            }.also { assertTrue(it.isNotEmpty()) }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.single()
    }

    private companion object {
        const val LARGE_TEXT = 100
        val HEROES = setOf("2026", "41%", "Sunday", "27.6 ft", "\$18,185.76", "\$26,334.16")
    }
}
