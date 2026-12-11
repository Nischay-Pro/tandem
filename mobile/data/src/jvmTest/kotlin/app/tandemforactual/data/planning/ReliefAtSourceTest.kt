package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.test.Test
import kotlin.test.assertEquals

class ReliefAtSourceTest {
    private fun kind(
        payee: String?,
        notes: String? = null,
        amountMinor: Long = 2_000,
    ) = RetirementContributions.kind(AccountMovement("2026-05-01", amountMinor, payee, notes), Sipp, emptyMap(), true)

    private fun sipp(vararg movements: AccountMovement) =
        RetirementContributions.byPlanYear(Sipp, movements.toList(), emptyMap(), ReliefAtSource.GROSS_UP)

    private fun workplace(vararg movements: AccountMovement) =
        RetirementContributions.byPlanYear(UkPension, movements.toList(), emptyMap(), ReliefAtSource.BY_PAYMENT_YEAR)

    @Test
    fun yourNetPaymentGrossesUpByAQuarter() {
        assertEquals(10_000, UkPension.grossUp(8_000))
        assertEquals(8_000, UkPension.netCost(UkPension.grossUp(8_000)))
    }

    @Test
    fun reliefCreditsReadAsReliefUnlessDirectlyNegated() {
        val credits =
            listOf(
                "HMRC",
                "Tax relief",
                "Basic rate tax relief",
                "Basic-rate relief",
                "Tax reclaimed",
                "Government top-up",
                "HMRC relief - account no. 1234",
                "Tax relief ref no 123",
                "Tax relief due 05/2026",
                "Tax relief (non-taxpayer)",
            )
        credits.forEach { assertEquals(MovementKind.RELIEF, kind(it), it) }
        assertEquals(MovementKind.RELIEF, kind(null, "Tax relief"))
        listOf("No tax relief", "Not tax relief", "Without tax relief", "Excluding basic rate relief").forEach {
            assertEquals(MovementKind.OWN, kind("Payroll", it), it)
        }
        assertEquals(MovementKind.OWN, kind("Vanguard", "Relief at source"))
        assertEquals(MovementKind.EMPLOYER, kind("Employer contribution", "No tax relief"))
        assertEquals(MovementKind.WITHDRAWAL, kind("HMRC", amountMinor = -2_000))
        val fromCurrent = AccountMovement("2026-05-01", 2_000, notes = "HMRC", otherAccountId = "current")
        assertEquals(MovementKind.OWN, RetirementContributions.kind(fromCurrent, Sipp, emptyMap(), true))
        assertEquals(MovementKind.OWN, RetirementContributions.kind(AccountMovement("2026-05-01", 2_000, "HMRC"), Sipp, emptyMap()))
    }

    @Test
    fun onlyPensionTransferWordingIsATransferIn() {
        listOf("Pension transfer from Aviva", "Transfer in", "Transfer value", "Scheme transfer", "Rollover", "Rolled over")
            .forEach { assertEquals(MovementKind.ROLLOVER, kind(it), it) }
        assertEquals(MovementKind.OWN, kind("Transfer"))
        assertEquals(MovementKind.OWN, kind("Bank transfer"))
        val isaTransfer = AccountMovement("2026-05-01", 2_000, "Pension transfer")
        assertEquals(MovementKind.OWN, RetirementContributions.kind(isaTransfer, Isa, emptyMap()))
    }

    @Test
    fun eachPlanHandlesReliefItsOwnWay() {
        assertEquals(ReliefAtSource.GROSS_UP, RetirementContributions.reliefAtSource(Sipp, setOf(Sipp.id, Isa.id)))
        assertEquals(ReliefAtSource.NONE, RetirementContributions.reliefAtSource(Sipp, emptySet()))
        assertEquals(ReliefAtSource.BY_PAYMENT_YEAR, RetirementContributions.reliefAtSource(UkPension, setOf(UkPension.id, Sipp.id)))
        assertEquals(ReliefAtSource.GROSS_UP, RetirementContributions.reliefAtSource(UkPension, setOf(Sipp.id)))
        assertEquals(ReliefAtSource.NONE, RetirementContributions.reliefAtSource(UkPension, emptySet()))
        assertEquals(ReliefAtSource.NONE, RetirementContributions.reliefAtSource(Isa, setOf(Sipp.id, Isa.id)))
    }

    @Test
    fun aSippCountsEightyAsAHundredAndSkipsTheReliefCredit() {
        val years =
            sipp(
                AccountMovement("2026-05-01", 8_000, otherAccountId = "current"),
                AccountMovement("2026-05-02", 5_000, "Employer contribution"),
                AccountMovement("2026-06-20", 2_000, "HMRC"),
            )
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000, employerMinor = 5_000)), years)
        val bank = sipp(AccountMovement("2026-05-01", 8_000, "Bank transfer"), AccountMovement("2026-06-20", 2_000, "HMRC tax relief"))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000)), bank)
    }

    @Test
    fun aPensionTransferIntoASippIsNotAContribution() {
        val years =
            RetirementContributions.byPlanYear(
                Sipp,
                listOf(
                    AccountMovement("2026-05-01", 5_000_000, "Pension transfer from Aviva"),
                    AccountMovement("2026-05-02", 100_000, otherAccountId = "tfsa"),
                    AccountMovement("2026-05-03", 8_000, "Monthly contribution"),
                ),
                mapOf("tfsa" to setOf(Tfsa.id)),
                ReliefAtSource.GROSS_UP,
            )
        assertEquals(YearMovements(ownMinor = 110_000, rolloverMinor = 5_000_000), years.getValue(2026))
        assertEquals(5_890_000, RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, years, 2026).roomMinor)
    }

    @Test
    fun aCreditTooBigForRecentPaymentsIsYourOwnPayment() {
        val payment = AccountMovement("2026-05-01", 8_000, "Bank transfer")
        assertEquals(10_000, sipp(payment, AccountMovement("2026-06-20", 2_100, "HMRC")).getValue(2026).ownMinor)
        assertEquals(12_626, sipp(payment, AccountMovement("2026-06-20", 2_101, "HMRC")).getValue(2026).ownMinor)
        val claimedByProvider = AccountMovement("2026-05-01", 8_000, "Contribution, tax relief claimed by provider")
        assertEquals(10_000, sipp(claimedByProvider).getValue(2026).ownMinor)
        val late = sipp(AccountMovement("2026-01-01", 8_000, "Bank transfer"), AccountMovement("2026-07-10", 2_000, "HMRC"))
        assertEquals(mapOf(2025 to YearMovements(ownMinor = 10_000), 2026 to YearMovements(ownMinor = 2_500)), late)
    }

    @Test
    fun monthlyWorkplaceReliefCountsInTheTaxYearOfItsPayment() {
        val payroll =
            listOf("2026-02-25", "2026-03-25", "2026-04-25", "2026-05-25", "2026-06-25").map { AccountMovement(it, 13_000, "Payroll") }
        val relief =
            listOf("2026-04-22", "2026-05-22", "2026-06-22", "2026-07-22", "2026-08-21").map { AccountMovement(it, 2_000, "HMRC") }
        val years = workplace(*(payroll + relief).toTypedArray())
        assertEquals(mapOf(2025 to YearMovements(ownMinor = 30_000), 2026 to YearMovements(ownMinor = 45_000)), years)
    }

    @Test
    fun workplaceDepositsCountAsTheyAre() {
        val years =
            workplace(
                AccountMovement("2026-05-01", 13_000, "Payroll"),
                AccountMovement("2026-05-01", 5_000, "Employer contribution", "No tax relief"),
            )
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 13_000, employerMinor = 5_000)), years)
        val early = workplace(AccountMovement("2027-03-30", 13_000, "Payroll"), AccountMovement("2027-04-10", 2_000, "HMRC"))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 13_000), 2027 to YearMovements(ownMinor = 2_000)), early)
    }

    @Test
    fun sharedAccountsGrossUpOnlyForTheSipp() {
        val profiles =
            listOf(
                RetirementProfile(Sipp.id, accountIds = listOf("sipp-isa", "both")),
                RetirementProfile(Isa.id, accountIds = listOf("sipp-isa")),
                RetirementProfile(UkPension.id, accountIds = listOf("both")),
            )
        val movements =
            mapOf(
                "sipp-isa" to listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current")),
                "both" to listOf(AccountMovement("2026-05-01", 13_000, "Payroll")),
            )
        val planAccounts = RetirementContributions.linkedPlans(profiles)

        fun own(
            plan: RetirementPlan,
            id: String,
        ) = RetirementContributions.acrossAccounts(plan, listOf(id), movements, planAccounts).getValue(2026).ownMinor
        assertEquals(10_000, own(Sipp, "sipp-isa"))
        assertEquals(8_000, own(Isa, "sipp-isa"))
        assertEquals(16_250, own(Sipp, "both"))
        assertEquals(13_000, own(UkPension, "both"))
    }

    @Test
    fun aSippSharingAWorkplacePensionGrossesUpOnlyItsOwnPayments() {
        val profiles =
            listOf(
                RetirementProfile(UkPension.id, accountIds = listOf("work")),
                RetirementProfile(Sipp.id, accountIds = listOf("sipp")),
            )
        val movements =
            mapOf(
                "work" to listOf(AccountMovement("2026-05-01", 13_000, "Payroll")),
                "sipp" to
                    listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current"), AccountMovement("2026-06-20", 2_000, "HMRC")),
            )
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val years = RetirementContributions.acrossAccounts(UkPension, listOf("work", "sipp"), movements, planAccounts)
        val room = RetirementRoom.forYear(UkPension, profiles.first(), 2026, years, 2026)
        assertEquals(23_000, room.yoursMinor)
        assertEquals(5_977_000, room.roomMinor)
    }
}
