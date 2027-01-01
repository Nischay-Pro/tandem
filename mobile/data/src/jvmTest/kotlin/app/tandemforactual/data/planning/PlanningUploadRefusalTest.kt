package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlanningUploadRefusalTest {
    private val goal = SavingsGoal("g", "Holiday", 1_000, "USD")

    @Test
    fun aChangeThatStaysRefusedIsReportedUntilItGoesUp() =
        devices(1) { server, (phone) ->
            phone.store.save(goal)
            server.onSend = { error("storage full") }

            assertEquals("storage full", phone.sync().refused?.message)

            server.onSend = null
            val sent = phone.sync()
            assertNull(sent.refused)
            assertEquals(server.cells.size, sent.uploaded)
        }

    @Test
    fun aRefusedBatchWhoseChangesGoOneAtATimeIsNotReported() =
        devices(1) { server, (phone) ->
            phone.store.save(goal)
            var refusals = 1
            server.onSend = { if (refusals-- > 0) error("too large together") }

            val result = phone.sync()

            assertNull(result.refused)
            assertEquals(server.cells.size, result.uploaded)
        }

    @Test
    fun oneRefusedChangeIsReportedThoughTheRestWentUp() =
        devices(1) { server, (phone) ->
            phone.store.save(goal)
            server.refused +=
                phone.dao
                    .allMessages("b")
                    .first()
                    .cell

            val result = phone.sync()

            assertNotNull(result.refused)
            assertEquals(server.cells.size, result.uploaded)
        }
}
