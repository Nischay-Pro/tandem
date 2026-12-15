package app.tandemforactual.ui.design.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.tandemforactual.ui.core.NOTICE_COUNTDOWN_TAG
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoticeCountdownTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var timeouts = 0
    private var paused by mutableStateOf(false)
    private lateinit var countdown: NoticeCountdown

    private fun showCountdown(
        timeoutMillis: Long,
        reduceMotion: Boolean,
    ) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = reduceMotion) {
                countdown = rememberNoticeCountdown(timeoutMillis, paused) { timeouts++ }
                NoticeCountdownBar(countdown)
            }
        }
    }

    @Test
    fun theBarEmptiesAndTheNoticeTimesOutOnTime() {
        showCountdown(timeoutMillis = 3_000, reduceMotion = false)
        composeTestRule.onNodeWithTag(NOTICE_COUNTDOWN_TAG).assertExists()

        composeTestRule.mainClock.advanceTimeBy(1_500)
        assertTrue(countdown.remainingFraction in 0.4f..0.6f, "${countdown.remainingFraction}")
        assertEquals(0, timeouts)

        composeTestRule.mainClock.advanceTimeBy(1_400)
        assertEquals(0, timeouts)

        composeTestRule.mainClock.advanceTimeBy(200)
        assertEquals(1, timeouts)
        assertEquals(0f, countdown.remainingFraction)
    }

    @Test
    fun pausingHoldsTheTimeAndResumingCarriesOn() {
        showCountdown(timeoutMillis = 2_500, reduceMotion = false)
        composeTestRule.mainClock.advanceTimeBy(1_000)
        paused = true
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(10_000)
        val held = countdown.remainingFraction
        assertEquals(0, timeouts)
        assertTrue(held in 0.4f..0.7f, "$held")

        paused = false
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(1_000)
        assertEquals(0, timeouts)
        composeTestRule.mainClock.advanceTimeBy(1_000)
        assertEquals(1, timeouts)
    }

    @Test
    fun reducedMotionStepsTheBarButStillTimesOutOnTime() {
        showCountdown(timeoutMillis = 3_000, reduceMotion = true)

        composeTestRule.mainClock.advanceTimeBy(800)
        assertEquals(0.75f, countdown.remainingFraction)

        composeTestRule.mainClock.advanceTimeBy(1_500)
        assertEquals(0.25f, countdown.remainingFraction)
        assertEquals(0, timeouts)

        composeTestRule.mainClock.advanceTimeBy(800)
        assertEquals(1, timeouts)
    }

    @Test
    fun anUntimedNoticeShowsAFullStillBarAndNeverTimesOut() {
        showCountdown(timeoutMillis = Long.MAX_VALUE, reduceMotion = false)

        composeTestRule.mainClock.advanceTimeBy(60_000)

        assertTrue(countdown.untimed)
        assertEquals(1f, countdown.remainingFraction)
        assertEquals(0L, countdown.elapsedMillis)
        assertEquals(0, timeouts)
    }

    @Test
    fun aNoticeWithNoTimeHasNothingLeft() {
        assertEquals(0f, NoticeCountdown(0).remainingFraction)
    }
}
