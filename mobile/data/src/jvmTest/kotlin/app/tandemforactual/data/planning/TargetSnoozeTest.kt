package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class TargetSnoozeTest {
    private val groceries = TargetSnooze("groceries", "2026-12")

    private fun body(
        categoryId: String,
        month: String,
    ) = JsonObject(mapOf("categoryId" to JsonPrimitive(categoryId), "month" to JsonPrimitive(month)))

    @Test
    fun roundTripsAndIgnoresRecordsWithoutACategoryOrMonth() {
        assertEquals("snooze:groceries", groceries.id)
        assertEquals("groceries", TargetSnooze.categoryOf(groceries.id))
        assertEquals(groceries, TargetSnooze.fromJson(groceries.toJson()))
        assertNull(TargetSnooze.fromJson(JsonObject(emptyMap())))
        assertNull(TargetSnooze.fromJson(body(" ", "2026-12")))
        assertNull(TargetSnooze.fromJson(JsonObject(mapOf("categoryId" to JsonPrimitive("groceries")))))
        assertNull(TargetSnooze.fromJson(body("groceries", "2026-13")))
        assertNull(TargetSnooze.fromJson(body("groceries", "December")))
    }

    @Test
    fun aSnoozeCountsOnlyInItsOwnMonth() {
        val snoozes = listOf(groceries, TargetSnooze("rent", "2026-11"), TargetSnooze("fuel", "2026-12"))
        assertEquals(setOf("groceries", "fuel"), TargetSnooze.snoozedIn(snoozes, "2026-12"))
        assertEquals(setOf("rent"), TargetSnooze.snoozedIn(snoozes, "2026-11"))
        assertEquals(emptySet(), TargetSnooze.snoozedIn(snoozes, "2027-01"))
    }

    @Test
    fun snoozingAgainReplacesTheMonthAndUnsnoozingRemovesIt() =
        devices(1) { _, (phone) ->
            phone.store.save(groceries)
            phone.store.save(TargetSnooze("rent", "2026-11"))
            phone.store.save(TargetSnooze("rent", "2026-12"))
            assertEquals(
                setOf(groceries, TargetSnooze("rent", "2026-12")),
                phone.store
                    .targetSnoozes()
                    .first()
                    .toSet(),
            )

            phone.store.deleteTargetSnooze("groceries")
            assertEquals(listOf(TargetSnooze("rent", "2026-12")), phone.store.targetSnoozes().first())
        }

    @Test
    fun aSnoozeAndItsRemovalSyncToAnotherDevice() =
        devices(2) { _, (phone, tablet) ->
            phone.store.save(groceries)
            phone.sync()
            tablet.sync()
            assertEquals(listOf(groceries), tablet.store.targetSnoozes().first())

            tablet.time = 5_000
            tablet.store.deleteTargetSnooze("groceries")
            tablet.sync()
            phone.sync()
            assertEquals(emptyList(), phone.store.targetSnoozes().first())
        }
}
