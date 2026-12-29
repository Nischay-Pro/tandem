package app.tandemforactual.ui.app

import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.ui.app.shell.quickDestinationRoute
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AlertTargetsTest {
    @BeforeTest
    @AfterTest
    fun reset() = resetQuickActionEvents()

    private val expected =
        mapOf(
            AlertKind.SYNC_FAILURE to AppRoute.SYNC_CENTER,
            AlertKind.NEEDS_REVIEW to AppRoute.SYNC_CENTER,
            AlertKind.REJECTED_EDIT to AppRoute.SYNC_CENTER,
            AlertKind.OVERSPENDING to AppRoute.BUDGET,
            AlertKind.BANK_SYNC_FAILURE to AppRoute.BANK_CONNECTIONS,
            AlertKind.UPCOMING_BILLS to AppRoute.SCHEDULES,
            AlertKind.CARD_DUE to AppRoute.ACCOUNTS,
            AlertKind.LARGE_TRANSACTION to AppRoute.ACTIVITY,
            AlertKind.UNCATEGORIZED to AppRoute.REVIEW_TRANSACTIONS,
            AlertKind.PRICE_RISE to AppRoute.SUBSCRIPTIONS,
            AlertKind.OTHER_DEVICE_CHANGES to AppRoute.CHANGE_HISTORY,
            AlertKind.RECEIPT_PHOTOS to AppRoute.RECEIPT_PHOTOS,
            AlertKind.YEAR_REVIEW to AppRoute.YEAR_REVIEW,
        )

    @Test
    fun everyAlertKindOpensItsOwnScreenNeverHome() {
        assertEquals(AlertKind.entries.toSet(), expected.keys)
        AlertKind.entries.forEach { kind ->
            assertTrue(QuickActionEvents.openLink(kind.target.link), kind.name)
            val action = QuickActionEvents.consumeDestination()
            assertEquals(kind.target, action, kind.name)
            val route = quickDestinationRoute(action, AppState())
            assertEquals(expected.getValue(kind), route, kind.name)
            assertNotEquals(AppRoute.HOME, route, kind.name)
        }
    }

    @Test
    fun aBillAlertOpensSchedulesWithoutPickingOneBill() {
        QuickActionEvents.openLink(AlertKind.UPCOMING_BILLS.target.link)

        assertEquals(AppRoute.SCHEDULES, quickDestinationRoute(QuickActionEvents.consumeDestination(), AppState()))
        assertEquals(null, QuickActionEvents.consumeBillScheduleId())
    }
}
