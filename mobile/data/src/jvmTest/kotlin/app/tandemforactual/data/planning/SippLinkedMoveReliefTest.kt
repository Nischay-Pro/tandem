package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun aWorkplacePensionKeepsPaymentsAsTheyAre() {
        val years = RetirementContributions.byPlanYear(UkPension, listOf(fromIsa), planAccounts, ReliefAtSource.BY_PAYMENT_YEAR, payees)
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 800_000)), years)
    }
}
