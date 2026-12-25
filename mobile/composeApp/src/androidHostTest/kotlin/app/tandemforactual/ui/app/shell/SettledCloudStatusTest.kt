package app.tandemforactual.ui.app.shell

import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.state.MainCloudStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettledCloudStatusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var status by mutableStateOf(MainCloudStatus.SYNCED)

    private fun show() {
        composeTestRule.setContent { Text(rememberSettledCloudStatus(status).name) }
    }

    private fun assertShows(expected: MainCloudStatus) = composeTestRule.onNodeWithText(expected.name).assertExists()

    @Test
    fun aShortFailedStateInsideASyncNeverShowsAsTrouble() {
        show()
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.runOnIdle { status = MainCloudStatus.ERROR }
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS - 500)
        assertShows(MainCloudStatus.SYNCED)

        composeTestRule.runOnIdle { status = MainCloudStatus.SYNCING }
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS)
        assertShows(MainCloudStatus.SYNCING)

        composeTestRule.runOnIdle { status = MainCloudStatus.SYNCED }
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS)
        assertShows(MainCloudStatus.SYNCED)
    }

    @Test
    fun troubleThatLastsShowsOnceItHasSettledAndLeavesAtOnce() {
        show()
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.runOnIdle { status = MainCloudStatus.ERROR }
        composeTestRule.mainClock.advanceTimeBy(CLOUD_TROUBLE_SETTLE_MILLIS + 100)
        assertShows(MainCloudStatus.ERROR)

        composeTestRule.runOnIdle { status = MainCloudStatus.SYNCED }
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
}
