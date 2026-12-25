package app.tandemforactual.ui.feature.export

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.HELD_BACKUP_LOCKED_LIMIT_MILLIS
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeldBackupLifetimeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /** Time the phone slept: it passes for the lock, but not for a waiting coroutine. */
    private var asleep = 0L
    private val held = HeldBackup { composeTestRule.mainClock.currentTime + asleep }
    private val state = AppState()
    private var route by mutableStateOf(AppRoute.EXPORT)
    private var locked by mutableStateOf(false)
    private var shown by mutableStateOf(true)

    @Before
    fun show() {
        val session = TandemMobileSession(TandemApiClient(), null, { 100L })
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { if (shown) HeldBackupLifetime(route, locked, state, session, held) }
        frame()
    }

    /** Shows what was changed, and runs the effects that follow from it. */
    private fun frame() {
        Snapshot.sendApplyNotifications()
        repeat(2) {
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
        }
    }

    private fun picked(): File = createTempFile(suffix = ".backup").toFile().also { held.path = it.path }

    @Test
    fun leavingTheBackupScreenForgetsTheFile() {
        val file = picked()
        route = AppRoute.SETTINGS
        frame()
        assertFalse(file.exists())
    }

    @Test
    fun theAppLockTakingTheScreenAwayKeepsTheFile() {
        val file = picked()
        route = AppRoute.SETTINGS
        locked = true
        frame()
        assertTrue(file.exists())
        route = AppRoute.EXPORT
        locked = false
        frame()
        assertTrue(file.exists())
    }

    @Test
    fun aChangedBudgetOrServerForgetsTheFile() {
        val budget = picked()
        state.selectedBudgetId = "other-budget"
        frame()
        assertFalse(budget.exists())
        val server = picked()
        state.serverUrl = "https://other.example"
        frame()
        assertFalse(server.exists())
    }

    @Test
    fun tenMinutesLockedForgetsTheFileOnTheClockAndWhenThePhoneSleptThroughIt() {
        val file = picked()
        locked = true
        frame()
        composeTestRule.mainClock.advanceTimeBy(HELD_BACKUP_LOCKED_LIMIT_MILLIS - ONE_SECOND)
        frame()
        assertTrue(file.exists())
        composeTestRule.mainClock.advanceTimeBy(ONE_SECOND)
        frame()
        assertFalse(file.exists())

        locked = false
        frame()
        val slept = picked()
        locked = true
        frame()
        assertTrue(slept.exists())
        asleep += HELD_BACKUP_LOCKED_LIMIT_MILLIS
        locked = false
        frame()
        assertFalse(slept.exists())
    }

    @Test
    fun aScreenShownAgainWhileLockedStartsWithoutTheFile() {
        val file = picked()
        locked = true
        frame()
        composeTestRule.mainClock.advanceTimeBy(SIX_MINUTES)
        shown = false
        frame()
        shown = true
        frame()
        assertFalse(file.exists())
    }

    @Test
    fun aWaitThatEndsBeforeTheClockReachesTheLimitIsFollowedByAnotherCheck() {
        val file = picked()
        locked = true
        frame()
        asleep -= HALF_SECOND
        composeTestRule.mainClock.advanceTimeBy(HELD_BACKUP_LOCKED_LIMIT_MILLIS)
        frame()
        assertTrue(file.exists())
        composeTestRule.mainClock.advanceTimeBy(HALF_SECOND)
        frame()
        assertFalse(file.exists())
    }

    private companion object {
        const val SIX_MINUTES = 6L * 60 * 1000
        const val HALF_SECOND = 500L
        const val ONE_SECOND = 1_000L
    }
}
