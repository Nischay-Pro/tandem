package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SippLinkedMoveReliefTest {
    private val planAccounts = mapOf("isa" to setOf(Isa.id), "old" to setOf(Sipp.id))
    private val payees = UkPensionPayees(relief = setOf("hmrc"))
    private val fromIsa = AccountMovement("2026-05-01", 800_000, otherAccountId = "isa")
    private val hmrc = AccountMovement("2026-06-22", 200_000, "HMRC", payeeId = "hmrc")

    private fun sipp(vararg movements: AccountMovement) =
        RetirementContributions.byPlanYear(Sipp, movements.toList(), planAccounts, ReliefAtSource.GROSS_UP, payees)

    @Test
    fun aMoveFromALinkedIsaCountsWithItsReliefBeforeHmrcPays() {
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_000_000)), sipp(fromIsa))
        assertEquals(5_000_000, RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, sipp(fromIsa), 2026).roomMinor)
    }

    @Test
    fun itsReliefIsNotCountedTwice() {
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_000_000)), sipp(fromIsa, hmrc))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_000_000)), sipp(hmrc.copy(date = "2026-05-01"), fromIsa))
    }

    @Test
    fun aPensionRolloverIsNotGrossedUp() {
        val rollover = AccountMovement("2026-05-02", 3_000_000, otherAccountId = "old")
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_000_000, rolloverMinor = 3_000_000)), sipp(fromIsa, rollover))
    }

    @Test
    fun aMoveFromAnyPensionIntoAUkPensionIsATransfer() {
        listOf(OccupationalPension, AuSuper, K401).forEach { pension ->
            assertTrue(RetirementContributions.isRollover(pension.id, Sipp.id), pension.id)
            assertTrue(RetirementContributions.isRollover(pension.id, UkPension.id), pension.id)
            val accounts = mapOf("abroad" to setOf(pension.id))
            val move = AccountMovement("2026-05-01", 800_000, otherAccountId = "abroad")
            val years = RetirementContributions.byPlanYear(Sipp, listOf(move), accounts, ReliefAtSource.GROSS_UP, payees)
            assertEquals(mapOf(2026 to YearMovements(rolloverMinor = 800_000)), years)
        }
    }

    @Test
    fun aMoveFromSavingsIntoASippIsAPaymentWithRelief() {
        listOf(Isa, Lisa, Tfsa).forEach { savings ->
            assertFalse(RetirementContributions.isRollover(savings.id, Sipp.id), savings.id)
            val accounts = mapOf("savings" to setOf(savings.id))
            val move = AccountMovement("2026-05-01", 800_000, otherAccountId = "savings")
            val years = RetirementContributions.byPlanYear(Sipp, listOf(move), accounts, ReliefAtSource.GROSS_UP, payees)
            assertEquals(mapOf(2026 to YearMovements(ownMinor = 1_000_000)), years)
        }
    }

    @Test
    fun aWorkplacePensionKeepsPaymentsAsTheyAre() {
        val years = RetirementContributions.byPlanYear(UkPension, listOf(fromIsa), planAccounts, ReliefAtSource.BY_PAYMENT_YEAR, payees)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 800_000)), years)
    }
}
