package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.resetQuickActionEvents
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BillTargetTest {
    @BeforeTest
    @AfterTest
    fun reset() = resetQuickActionEvents()

    @Test
    fun aBillLinkOpensUpcomingBillsWithThatSchedule() {
        val state = AppState()
        QuickActionEvents.openLink("app.tandemforactual://open/bill?id=internet@2026-12-12")
        QuickActionEvents.consumeDestination()
        assertEquals(AppRoute.SCHEDULES, billTarget(state))
        assertEquals("internet", state.pendingScheduleToOpenId)
    }

    @Test
    fun aBillLinkWithoutAnIdStillOpensUpcomingBills() {
        val state = AppState()
        assertEquals(AppRoute.SCHEDULES, billTarget(state))
        assertEquals(null, state.pendingScheduleToOpenId)
    }
}
