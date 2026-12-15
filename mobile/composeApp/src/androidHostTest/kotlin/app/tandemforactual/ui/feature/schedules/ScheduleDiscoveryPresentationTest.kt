package app.tandemforactual.ui.feature.schedules

import app.tandemforactual.data.actual.DiscoveredSchedule
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.feature.schedules.components.ScheduleDiscoveryState
import app.tandemforactual.ui.feature.schedules.components.createFields
import app.tandemforactual.ui.feature.schedules.components.isScheduledBy
import app.tandemforactual.ui.feature.schedules.components.ordinal
import app.tandemforactual.ui.feature.schedules.components.scheduleRepeatLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ScheduleDiscoveryPresentationTest {
    @Test
    fun repeatRulesReadAsSentences(): Unit =
        runBlocking {
            assertEquals("Every week", label("""{"frequency":"weekly","start":"2026-10-26"}"""))
            assertEquals("Every 2 weeks", label("""{"frequency":"weekly","interval":2,"start":"2026-10-26"}"""))
            assertEquals("Every day", label("""{"frequency":"daily","start":"2026-10-26"}"""))
            assertEquals("Every month on the 5th", label("""{"start":"2026-07-05","frequency":"monthly"}"""))
            assertEquals(
                "Every month on the last day",
                label("""{"frequency":"monthly","patterns":[{"type":"day","value":-1}],"start":"2026-07-31"}"""),
            )
            assertEquals(
                "Every month on the 1st Saturday and 3rd Saturday",
                label(
                    """{"start":"2026-10-03","frequency":"monthly",""" +
                        """"patterns":[{"type":"SA","value":1},{"type":"SA","value":3}]}""",
                ),
            )
            assertEquals(
                "Every month on the last Friday",
                label("""{"start":"2026-10-30","frequency":"monthly","patterns":[{"type":"FR","value":-1}]}"""),
            )
            assertEquals(
                "Every 3 months on the 12th and 22nd",
                label(
                    """{"frequency":"monthly","interval":3,"start":"2026-01-01",""" +
                        """"patterns":[{"type":"day","value":12},{"type":"day","value":22}]}""",
                ),
            )
            assertEquals("Every 2 months", label("""{"frequency":"monthly","interval":2}"""))
            assertEquals("Every year", label("""{"frequency":"yearly","start":"2026-01-01"}"""))
            assertEquals("Every 4 years", label("""{"frequency":"yearly","interval":4,"start":"2026-01-01"}"""))
            assertEquals("Repeats", label("[]"))
            assertTrue(label("\"2026-03-04\"").startsWith("Once on "))
            assertEquals(
                "Every month on the 2nd ",
                label("""{"frequency":"monthly","patterns":[{"type":"XX","value":2}]}"""),
            )
            assertEquals(
                listOf("1st", "2nd", "3rd", "11th", "22nd", "31st", "40"),
                listOf(1, 2, 3, 11, 22, 31, 40).map { ordinal(it).load() },
            )
        }

    private suspend fun label(dateJson: String) = scheduleRepeatLabel(dateJson).load()

    @Test
    fun aFoundPaymentBecomesTheScheduleActualWouldCreate() {
        val found = DiscoveredSchedule("card", "coffee", -340, false, """{"frequency":"weekly","start":"2026-10-26"}""", true)
        assertEquals(
            Json.parseToJsonElement(
                """{"discovered":true,"accountId":"card","payeeId":"coffee","amountOp":"isapprox","amountMinor":-340,""" +
                    """"date":{"frequency":"weekly","start":"2026-10-26"},"dateOp":"is"}""",
            ),
            found.createFields(),
        )
    }

    @Test
    fun paymentsThatAlreadyHaveAScheduleAreLeftOut() {
        val pay = LiveScheduleSummary("s", "Alex pay", "2026-12-15", "\"2026-12-15\"", "card", "Card", "employer", 1, null, "is", false)
        val weekly = """{"frequency":"weekly","start":"2026-10-26"}"""
        assertTrue(DiscoveredSchedule("card", "employer", 1, true, weekly, true).isScheduledBy(listOf(pay)))
        assertFalse(DiscoveredSchedule("savings", "employer", 1, true, weekly, true).isScheduledBy(listOf(pay)))
        assertFalse(DiscoveredSchedule("card", "landlord", 1, true, weekly, true).isScheduledBy(listOf(pay)))
    }

    @Test
    fun tryingAgainAfterAPartialFailureOnlyAddsTheOnesStillMissing(): Unit =
        runBlocking {
            val weekly = """{"frequency":"weekly","start":"2026-10-26"}"""
            val found = listOf("coffee", "gym", "rent").map { DiscoveredSchedule("card", it, -340, true, weekly, true) }
            val discovery = ScheduleDiscoveryState()
            discovery.open()
            discovery.results = found
            discovery.selected = setOf(0, 1, 2)
            val created = mutableListOf<String>()
            var gymFails = true
            val create: suspend (DiscoveredSchedule) -> Boolean = { schedule ->
                val ok = !(schedule.payeeId == "gym" && gymFails)
                if (ok) created += schedule.payeeId
                ok
            }
            discovery.addChosen(create)
            assertEquals(setOf(1), discovery.selected)
            assertEquals(setOf(0, 2), discovery.added)
            assertTrue(discovery.visible)
            gymFails = false
            discovery.addChosen(create)
            assertEquals(listOf("coffee", "rent", "gym"), created)
            assertFalse(discovery.visible)
        }
}
