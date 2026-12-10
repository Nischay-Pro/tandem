package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first

class HouseholdPlanningTest {
    @Test
    fun modelsRoundTripThroughJson() {
        val device = DeviceName("node", "Ana’s phone")
        assertEquals("device:node", device.id)
        assertEquals(device, DeviceName.fromJson(device.toJson()))
        assertEquals(DeviceName("", ""), DeviceName.fromJson(kotlinx.serialization.json.JsonObject(emptyMap())))
        val goal = SavingsGoal("g", "Gift", 100, "USD", shared = false)
        assertTrue(isPrivate(goal.toJson()))
        assertFalse(SavingsGoal.fromJson("g", goal.toJson()).shared)
        assertTrue(SavingsGoal.fromJson("g", goal.copy(shared = true).toJson()).shared)
        val debt = DebtTerms("d", "acc", shared = false)
        assertFalse(DebtTerms.fromJson("d", debt.toJson()).shared)
    }

    @Test
    fun privateRecordsStayOnThisDevice() =
        devices(2) { server, (phone, tablet) ->
            phone.store.save(SavingsGoal("secret", "Gift", 100, "USD", shared = false))
            phone.store.save(SavingsGoal("open", "Holiday", 100, "USD"))
            assertEquals(4, phone.sync().uploaded)
            assertEquals(4, server.cells.size)
            assertTrue(phone.dao.pendingMessages("b").isEmpty())
            assertEquals(2, phone.goals().size)
            tablet.sync()
            assertEquals(listOf("open"), tablet.goals().map { it.id })

            phone.store.save(SavingsGoal("open", "Holiday", 100, "USD", shared = false))
            phone.store.save(SavingsGoal("open", "Holiday trip", 100, "USD", shared = false))
            phone.sync()
            tablet.sync()
            assertEquals(emptyList(), tablet.goals())
            assertEquals(listOf("Holiday trip", "Gift"), phone.goals().map { it.name })
            assertEquals(listOf(false, false), phone.goals().map { it.shared })
            assertTrue(phone.dao.pendingMessages("b").isEmpty())
            assertEquals(4, server.cells.size)

            phone.store.save(SavingsGoal("open", "Holiday", 100, "USD"))
            phone.sync()
            tablet.sync()
            assertEquals(listOf(SavingsGoal("open", "Holiday", 100, "USD")), tablet.goals())
            assertTrue(phone.dao.messagesFor("b", "open").all { it.shared })

            phone.store.delete("secret", SavingsGoal.TYPE)
            assertNull(phone.dao.find("b", "secret"))
            phone.store.save(SavingsGoal("open", "Holiday", 100, "USD", shared = false))
            phone.store.delete("open", SavingsGoal.TYPE)
            assertTrue(checkNotNull(phone.dao.find("b", "open")).deleted)
            assertTrue(phone.dao.messagesFor("b", "open").all { it.shared })

            phone.store.save(DeviceName("node", "Phone"))
            assertEquals(listOf(DeviceName("node", "Phone")), phone.store.deviceNames().first())
        }
}
