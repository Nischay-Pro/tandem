package app.tandemforactual.data.store

import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** The device's own day is the one Actual posts on, whichever side of UTC the device is. */
class DeviceTodayTest {
    @Test
    fun theDayFollowsTheDevicesTimeZoneEastAndWestOfUtc() {
        val saved = TimeZone.getDefault()
        try {
            for (zone in listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "UTC")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                assertEquals(LocalDate.now(ZoneId.of(zone)).toString(), deviceTodayIsoDate())
            }
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
