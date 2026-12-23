package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TransferSidesSyncTest : TransferSidesFixtures() {
    @Test
    fun aCommittedTransferKeepsTheGuardOnItsOtherSideUntilTheSyncLands() =
        withBudget { repository, _ ->
            repository.commitCreate()

            assertEquals(mapOf("t1-transfer" to "t1"), repository.waitingTransferSideIds(BUDGET, listOf("t1-transfer")))
            val side = checkNotNull(repository.findRecord(BUDGET, "transaction", "t1-transfer")?.localJson)
            val refused =
                assertFailsWith<WaitingTransferSideException> {
                    repository.enqueueWrite(write("op-side", "t1-transfer", LocalWriteAction.UPDATE, side, side))
                }
            assertEquals("t1", refused.ownerId)
        }

    @Test
    fun balancesStayRightAfterEachPageOfASyncThatBringsTheTwoSidesApart() =
        withBudget { repository, database ->
            repository.commitCreate()
            val expected = mapOf("checking" to -20000L, "savings" to 120000L)

            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(1, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNotNull(database.row("t1-transfer"))

            repository.applyChangePage(page(2, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
            assertEquals(
                100000L,
                repository
                    .readAccountBalances(BUDGET)
                    .filterKeys { it in expected }
                    .values
                    .sum(),
            )
        }

    @Test
    fun theOtherSideAlsoSurvivesAPageThatBringsTheRealSideFirst() =
        withBudget { repository, database ->
            repository.commitCreate()
            val expected = mapOf("checking" to -20000L, "savings" to 120000L)

            repository.applyChangePage(page(1, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(2, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
        }

    @Test
    fun anEditMadeAfterTheCommitCarriesOntoTheRealOtherSideWhenItArrives() =
        withBudget { repository, database ->
            repository.commitCreate()
            repository.enqueueWrite(
                write("op-edit", "t1", LocalWriteAction.UPDATE, json("t1", "to-savings", -30000L, transferId = "t1-real"), synced("t1")),
            )
            val expected = mapOf("checking" to -30000L, "savings" to 130000L)
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(1, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(2, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
            assertEquals(30000L, assertNotNull(database.row("t1-real")).amountMinor)
        }

    @Test
    fun theOtherSideGoesWhenItsSyncedTransactionIsNoLongerATransfer() =
        withBudget { repository, database ->
            repository.commitCreate()
            repository.applyChangePage(page(1, txn("t1", json("t1", "shop"), "checking", -20000L, "shop")))
            assertNull(database.row("t1-transfer"))
        }
}
