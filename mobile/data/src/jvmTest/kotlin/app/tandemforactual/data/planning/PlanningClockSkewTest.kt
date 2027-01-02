package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualTimestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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

    @Test
    fun eachSaveWhileTheClockIsAheadIsItsOwnChangeAlsoAfterReopening() =
        devices(1) { _, (phone) ->
            phone.time = 2 * YEAR
            phone.store.save(goal("One"))
            phone.store.save(SavingsGoal("h", "Two", 1_000, "USD"))
            phone.time = YEAR

            phone.store.save(goal("One renamed"))
            phone.store.save(SavingsGoal("h", "Two renamed", 1_000, "USD"))
            val first =
                phone.store
                    .history(10)
                    .changes[1]
            phone.store.undo(first.id)
            assertEquals(listOf("One", "Two renamed"), phone.goals().map { it.name })

            phone.store.save(goal("Before"))
            val reopened = PlanningStore(phone.dao, "b", phone.cipher) { YEAR }
            reopened.save(SavingsGoal("h", "After", 1_000, "USD"))
            reopened.undo(
                reopened
                    .history(10)
                    .changes
                    .first()
                    .id,
            )
            assertEquals(listOf("Before", "Two renamed"), phone.goals().map { it.name })
        }

    @Test
    fun aLongRunOfSavesGetsAheadOneMillisecondASave() =
        devices(1) { _, (phone) ->
            phone.time = 2 * YEAR
            phone.store.save(goal("Start"))
            phone.time = YEAR

            repeat(200) { phone.store.save(goal("Save $it")) }

            val last = checkNotNull(ActualTimestamp.parse(phone.store.changeMark()))
            assertEquals(2 * YEAR + 200, last.millis)
            assertEquals(
                50,
                phone.store
                    .history(50)
                    .changes.size,
            )
        }

    @Test
    fun anUndoOrARestoreOfSeveralRecordsIsOneChange() =
        devices(1) { _, (phone) ->
            phone.time = 2 * YEAR
            phone.store.save(goal("One"))
            phone.store.save(SavingsGoal("h", "Two", 1_000, "USD"))
            phone.time = YEAR

            val mark = phone.store.changeMark()
            phone.store.save(goal("One renamed"))
            phone.store.save(SavingsGoal("h", "Two renamed", 1_000, "USD"))
            phone.store.undoSince(mark)
            val undo =
                phone.store
                    .history(10)
                    .changes
                    .first()
            assertEquals(2, undo.rows.size)
            phone.store.undo(undo.id)
            assertEquals(listOf("One renamed", "Two renamed"), phone.goals().map { it.name })

            phone.store.putAll(
                phone.db,
                listOf("g", "h").map { id ->
                    Triple(
                        id,
                        SavingsGoal.TYPE,
                        JsonObject(checkNotNull(phone.store.find(id)) + ("name" to JsonPrimitive("Restored"))),
                    )
                },
            ) {}
            assertEquals(
                2,
                phone.store
                    .history(10)
                    .changes
                    .first()
                    .rows.size,
            )
        }

    @Test
    fun aFullCounterInsideASaveOfSeveralRecordsMovesOn() =
        devices(1) { _, (phone) ->
            val node = "0123456789abcdef"
            phone.dao.saveClock(PlanningClockEntity("b", ActualTimestamp(YEAR, ActualTimestamp.MAX_COUNTER, node).toString(), 0))

            withPlanningLock {
                phone.store.log.writeLocked(
                    phone.cipher,
                    SavingsGoal.TYPE,
                    "g",
                    JsonObject(mapOf("name" to JsonPrimitive("Full"))),
                    false,
                    YEAR,
                )
            }

            val first = phone.dao.allMessages("b").minOf { it.timestamp }
            assertEquals(ActualTimestamp(YEAR + 1, 0, node).toString(), first)
        }
}
