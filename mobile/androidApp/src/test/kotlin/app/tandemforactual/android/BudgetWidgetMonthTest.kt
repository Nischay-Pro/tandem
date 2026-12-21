package app.tandemforactual.android

import android.content.Intent
import app.tandemforactual.data.planning.MonthStart
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetWidgetMonthTest {
    private val zone = ZoneId.of("America/New_York")
    private val calendar = MonthStart(1, previousWorkingDay = false)

    @Test
    fun nextRefreshIsLocalMidnightOnTheFirstOfNextMonth() {
        val now = ZonedDateTime.of(2026, 11, 30, 23, 59, 0, 0, zone)

        assertEquals(ZonedDateTime.of(2026, 12, 1, 0, 0, 0, 0, zone), TandemWidgets.nextMonthStart(now, calendar))
    }

    @Test
    fun theFirstOfTheMonthWaitsForTheFollowingMonth() {
        val now = ZonedDateTime.of(2026, 12, 1, 0, 0, 0, 0, zone)

        assertEquals(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone), TandemWidgets.nextMonthStart(now, calendar))
    }

    @Test
    fun aPaydayMonthRefreshesOnItsStartDayAndOnTheFirst() {
        val payday = MonthStart(25, previousWorkingDay = false)
        val before = ZonedDateTime.of(2026, 12, 10, 9, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 25, 0, 0, 0, 0, zone), TandemWidgets.nextMonthStart(before, payday))
        val after = ZonedDateTime.of(2026, 12, 25, 0, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, zone), TandemWidgets.nextMonthStart(after, payday))
    }

    @Test
    fun monthTimeTimezoneRebootAndUpdateRefreshTheWidget() {
        listOf(
            "app.tandemforactual.android.WIDGET_MONTH_CHANGED",
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        ).forEach {
            assertTrue(it, TandemWidgets.refreshesOnAction(it))
        }
        assertFalse(TandemWidgets.refreshesOnAction(null))
        assertFalse(TandemWidgets.refreshesOnAction(Intent.ACTION_DATE_CHANGED))
        assertFalse(TandemWidgets.refreshesOnAction("android.appwidget.action.APPWIDGET_UPDATE"))
    }

    @Test
    fun spendingAndBillsWidgetsKeepTheMonthAlarm() {
        assertTrue(MonthlySpendingWidget::class.java in TandemWidgets.monthlyProviders)
        assertTrue(UpcomingBillsWidget::class.java in TandemWidgets.monthlyProviders)
        assertTrue(BudgetWidget::class.java in TandemWidgets.monthlyProviders)
        assertFalse(NetWorthWidget::class.java in TandemWidgets.monthlyProviders)
    }
}
