package app.tandemforactual.ui.app.shell

import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.state.MainCloudStatus
import kotlin.time.DurationUnit
import kotlin.time.TestTimeSource
import kotlin.time.TimeSource
import kotlin.time.toDuration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettledCloudStatusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var status by mutableStateOf(MainCloudStatus.SYNCED)

    private fun show(clock: TimeSource = TimeSource.Monotonic) {
        composeTestRule.setContent { Text(rememberSettledCloudStatus(status, clock = clock).name) }
    }

    /** Writes the state as the app does, tells the composition, and runs the frames that show it and start its effects. */
    private fun become(next: MainCloudStatus) {
        composeTestRule.runOnIdle {
            status = next
            Snapshot.sendApplyNotifications()
        }
        repeat(2) {
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
        }
    }

    private fun TestTimeSource.pass(millis: Long) {
        this += millis.toDuration(DurationUnit.MILLISECONDS)
        composeTestRule.mainClock.advanceTimeBy(millis)
    }

    private fun assertShows(expected: MainCloudStatus) = composeTestRule.onNodeWithText(expected.name).assertExists()

    @Test
    fun aShortFailedStateInsideASyncNeverShowsAsTrouble() {
        show()
        composeTestRule.mainClock.autoAdvance = false

        become(MainCloudStatus.ERROR)
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS - 500)
        assertShows(MainCloudStatus.SYNCED)

        become(MainCloudStatus.SYNCING)
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS)
        assertShows(MainCloudStatus.SYNCING)

        become(MainCloudStatus.SYNCED)
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS)
        assertShows(MainCloudStatus.SYNCED)
    }

    @Test
    fun troubleThatLastsShowsOnceItHasSettledAndLeavesAtOnce() {
        show()
        composeTestRule.mainClock.autoAdvance = false

        become(MainCloudStatus.ERROR)
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS + 100)
        assertShows(MainCloudStatus.ERROR)

        become(MainCloudStatus.SYNCED)
        composeTestRule.mainClock.advanceTimeBy(100)
        assertShows(MainCloudStatus.SYNCED)
    }

    @Test
    fun aFirstReadWithNoSyncResultYetReadsAsSyncingNotAsTrouble() {
        status = MainCloudStatus.ERROR
        show()
        composeTestRule.mainClock.autoAdvance = false

        assertShows(MainCloudStatus.SYNCING)
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS + 100)
        assertShows(MainCloudStatus.ERROR)
    }

    @Test
    fun aSyncThatKeepsFailingShowsTroubleOnceTheFirstFailureHasLastedLongEnough() {
        val clock = TestTimeSource()
        show(clock)
        composeTestRule.mainClock.autoAdvance = false

        become(MainCloudStatus.ERROR)
        clock.pass(800)
        become(MainCloudStatus.SYNCING)
        clock.pass(600)
        assertShows(MainCloudStatus.SYNCING)
        become(MainCloudStatus.ERROR)
        clock.pass(500)
        assertShows(MainCloudStatus.SYNCING)
        clock.pass(200)
        assertShows(MainCloudStatus.ERROR)
    }

    @Test
    fun aSuccessInBetweenStartsTheCountingOverSoOneFailureAfterItDoesNotShow() {
        val clock = TestTimeSource()
        show(clock)
        composeTestRule.mainClock.autoAdvance = false

        become(MainCloudStatus.ERROR)
        clock.pass(1_500)
        become(MainCloudStatus.SYNCED)
        clock.pass(100)
        become(MainCloudStatus.ERROR)
        clock.pass(1_500)
        assertShows(MainCloudStatus.SYNCED)
        clock.pass(600)
        assertShows(MainCloudStatus.ERROR)
    }
}
