package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import kotlin.test.Test
import kotlin.test.assertEquals

private const val YEAR = 365L * 86_400_000L

class PlanningClockSkewTest {
    private fun goal(name: String) = SavingsGoal("g", name, 1_000, "USD")

    @Test
    fun anEditWinsOverOneStampedByADeviceAYearAhead() =
        devices(2) { _, (ahead, phone) ->
            ahead.time = 2 * YEAR
            phone.time = YEAR
            ahead.store.save(goal("Ahead"))
            ahead.sync()
            phone.sync()

            phone.store.save(goal("Mine"))
            assertEquals(listOf("Mine"), phone.goals().map { it.name })
            phone.sync()
            ahead.sync()
            assertEquals(listOf("Mine"), ahead.goals().map { it.name })
        }

    @Test
    fun savingStillWorksAfterTheClockIsSetBack() =
        devices(2) { _, (phone, tablet) ->
            phone.time = 2 * YEAR
            tablet.time = YEAR
            phone.store.save(goal("First"))
            phone.sync()

            phone.time = YEAR
            phone.store.save(goal("Second"))
            assertEquals(listOf("Second"), phone.goals().map { it.name })
            phone.sync()
            tablet.sync()
            assertEquals(listOf("Second"), tablet.goals().map { it.name })
        }

    @Test
    fun eachEditAfterAClockFarAheadIsStampedAfterTheOneItReplaces() =
        devices(2) { server, (ahead, phone) ->
            ahead.time = 2 * YEAR
            phone.time = YEAR
            ahead.store.save(goal("Ahead"))
            ahead.sync()
            phone.sync()

            phone.store.save(goal("Mine"))
            phone.store.save(goal("Mine again"))
            phone.sync()
            ahead.sync()

            assertEquals(listOf("Mine again"), ahead.goals().map { it.name })
            val timestamps = phone.dao.allMessages("b").map { it.timestamp }
            assertEquals(timestamps.size, timestamps.toSet().size)
            assertEquals(
                server.cells.size,
                server.cells.values
                    .map { it.message.timestamp }
                    .toSet()
                    .size,
            )
        }

    @Test
    fun undoTakesBackAWholeSaveThatReplacedOneFieldStampedFarAhead() =
        devices(2) { _, (ahead, phone) ->
            phone.time = YEAR
            phone.store.save(goal("First"))
            phone.sync()
            ahead.time = 2 * YEAR
            ahead.sync()
            ahead.store.save(goal("Ahead"))
            ahead.sync()
            phone.sync()

            phone.time = YEAR + 1_000
            phone.store.save(SavingsGoal("g", "Mine", 3_000, "USD"))
            val saved =
                phone.store
                    .history(10)
                    .changes
                    .first()
            assertEquals(
                2,
                saved.rows
                    .single()
                    .fields.size,
            )
            phone.store.undo(saved.id)

            assertEquals(listOf(goal("Ahead")), phone.goals())
        }

    @Test
    fun aFullCounterMovesOnToTheNextMillisecond() =
        devices(1) { _, (phone) ->
            val node = "0123456789abcdef"
            val full = ActualTimestamp(2 * YEAR, ActualTimestamp.MAX_COUNTER, node)
            phone.dao.saveClock(PlanningClockEntity("b", full.toString(), 0))
            phone.time = YEAR

            phone.store.save(goal("Saved"))

            val first = phone.dao.allMessages("b").minOf { it.timestamp }
            assertEquals(ActualTimestamp(2 * YEAR + 1, 0, node).toString(), first)
            assertEquals(listOf("Saved"), phone.goals().map { it.name })
        }
}
