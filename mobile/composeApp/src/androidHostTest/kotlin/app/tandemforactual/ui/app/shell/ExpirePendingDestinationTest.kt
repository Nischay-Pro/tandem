package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.app.QuickAction
import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.resetQuickActionEvents
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExpirePendingDestinationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val locked = mutableStateOf(false)
    private val pending = mutableStateOf<QuickAction?>(QuickAction.SYNC_CENTER)

    @BeforeTest
    @AfterTest
    fun reset() = resetQuickActionEvents()

    private fun show() {
        QuickActionEvents.open(QuickAction.SYNC_CENTER)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { ExpirePendingDestination(pending = pending.value, locked = locked.value, expiryMillis = EXPIRY) }
        composeTestRule.mainClock.advanceTimeBy(1)
    }

    @Test
    fun aDestinationNobodyOpenedIsForgottenAfterAWhile() {
        show()

        composeTestRule.mainClock.advanceTimeBy(EXPIRY - 100)
        assertEquals(QuickAction.SYNC_CENTER, QuickActionEvents.destinationRequested.value)

        composeTestRule.mainClock.advanceTimeBy(200)
        assertNull(QuickActionEvents.destinationRequested.value)
    }

    @Test
    fun aDestinationWaitingForTheLockStaysUntilItIsOpened() {
        locked.value = true
        show()

        composeTestRule.mainClock.advanceTimeBy(EXPIRY * 5)

        assertEquals(QuickAction.SYNC_CENTER, QuickActionEvents.destinationRequested.value)
    }

    @Test
    fun theClockStartsOnlyOnceTheLockIsPassed() {
        locked.value = true
        show()
        composeTestRule.mainClock.advanceTimeBy(EXPIRY * 2)

        locked.value = false
        applyStateChanges()
        composeTestRule.mainClock.advanceTimeBy(EXPIRY - 100)
        assertEquals(QuickAction.SYNC_CENTER, QuickActionEvents.destinationRequested.value)

        composeTestRule.mainClock.advanceTimeBy(200)
        assertNull(QuickActionEvents.destinationRequested.value)
    }

    @Test
    fun aSecondDestinationGetsItsOwnFullTime() {
        show()
        composeTestRule.mainClock.advanceTimeBy(EXPIRY - 100)

        QuickActionEvents.open(QuickAction.ACTIVITY)
        pending.value = QuickAction.ACTIVITY
        applyStateChanges()
        composeTestRule.mainClock.advanceTimeBy(EXPIRY - 100)
        assertEquals(QuickAction.ACTIVITY, QuickActionEvents.destinationRequested.value)

        composeTestRule.mainClock.advanceTimeBy(200)
        assertNull(QuickActionEvents.destinationRequested.value)
    }

    /** With the clock paused, a state written by the test only reaches the composition once it is applied. */
    private fun applyStateChanges() {
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeByFrame()
    }

    private companion object {
        const val EXPIRY = 1_000L
    }
}
