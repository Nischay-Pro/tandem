package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class OtherDeviceChangesAlertTest {
    private fun change(
        millis: Long,
        node: String,
    ) = ChangeSet("$millis-$node", millis, node, emptyList())

    @Test
    fun announcesEditsFromOtherDevicesOnceEach(): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = AppPreferencesStore(database)
                val names = mapOf("partner" to "Alex’s iPhone", "blank" to " ")

                suspend fun check(vararg changes: ChangeSet) = otherDeviceChangesAlert(store, "b", "me", changes.toList(), names)

                assertNull(check())
                assertNull(check(change(10, "partner")))
                assertNull(check(change(10, "partner"), change(11, "me")))
                assertEquals(
                    LocalAlert(
                        AlertKind.OTHER_DEVICE_CHANGES,
                        "Budget changed on another device",
                        "Alex’s iPhone made a change to the budget.",
                    ),
                    check(change(12, "partner"), change(11, "me")),
                )
                assertNull(check(change(12, "partner")))
                assertEquals("Another device made 2 changes to the budget.", check(change(13, "blank"), change(14, "blank"))?.message)
                assertEquals("Another device made a change to the budget.", check(change(15, "tablet"))?.message)
                assertEquals(
                    "2 other devices made 3 changes to the budget.",
                    check(change(16, "tablet"), change(17, "partner"), change(18, "partner"))?.message,
                )
                assertNull(check(change(5, "partner")))
                assertEquals(
                    "Open Tandem to see what changed.",
                    NotificationPolicy.read(emptyMap()).forBudget(check(change(19, "partner"))!!, encrypted = true).message,
                )
            } finally {
                database.close()
            }
        }
}
