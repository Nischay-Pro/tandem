package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewReadsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun newDataReplacesTheReadWithoutLoadingAgainAndAFailedReReadKeepsIt() {
        var version by mutableIntStateOf(1)
        val seen = mutableListOf<String>()
        val failures = AtomicInteger()
        composeTestRule.setContent {
            val (read, _) =
                rememberKeptRead(version, "2026") {
                    if (version == FAILING) {
                        failures.incrementAndGet()
                        error("unreadable")
                    }
                    "read $version"
                }
            val shown = describe(read.value)
            seen += shown
            Text(shown)
        }
        waitFor("read 1")
        version = 2
        waitFor("read 2")
        version = FAILING
        waitWhileIdle { failures.get() == 1 }
        // The failure is counted just before it lands on the main thread.
        Thread.sleep(SETTLE_MILLIS)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("read 2").assertExists()
        version = 4
        waitFor("read 4")
        assertEquals(listOf("loading", "read 1", "read 2", "read 4"), seen.distinct())
    }

    @Test
    fun aFirstReadThatFailsIsAnErrorThatCanBeRetried() {
        var fails = true
        var retry: () -> Unit = {}
        composeTestRule.setContent {
            val (read, again) =
                rememberKeptRead(1, "2026") {
                    check(!fails) { "unreadable" }
                    "read"
                }
            retry = again
            Text(describe(read.value))
        }
        waitFor("failed")
        fails = false
        composeTestRule.runOnIdle { retry() }
        waitFor("read")
    }

    @Test
    fun figuresWaitForTheReads() {
        val gate = CompletableDeferred<YearReviewReads>()
        val load = loadWith { gate.await() }

        Thread.sleep(SETTLE_MILLIS)
        composeTestRule.waitForIdle()
        assertTrue(load().report is LoadState.Loading)

        gate.complete(YearReviewReads(emptySet(), emptyMap()))
        waitWhileIdle { load().report is LoadState.Ready }
    }

    @Test
    fun aFailedReadIsTheFiguresErrorAndCanBeRetried() {
        val fails = AtomicBoolean(true)
        val load =
            loadWith {
                if (fails.get()) throw IOException("unreadable")
                YearReviewReads(emptySet(), emptyMap())
            }

        waitWhileIdle { load().report is LoadState.Error }
        assertTrue((load().report as LoadState.Error).cause is IOException)
        fails.set(false)
        composeTestRule.runOnIdle { load().retry() }
        waitWhileIdle { load().report is LoadState.Ready }
    }

    private fun loadWith(reader: suspend () -> YearReviewReads): () -> YearReviewLoad {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val counting =
            AppCounting(
                CountingBook(emptyMap(), emptyMap(), emptyList()),
                CountingCurrency("USD", emptyList()),
                CountingOptions(),
                MonthStart(1, previousWorkingDay = false),
            )
        val fallbacks = RecordNameFallbacks("None", "Deleted", "None", "Deleted", "None", "Deleted")
        val names = RecordNames(emptyMap(), emptyMap(), emptyMap(), fallbacks)
        lateinit var latest: YearReviewLoad
        composeTestRule.setContent {
            latest = rememberYearReviewLoad("budget", session, counting, names, emptySet(), "2026-12-28", 2026, reader)
        }
        return { latest }
    }

    @Test
    fun aLongAmountStaysOnOneLineOnANarrowPhoneWithTheLargestText() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE) {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                    Box(Modifier.width(NARROW_PAGE)) { YearReviewFigure(AMOUNT) }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithText(AMOUNT).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        assertEquals(1, layouts.single().lineCount)
    }

    @Test
    fun theFittedSizeIsMeasuredAgainWhenTextDoesNotGrowInProportion() {
        // As large system text does: small sizes are scaled up more than large ones.
        fun width(size: Float) = (AMOUNT.length * (size + 30f)).toInt()

        val size = yearReviewFitSize(96f, 624, ::width)

        assertEquals(true, width(size) <= 624)
    }

    /** A condition that asks no node has to let the composition run itself. */
    private fun waitWhileIdle(condition: () -> Boolean) =
        composeTestRule.waitUntil(TIMEOUT_MILLIS) {
            composeTestRule.waitForIdle()
            condition()
        }

    private fun describe(state: LoadState<String>): String =
        when (state) {
            is LoadState.Ready -> state.value
            is LoadState.Error -> "failed"
            else -> "loading"
        }

    private fun waitFor(text: String) =
        composeTestRule.waitUntil(TIMEOUT_MILLIS) { composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private companion object {
        const val FAILING = 3
        const val SETTLE_MILLIS = 300L
        const val TIMEOUT_MILLIS = 10_000L
        const val AMOUNT = "1,234,567.89"
        val NARROW_PAGE = 312.dp
    }
}
