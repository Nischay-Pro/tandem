@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.hiddenPurchases
import app.tandemforactual.data.planning.isYearReviewOff
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.settings.YearReviewToggle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A choice made about the review is saved even when its page is left before the save could start. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h923dp-mdpi")
class YearReviewChoicesOutliveTheirPageTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val release = CountDownLatch(1)

    @Volatile
    private var holding = false

    @Volatile
    private var held = false

    // Every write reads the clock inside the planning lock, so holding one there keeps every later write waiting.
    private val session by lazy {
        val clock = {
            if (holding && Looper.myLooper() != Looper.getMainLooper()) {
                holding = false
                held = true
                release.await(LIMIT, TimeUnit.MILLISECONDS)
            }
            1_000L
        }
        databases.track(TandemMobileSession(TandemApiClient(), database, clock))
    }
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var here by mutableStateOf(true)
    private var wentBack = 0
    private val navigation =
        AppNavigation(
            open = {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = { wentBack++ },
            backToList = {},
        )

    @Before
    fun observe(): Unit =
        runBlocking {
            database.useReaderConnection { }
            with(session.planning) { observing.observe(BUDGET) }
            withTimeout(LIMIT) { while (!session.planning.yearReviewLoaded(BUDGET)) delay(10) }
        }

    @After
    fun stopSessionWork() =
        runBlocking {
            release.countDown()
            session.stopWork()
        }

    @Test
    fun aPurchaseHiddenJustBeforeLeavingStaysHidden() {
        showReview()
        holdThePlanningLock()

        composeTestRule.onNodeWithContentDescription("Hide Auto Repair Shop, \$1,284.00").performScrollTo().performClick()
        leaveAndRelease()

        awaitStored { "repair" in hiddenPurchases().first() }
    }

    @Test
    fun turningOffJustBeforeLeavingIsKeptAndMovesNoOtherPage() {
        showReview()
        holdThePlanningLock()

        composeTestRule.onNodeWithContentDescription("Year in review options").performClick()
        composeTestRule.onNodeWithText("Turn off Year in review").performClick()
        composeTestRule.onNodeWithText("Turn off").performClick()
        leaveAndRelease()

        awaitStored { isYearReviewOff() }
        composeTestRule.waitForIdle()
        assertEquals(0, wentBack)
    }

    @Test
    fun theSettingsSwitchFlippedJustBeforeLeavingIsKept() {
        show { YearReviewToggle(state, session) }
        holdThePlanningLock()

        composeTestRule.onNode(isToggleable() and hasText("Year in review")).performClick()
        leaveAndRelease()

        awaitStored { isYearReviewOff() }
    }

    private fun showReview() =
        show {
            YearReviewSwitchable(state, navigation, session) {
                val actions = YearReviewStoryActions(YearReviewPageKind.MOMENTS.ordinal, {}, {}, {}, {})
                val report = yearReviewLayoutReport().copy(largestPurchases = listOf(PURCHASE))
                YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
            }
        }

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (here) content()
            }
        }
    }

    private fun holdThePlanningLock() {
        holding = true
        session.sessionScope.launch { session.planning.hidePurchase(BUDGET, "another") }
        composeTestRule.waitUntil(LIMIT) { held }
    }

    private fun leaveAndRelease() {
        composeTestRule.waitForIdle()
        here = false
        composeTestRule.waitForIdle()
        release.countDown()
    }

    private fun awaitStored(stored: suspend app.tandemforactual.data.planning.PlanningStore.() -> Boolean) {
        val store = runBlocking { checkNotNull(session.planning.planningStore(BUDGET)) }
        composeTestRule.waitUntil(LIMIT) { runBlocking { store.stored() } }
    }

    private companion object {
        const val BUDGET = "budget"
        const val LIMIT = 5_000L
        val PURCHASE =
            YearReviewPurchase("Auto Repair Shop", "Car maintenance", "2026-06-14", 128_400, false, false, "repair", true)
    }
}
