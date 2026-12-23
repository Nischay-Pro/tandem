package app.tandemforactual.ui.feature.auth

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.UnlockWait
import app.tandemforactual.ui.core.state.restoredUnlockWait
import app.tandemforactual.ui.core.state.unlockWaitMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnlockWaitTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var elapsed = 100_000L
    private var shownSeconds = -1L

    @Test
    fun wrongPasswordsWaitLongerAfterEachBlockOfFive() {
        assertEquals(0L, unlockWaitMillis(4))
        assertEquals(30_000L, unlockWaitMillis(5))
        assertEquals(0L, unlockWaitMillis(6))
        assertEquals(120_000L, unlockWaitMillis(10))
        assertEquals(600_000L, unlockWaitMillis(15))
        assertEquals(1_800_000L, unlockWaitMillis(40))
    }

    @Test
    fun onlyTimeSinceTheDeviceStartedEndsTheWait() {
        val wait = UnlockWait(millis = 30_000L, startedAt = 100_000L)
        assertEquals(30_000L, wait.left(100_000L))
        assertEquals(1L, wait.left(129_999L))
        assertEquals(0L, wait.left(130_000L))
    }

    @Test
    fun aDeviceRestartStartsTheWholeWaitAgain() {
        val wait = UnlockWait(millis = 30_000L, startedAt = 100_000L)
        assertEquals(30_000L, wait.left(5_000L))

        val again = wait.afterRestart(5_000L)

        assertEquals(20_000L, again.left(15_000L))
        assertEquals(again, again.afterRestart(15_000L))
    }

    @Test
    fun theWaitSurvivesAnAppRestart() {
        val original =
            AppState().apply {
                unlockFailureCount = 5
                unlockWait = UnlockWait(millis = 30_000L, startedAt = 90_000L)
            }
        val restored = AppState().apply { restorePersistentSettings(original.persistentSettings()) }
        assertEquals(5, restored.unlockFailureCount)
        assertEquals(original.unlockWait, restored.unlockWait)
    }

    @Test
    fun aWaitStartedByAnEarlierVersionGoesOnAndNeverGetsLonger() {
        assertEquals(20_000L, takenOver(retryAt = 1_020_000L)?.left(elapsed))
        assertEquals(30_000L, takenOver(retryAt = 900_000_000L)?.left(elapsed), "the date was set back since")
        assertEquals(0L, takenOver(retryAt = 900_000L)?.left(elapsed))
        assertNull(takenOver(retryAt = 0L))
        val both = mapOf("unlockRetryAtEpochMillis" to "1020000", "unlockWait" to "0:0")
        assertEquals(UnlockWait(), restoredUnlockWait(both, 5, { 1_000_000L }) { elapsed })
    }

    private fun takenOver(retryAt: Long) =
        restoredUnlockWait(mapOf("unlockRetryAtEpochMillis" to retryAt.toString()), failures = 5, { 1_000_000L }) { elapsed }

    @Test
    fun theCountdownFollowsTheSameClockAndDropsAWaitThatIsOver() {
        val state = AppState().apply { unlockWait = UnlockWait(millis = 30_000L, startedAt = 500_000L) }
        composeTestRule.setContent { shownSeconds = rememberUnlockWaitSeconds(state) { elapsed } }
        composeTestRule.runOnIdle {
            assertEquals(30L, shownSeconds)
            assertEquals(100_000L, state.unlockWait.startedAt, "the device restarted, so the wait starts again")
            elapsed += 10_000L
        }
        composeTestRule.mainClock.advanceTimeBy(1_100L)
        composeTestRule.runOnIdle {
            assertEquals(20L, shownSeconds)
            elapsed += 20_000L
        }
        composeTestRule.mainClock.advanceTimeBy(1_100L)
        composeTestRule.runOnIdle {
            assertEquals(0L, shownSeconds)
            assertEquals(UnlockWait(), state.unlockWait)
        }
    }
}
