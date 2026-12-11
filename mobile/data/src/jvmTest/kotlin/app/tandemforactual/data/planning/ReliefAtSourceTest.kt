package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.math.sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ReliefAtSourceTest {
    private val payees = UkPensionPayees(relief = setOf("hmrc"), transfers = setOf("aviva"))

    private fun relief(
        date: String,
        amountMinor: Long = 2_000,
    ) = AccountMovement(date, amountMinor, "HMRC", payeeId = "hmrc")

    private fun sipp(
        vararg movements: AccountMovement,
        planAccounts: Map<String, Set<String>> = emptyMap(),
        chosen: UkPensionPayees = payees,
    ) = RetirementContributions.byPlanYear(Sipp, movements.toList(), planAccounts, ReliefAtSource.GROSS_UP, chosen)

    private fun workplace(
        movements: List<AccountMovement>,
        chosen: UkPensionPayees = payees,
    ) = RetirementContributions.byPlanYear(UkPension, movements, emptyMap(), ReliefAtSource.BY_PAYMENT_YEAR, chosen)

    private fun kind(
        movement: AccountMovement,
        chosen: UkPensionPayees? = payees,
    ) = RetirementContributions.kind(movement, Sipp, emptyMap(), chosen)

    @Test
    fun yourNetPaymentGrossesUpByAQuarter() {
        assertEquals(10_000, UkPension.grossUp(8_000))
        assertEquals(8_000, UkPension.netCost(UkPension.grossUp(8_000)))
    }

    @Test
    fun onlyChosenPayeesMarkReliefAndTransfers() {
        assertEquals(MovementKind.RELIEF, kind(relief("2026-05-01")))
        assertEquals(MovementKind.OWN, kind(relief("2026-05-01"), null))
        assertEquals(MovementKind.OWN, kind(AccountMovement("2026-05-01", 2_000, "Tax relief", payeeId = "other")))
        assertEquals(MovementKind.OWN, kind(AccountMovement("2026-05-01", 2_000, "HMRC")))
        assertEquals(MovementKind.WITHDRAWAL, kind(relief("2026-05-01", -2_000)))
        assertEquals(MovementKind.OWN, kind(relief("2026-05-01").copy(otherAccountId = "current")))
        assertEquals(MovementKind.ROLLOVER, kind(AccountMovement("2026-05-01", 5_000_000, "Aviva", payeeId = "aviva")))
        assertEquals(MovementKind.OWN, kind(AccountMovement("2026-05-01", 8_000, "Transfer in from Barclays", payeeId = "barclays")))
        assertEquals(MovementKind.OWN, kind(AccountMovement("2026-05-01", 8_000, "Pension transfer")))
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
    fun aSippCountsEightyAsAHundredAndSkipsItsRelief() {
        val years =
            sipp(
                AccountMovement("2026-05-01", 8_000, "Bank transfer"),
                AccountMovement("2026-05-02", 5_000, "Employer contribution"),
                relief("2026-06-22"),
            )
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000, employerMinor = 5_000)), years)
        val barclays = sipp(AccountMovement("2026-05-01", 8_000, "Transfer in from Barclays"), relief("2026-06-22"))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000)), barclays)
        val partly = sipp(AccountMovement("2026-05-01", 8_000), relief("2026-06-22", 3_000))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 11_000)), partly)
    }

    @Test
    fun sameDayReliefCountsOnceInEitherOrder() {
        val payment = AccountMovement("2026-05-01", 8_000, "Bank transfer")
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000)), sipp(payment, relief("2026-05-01")))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000)), sipp(relief("2026-05-01"), payment))
    }

    @Test
    fun withoutAReliefPayeeTheCreditIsYourPayment() {
        val years = sipp(AccountMovement("2026-05-01", 8_000), relief("2026-06-22"), chosen = UkPensionPayees())
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 12_500)), years)
    }

    @Test
    fun aPensionTransferFromAChosenPayeeIsNotAContribution() {
        val years =
            sipp(
                AccountMovement("2026-05-01", 5_000_000, "Aviva", payeeId = "aviva"),
                AccountMovement("2026-05-02", 100_000, otherAccountId = "tfsa"),
                AccountMovement("2026-05-03", 8_000, "Monthly contribution"),
                planAccounts = mapOf("tfsa" to setOf(Tfsa.id)),
            )
        assertEquals(YearMovements(ownMinor = 110_000, rolloverMinor = 5_000_000), years.getValue(2026))
        assertEquals(5_890_000, RetirementRoom.forYear(Sipp, RetirementProfile(Sipp.id), 2026, years, 2026).roomMinor)
    }

    @Test
    fun reliefOnAMoveFromALinkedIsaStillCountsAndIsNotGrossedUp() {
        val move = AccountMovement("2026-05-01", 800_000, otherAccountId = "isa")
        val years = sipp(move, relief("2026-06-22", 200_000), planAccounts = mapOf("isa" to setOf(Isa.id)))
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 200_000, rolloverMinor = 800_000)), years)
    }

    @Test
    fun workplaceReliefFollowsHmrcsClaimCycle() {
        listOf(1, 6, 7, 8, 25).forEach { day ->
            listOf(0, 2, 9).forEach { lag ->
                val payroll = (2..6).map { month -> AccountMovement("2026-0$month-${day.toString().padStart(2, '0')}", 13_000, "Payroll") }
                val credits =
                    (2..6).map { month ->
                        val paidIn = month + if (day <= 5) 1 else 2
                        relief("2026-${paidIn.toString().padStart(2, '0')}-${21 + lag}")
                    }
                val expected =
                    if (day == 1) {
                        mapOf(2025 to YearMovements(ownMinor = 45_000), 2026 to YearMovements(ownMinor = 30_000))
                    } else {
                        mapOf(2025 to YearMovements(ownMinor = 30_000), 2026 to YearMovements(ownMinor = 45_000))
                    }
                assertEquals(expected, workplace(payroll + credits), "payroll on $day, relief $lag days after the 21st")
            }
        }
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 2_000)), workplace(listOf(relief("2027-02-10"))))
    }

    @Test
    fun marchReliefAfterAprilPayrollStaysInMarchsYear() {
        val payroll = listOf(AccountMovement("2026-03-25", 13_000, "Payroll"), AccountMovement("2026-04-25", 13_000, "Payroll"))
        val years = workplace(payroll + relief("2026-05-21"))
        assertEquals(mapOf(2025 to YearMovements(ownMinor = 15_000), 2026 to YearMovements(ownMinor = 13_000)), years)
    }

    @Test
    fun reliefAddedStraightAwayCountsWithThePaymentItLandsWith() {
        val payroll = listOf(AccountMovement("2026-03-25", 13_000, "Payroll"), AccountMovement("2026-04-25", 13_000, "Payroll"))
        val straightAway = payees.copy(reliefStraightAway = true)
        val sameDay = mapOf(2025 to YearMovements(ownMinor = 13_000), 2026 to YearMovements(ownMinor = 15_000))
        val claimed = mapOf(2025 to YearMovements(ownMinor = 15_000), 2026 to YearMovements(ownMinor = 13_000))
        assertEquals(sameDay, workplace(payroll + relief("2026-04-25"), straightAway))
        assertEquals(sameDay, workplace(payroll + relief("2026-04-28"), straightAway))
        assertEquals(claimed, workplace(payroll + relief("2026-04-29"), straightAway))
        assertEquals(claimed, workplace(payroll + relief("2026-04-25")))
    }

    @Test
    fun reliefOnTheTwentyFirstAfterAPayrollCountsInTheYearItCovers() {
        listOf(18, 20, 24).forEach { day ->
            val payroll = (2..6).map { month -> AccountMovement("2026-0$month-$day", 13_000, "Payroll") }
            val credits = (2..6).map { month -> relief("2026-${(month + 2).toString().padStart(2, '0')}-21") }
            val expected = mapOf(2025 to YearMovements(ownMinor = 30_000), 2026 to YearMovements(ownMinor = 45_000))
            assertEquals(expected, workplace(payroll + credits), "payroll on the $day")
        }
    }

    @Test
    fun aMixedPayrollDepositCountsAsItIs() {
        val years =
            workplace(
                listOf(
                    AccountMovement("2026-05-01", 13_000, "Payroll"),
                    AccountMovement("2026-05-01", 5_000, "Employer contribution", "No tax relief"),
                ),
            )
        assertEquals(mapOf(2026 to YearMovements(ownMinor = 13_000, employerMinor = 5_000)), years)
    }

    @Test
    fun sharedAccountsFollowTheCardTheyreCountedOn() {
        val profiles =
            listOf(
                RetirementProfile(Sipp.id, accountIds = listOf("sipp-isa", "both")),
                RetirementProfile(Isa.id, accountIds = listOf("sipp-isa")),
                RetirementProfile(UkPension.id, accountIds = listOf("both")),
            )
        val movements =
            mapOf(
                "sipp-isa" to listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current")),
                "both" to listOf(AccountMovement("2026-05-25", 13_000, "Payroll")),
            )
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val sipp = RetirementContributions.acrossAccounts(Sipp, listOf("sipp-isa"), movements, planAccounts, payees)
        val isa = RetirementContributions.acrossAccounts(Isa, listOf("sipp-isa"), movements, planAccounts, payees)
        val work = RetirementContributions.acrossAccounts(UkPension, listOf("both"), movements, planAccounts, payees)
        assertEquals(10_000, sipp.getValue(2026).ownMinor)
        assertEquals(8_000, isa.getValue(2026).ownMinor)
        assertEquals(13_000, work.getValue(2026).ownMinor)
    }

    @Test
    fun theSavingsRateFoldsASippIntoTheWorkplacePension() {
        val salary = Salary(5_000_000, "GBP")
        val shared =
            listOf(RetirementProfile(Sipp.id, accountIds = listOf("both")), RetirementProfile(UkPension.id, accountIds = listOf("both")))
        val payroll = mapOf("both" to listOf(AccountMovement("2026-05-25", 13_000, "Payroll")))
        assertEquals(SavingsRate(13_000, 0, 5_000_000, "GBP"), RetirementProgress.savingsRate(shared, payroll, "2026-06-15", salary))
        val separate =
            listOf(RetirementProfile(Sipp.id, accountIds = listOf("sipp")), RetirementProfile(UkPension.id, accountIds = listOf("work")))
        val movements =
            mapOf(
                "work" to listOf(AccountMovement("2026-05-25", 13_000, "Payroll")),
                "sipp" to listOf(AccountMovement("2026-05-01", 8_000, "Bank transfer")),
            )
        assertEquals(SavingsRate(23_000, 0, 5_000_000, "GBP"), RetirementProgress.savingsRate(separate, movements, "2026-06-15", salary))
    }

    @Test
    fun theSavingsRateCountsASharedSippAndIsaAccountTheSameInAnyOrder() {
        val salary = Salary(5_000_000, "GBP")
        val sipp = RetirementProfile(Sipp.id, accountIds = listOf("sipp-isa"))
        val isa = RetirementProfile(Isa.id, accountIds = listOf("sipp-isa"))
        val movements = mapOf("sipp-isa" to listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current")))
        val expected = SavingsRate(10_000, 0, 5_000_000, "GBP")
        assertEquals(expected, RetirementProgress.savingsRate(listOf(sipp, isa), movements, "2026-06-15", salary))
        assertEquals(expected, RetirementProgress.savingsRate(listOf(isa, sipp), movements, "2026-06-15", salary))
    }

    @Test
    fun theBudgetsReliefSettingStaysPutAsWorkplacePensionsComeAndGo() {
        val saved = UkReliefSetting(relief = setOf("hl"), transfers = setOf("aviva"), straightAway = true)
        val sipp = RetirementProfile(Sipp.id, accountIds = listOf("sipp"))
        val work = RetirementProfile(UkPension.id, accountIds = listOf("work"))
        val movements =
            mapOf(
                "sipp" to
                    listOf(
                        AccountMovement("2026-05-01", 5_000_000, "Aviva", payeeId = "aviva"),
                        AccountMovement("2026-05-10", 8_000, otherAccountId = "current"),
                        AccountMovement("2026-05-12", 2_000, "Hargreaves Lansdown", payeeId = "hl"),
                    ),
                "work" to listOf(AccountMovement("2026-05-18", 13_000, "Payroll")),
            )
        val salary = Salary(5_000_000, "GBP")
        listOf(listOf(sipp), listOf(sipp, work), listOf(work, sipp), listOf(sipp)).forEach { profiles ->
            val applied = UkPensionPayees.of(saved, profiles, movements)
            assertEquals(UkPensionPayees(setOf("hl"), setOf("aviva"), true), applied)
            val planAccounts = RetirementContributions.linkedPlans(profiles)
            val sippYears = RetirementContributions.acrossAccounts(Sipp, listOf("sipp"), movements, planAccounts, applied)
            assertEquals(mapOf(2026 to YearMovements(ownMinor = 10_000, rolloverMinor = 5_000_000)), sippYears)
            val expected = if (work in profiles) 23_000L else 10_000L
            assertEquals(
                SavingsRate(expected, 0, 5_000_000, "GBP"),
                RetirementProgress.savingsRate(profiles, movements, "2026-06-30", salary, saved),
            )
        }
        assertEquals(UkPensionPayees(), UkPensionPayees.of(null, listOf(sipp, work), movements))
    }

    @Test
    fun reliefPayeesAreChosenOrGuessedFromPensionDeposits() {
        val profiles =
            listOf(
                RetirementProfile(Sipp.id, accountIds = listOf("sipp")),
                RetirementProfile(Isa.id, accountIds = listOf("isa")),
            )
        val movements =
            mapOf(
                "sipp" to
                    listOf(
                        AccountMovement("2026-05-01", 8_000, "Bank transfer", payeeId = "bank"),
                        AccountMovement("2026-06-22", 2_000, "HMRC", payeeId = "hmrc"),
                        AccountMovement("2026-07-22", 2_000, "Vanguard Tax Relief", payeeId = "vtr"),
                        AccountMovement("2026-07-23", -100, "Fee", payeeId = "fee"),
                        AccountMovement("2026-07-24", 100, otherAccountId = "current", payeeId = "moved"),
                        AccountMovement("2026-07-25", 100, "No id"),
                        AccountMovement("2026-07-26", 100, payeeId = "unnamed"),
                    ),
                "isa" to listOf(AccountMovement("2026-05-01", 100, "HMRC ISA", payeeId = "isa-hmrc")),
            )
        val found = UkPensionPayees.depositPayees(profiles, movements)
        assertEquals(listOf("bank" to "Bank transfer", "hmrc" to "HMRC", "vtr" to "Vanguard Tax Relief"), found.toList())
        assertEquals(setOf("hmrc", "vtr"), UkPensionPayees.guessRelief(found))
        assertEquals(UkPensionPayees(setOf("hmrc", "vtr")), UkPensionPayees.of(null, profiles, movements))
        assertEquals(UkPensionPayees(), UkPensionPayees.of(UkReliefSetting(emptySet()), profiles, movements))
        assertEquals(
            UkPensionPayees(setOf("hmrc", "vtr"), reliefStraightAway = true),
            UkPensionPayees.of(UkReliefSetting(straightAway = true), profiles, movements),
        )
    }

    @Test
    fun theReliefSettingSavesOnceForTheBudget() {
        val saved = UkReliefSetting(setOf("hmrc", "hl"), setOf("aviva"), true)
        assertEquals(
            JsonObject(
                mapOf(
                    UkReliefSetting.RELIEF to JsonArray(listOf(JsonPrimitive("hl"), JsonPrimitive("hmrc"))),
                    UkReliefSetting.TRANSFERS to JsonArray(listOf(JsonPrimitive("aviva"))),
                    UkReliefSetting.STRAIGHT_AWAY to JsonPrimitive(true),
                ),
            ),
            saved.toJson(),
        )
        assertEquals(saved, UkReliefSetting.fromJson(saved.toJson()))
        assertEquals(UkReliefSetting(), UkReliefSetting.fromJson(UkReliefSetting().toJson()))
        val odd =
            JsonObject(
                mapOf(
                    UkReliefSetting.RELIEF to JsonArray(listOf(JsonPrimitive("hmrc"), JsonObject(emptyMap()))),
                    UkReliefSetting.TRANSFERS to JsonPrimitive("aviva"),
                ),
            )
        assertEquals(UkReliefSetting(setOf("hmrc")), UkReliefSetting.fromJson(odd))
    }

    @Test
    fun savingChangesOnlyTheEditedFields() {
        assertNull(UkReliefSetting.edited(UkReliefSetting(setOf("hl")), null, null, null))
        assertEquals(UkReliefSetting(straightAway = true), UkReliefSetting.edited(null, null, null, true))
        val synced = UkReliefSetting(setOf("hl"), setOf("aviva", "lg"), true)
        assertEquals(UkReliefSetting(setOf("hl"), setOf("aviva", "lg"), false), UkReliefSetting.edited(synced, null, null, false))
        assertEquals(UkReliefSetting(emptySet(), setOf("aviva"), true), UkReliefSetting.edited(synced, emptySet(), setOf("aviva"), null))
    }

    @Test
    fun theReliefSettingIsOneTandemRecord(): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertNull(store.ukPensionRelief().first())
                store.save(UkReliefSetting(transfers = setOf("aviva")))
                assertEquals(UkReliefSetting(transfers = setOf("aviva")), store.ukPensionRelief().first())
                store.save(UkReliefSetting(setOf("hl"), setOf("aviva"), true))
                assertEquals(UkReliefSetting(setOf("hl"), setOf("aviva"), true), store.ukPensionRelief().first())
            } finally {
                database.close()
            }
        }

    @Test
    fun payeesSortByNameWithNumbersInOrder() {
        val names = listOf("provider 10", "Provider 2", "Provider 02b", "Aviva", "provider", "Provider 3", "HMRC")
        val sorted = listOf("Aviva", "HMRC", "provider", "Provider 2", "Provider 02b", "Provider 3", "provider 10")
        assertEquals(sorted, names.sortedWith(::naturalCompare))
        assertEquals(0, naturalCompare("Provider 2", "provider 2"))
        val profiles = listOf(RetirementProfile(Sipp.id, accountIds = listOf("sipp")))
        val movements = mapOf("sipp" to names.map { AccountMovement("2026-05-01", 100, it, payeeId = it) })
        assertEquals(sorted, UkPensionPayees.depositPayees(profiles, movements).values.toList())
    }

    @Test
    fun payeesWithOtherDigitsStillSortConsistently() {
        val samples = listOf("100", "b", "\uFF11a", "\u0661\u0662", "2", "Provider 10", "Provider \uFF12", "a\u0663", "", "02")
        samples.forEach { x ->
            samples.forEach { y ->
                assertEquals(-naturalCompare(y, x).sign, naturalCompare(x, y).sign, "$x vs $y")
                samples.forEach { z ->
                    if (naturalCompare(x, y) <= 0 && naturalCompare(y, z) <= 0) assertTrue(naturalCompare(x, z) <= 0, "$x, $y, $z")
                }
            }
        }
        val many = (1..40).map { i -> samples[i % samples.size] + i }
        assertEquals(40, many.sortedWith(::naturalCompare).size)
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
                "sipp" to listOf(AccountMovement("2026-05-01", 8_000, otherAccountId = "current"), relief("2026-06-22")),
            )
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val years = RetirementContributions.acrossAccounts(UkPension, listOf("work", "sipp"), movements, planAccounts, payees)
        val room = RetirementRoom.forYear(UkPension, profiles.first(), 2026, years, 2026)
        assertEquals(23_000, room.yoursMinor)
        assertEquals(5_977_000, room.roomMinor)
    }
}
