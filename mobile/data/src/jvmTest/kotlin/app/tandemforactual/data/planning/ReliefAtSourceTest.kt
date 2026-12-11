package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.test.Test
import kotlin.test.assertEquals

class ReliefAtSourceTest {
    private fun kind(
        payee: String,
        amountMinor: Long = 20_000,
        otherAccountId: String? = null,
    ) = RetirementContributions.kind(
        AccountMovement("2026-05-01", amountMinor, payee, otherAccountId = otherAccountId),
        Sipp,
        emptyMap(),
        true,
    )

    @Test
    fun yourNetPaymentGrossesUpByAQuarter() {
        assertEquals(100_000, UkPension.grossUp(80_000))
        assertEquals(80_000, UkPension.netCost(UkPension.grossUp(80_000)))
        assertEquals(1_250, UkPension.grossUp(1_000))
    }

    @Test
    fun theProvidersReliefClaimIsAlreadyCounted() {
        val relief = listOf("HMRC tax relief", "Basic rate tax relief", "Basic-rate relief", "Relief at source", "Tax reclaimed")
        (relief + listOf("Government top-up", "HMRC")).forEach { assertEquals(MovementKind.RELIEF, kind(it), it) }
        assertEquals(MovementKind.OWN, kind("Transfer"))
        assertEquals(MovementKind.EMPLOYER, kind("Employer contribution"))
        assertEquals(MovementKind.OWN, kind("HMRC", otherAccountId = "current"))
        assertEquals(MovementKind.WITHDRAWAL, kind("HMRC tax relief", amountMinor = -20_000))
        val notRas = RetirementContributions.kind(AccountMovement("2026-05-01", 20_000, "HMRC tax relief"), Sipp, emptyMap())
        assertEquals(MovementKind.OWN, notRas)
    }

    @Test
    fun reliefCountsInTheTaxYearYouPaidNotWhenItArrives() {
        val movements =
            listOf(
                AccountMovement("2027-03-01", 80_000, "Transfer"),
                AccountMovement("2027-03-10", 50_000, "Employer contribution"),
                AccountMovement("2027-04-20", 20_000, "HMRC tax relief"),
            )
        val years = RetirementContributions.byPlanYear(Sipp, movements, emptyMap(), reliefAtSource = true)
        assertEquals(YearMovements(ownMinor = 100_000, employerMinor = 50_000), years.getValue(2026))
        assertEquals(YearMovements(), years.getValue(2027))
        val room = RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, years, 2026)
        assertEquals(100_000, room.yoursMinor)
        assertEquals(5_850_000, room.roomMinor)
    }

    @Test
    fun onlySippsAndReliefAtSourceWorkplacePensionsGrossUp() {
        val profiles =
            listOf(
                RetirementProfile(Sipp.id, accountIds = listOf("sipp")),
                RetirementProfile(UkPension.id, accountIds = listOf("nest"), ukAllowance = UkAllowanceInputs(2026, reliefAtSource = true)),
                RetirementProfile(UkPension.id, accountIds = listOf("netpay"), ukAllowance = UkAllowanceInputs(2026)),
                RetirementProfile(UkPension.id, accountIds = listOf("unset")),
                RetirementProfile(Isa.id, accountIds = listOf("isa")),
            )
        assertEquals(setOf("sipp", "nest"), RetirementContributions.reliefAtSourceAccounts(profiles))
    }

    @Test
    fun aSippSharingANetPayPensionGrossesUpOnlyItsOwnPayments() {
        val profiles =
            listOf(
                RetirementProfile(UkPension.id, accountIds = listOf("work"), ukAllowance = UkAllowanceInputs(2026)),
                RetirementProfile(Sipp.id, accountIds = listOf("sipp")),
            )
        val movements =
            mapOf(
                "work" to listOf(AccountMovement("2026-05-01", 100_000, "Pension contribution")),
                "sipp" to listOf(AccountMovement("2026-05-01", 80_000, "Transfer"), AccountMovement("2026-06-20", 20_000, "Tax relief")),
            )
        val years =
            RetirementContributions.acrossAccounts(
                UkPension,
                listOf("work", "sipp"),
                movements,
                RetirementContributions.linkedPlans(profiles),
                RetirementContributions.reliefAtSourceAccounts(profiles),
            )
        val room = RetirementRoom.forYear(UkPension, profiles.first(), 2026, years, 2026)
        assertEquals(200_000, room.yoursMinor)
        assertEquals(5_800_000, room.roomMinor)
    }
}
