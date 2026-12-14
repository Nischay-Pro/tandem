package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.nonconcessional.BringForward
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuSuperCapsTest {
    private fun bands(
        year: Int,
        vararg balances: Long,
    ) = balances.map { AuSuperNonConcessional.bringForward(year, it) }

    @Test
    fun transferBalanceCapFollowsTheYearItAppliesFrom() {
        assertEquals(
            listOf(160_000_000L, 160_000_000L, 160_000_000L, 170_000_000L, 170_000_000L, 190_000_000L, 190_000_000L),
            listOf(2010, 2017, 2020, 2021, 2022, 2023, 2024).map(AuSuperNonConcessional::transferBalanceCap),
        )
        assertEquals(200_000_000, AuSuperNonConcessional.transferBalanceCap(2025))
        assertEquals(210_000_000, AuSuperNonConcessional.transferBalanceCap(2026))
        assertEquals(210_000_000, AuSuperNonConcessional.transferBalanceCap(2030))
    }

    @Test
    fun capsForEachYear() {
        assertEquals(listOf(3_000_000L, 3_000_000L, 3_250_000L), (2024..2026).map { AuSuper.limitFor(it).limit.standardMinor })
        assertEquals(
            listOf(12_000_000L, 12_000_000L, 13_000_000L),
            (2024..2026).map { AuSuperNonConcessional.limitFor(it).limit.standardMinor },
        )
    }

    @Test
    fun bringForwardBandsFor2025To26() {
        val three = BringForward.THREE_YEARS
        val two = BringForward.TWO_YEARS
        val none = BringForward.NONE
        val nil = BringForward.NIL_CAP
        assertEquals(listOf(three, two, two), bands(2025, 175_999_999, 176_000_000, 176_000_001))
        assertEquals(listOf(two, none, none), bands(2025, 187_999_999, 188_000_000, 188_000_001))
        assertEquals(listOf(none, nil, nil), bands(2025, 199_999_999, 200_000_000, 200_000_001))
        assertEquals(three, AuSuperNonConcessional.bringForward(2025, 0))
        assertEquals(36_000_000, AuSuperNonConcessional.bringForwardCap(2025, 175_999_999))
        assertEquals(24_000_000, AuSuperNonConcessional.bringForwardCap(2025, 176_000_000))
        assertEquals(12_000_000, AuSuperNonConcessional.bringForwardCap(2025, 188_000_000))
        assertEquals(0, AuSuperNonConcessional.bringForwardCap(2025, 200_000_000))
    }

    @Test
    fun bringForwardBandsFor2026To27() {
        val three = BringForward.THREE_YEARS
        val two = BringForward.TWO_YEARS
        val none = BringForward.NONE
        val nil = BringForward.NIL_CAP
        assertEquals(listOf(three, two, two), bands(2026, 183_999_999, 184_000_000, 184_000_001))
        assertEquals(listOf(two, none, none), bands(2026, 196_999_999, 197_000_000, 197_000_001))
        assertEquals(listOf(none, nil, nil), bands(2026, 209_999_999, 210_000_000, 210_000_001))
        assertEquals(39_000_000, AuSuperNonConcessional.bringForwardCap(2026, 183_999_999))
        assertEquals(26_000_000, AuSuperNonConcessional.bringForwardCap(2026, 184_000_000))
        assertEquals(13_000_000, AuSuperNonConcessional.bringForwardCap(2026, 197_000_000))
        assertEquals(0, AuSuperNonConcessional.bringForwardCap(2026, 210_000_000))
        assertEquals(BringForward.THREE_YEARS, AuSuperNonConcessional.bringForward(2026, 183_999_999, age = 75))
        assertEquals(BringForward.NIL_CAP, AuSuperNonConcessional.bringForward(2026, 183_999_999, age = 76))
        assertEquals(0, AuSuperNonConcessional.bringForwardCap(2026, 183_999_999, age = 76))
    }

    @Test
    fun bringForwardBandsFor2024To25() {
        val three = BringForward.THREE_YEARS
        val two = BringForward.TWO_YEARS
        val none = BringForward.NONE
        val nil = BringForward.NIL_CAP
        assertEquals(listOf(three, two, two), bands(2024, 165_999_999, 166_000_000, 166_000_001))
        assertEquals(listOf(two, none, none), bands(2024, 177_999_999, 178_000_000, 178_000_001))
        assertEquals(listOf(none, nil, nil), bands(2024, 189_999_999, 190_000_000, 190_000_001))
    }

    @Test
    fun carryForwardNeedsABalanceUnder500000() {
        assertTrue(AuSuper.canCarryForward(49_999_999))
        assertFalse(AuSuper.canCarryForward(50_000_000))
        assertFalse(AuSuper.canCarryForward(50_000_001))
        val carried = RetirementProfile(AuSuper.id, roomStart = RoomStart(2026, 1_000_000))
        val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))

        fun room(balance: Long?) = RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026, superYear = figures(balance, 400_000))
        val withCarry = PlanYearRoom(4_250_000, 400_000, 500_000, 3_350_000, carriesForward = true)
        assertEquals(withCarry, room(null))
        assertEquals(withCarry, room(49_999_999))
        val withoutCarry = PlanYearRoom(3_250_000, 400_000, 500_000, 2_350_000)
        assertEquals(withoutCarry, room(50_000_000))
        assertEquals(withoutCarry, room(50_000_001))
        val noFigures = RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026)
        assertEquals(PlanYearRoom(4_250_000, 0, 500_000, 3_750_000, carriesForward = true), noFigures)
    }

    private fun figures(
        balance: Long?,
        claim: Long?,
        personal: Long = 1_000_000,
    ) = SuperYear(balance?.let { SuperBalance(it, entered = false) }, personal, claim)

    @Test
    fun nonConcessionalCapIsNilFromTheTransferBalanceCap() {
        val profile = RetirementProfile(AuSuperNonConcessional.id)
        val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))

        fun room(balance: Long?) =
            RetirementRoom.forYear(AuSuperNonConcessional, profile, 2026, years, 2026, superYear = figures(balance, 400_000))
        assertEquals(PlanYearRoom(13_000_000, 600_000, 500_000, 12_400_000), room(null))
        assertEquals(PlanYearRoom(13_000_000, 600_000, 500_000, 12_400_000), room(209_999_999))
        assertEquals(PlanYearRoom(0, 600_000, 500_000, 0), room(210_000_000))
        assertEquals(PlanYearRoom(0, 600_000, 500_000, 0), room(210_000_001))
        val noFigures = RetirementRoom.forYear(AuSuperNonConcessional, profile, 2026, years, 2026)
        assertEquals(PlanYearRoom(13_000_000, 1_000_000, 500_000, 12_000_000), noFigures)
        val entered = profile.copy(limitOverrides = mapOf(2026 to 5_000_000L))
        assertEquals(
            PlanYearRoom(5_000_000, 600_000, 500_000, 4_400_000),
            RetirementRoom.forYear(AuSuperNonConcessional, entered, 2026, years, 2026, superYear = figures(210_000_000, 400_000)),
        )
    }

    private val paidIn = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 300_000))

    private fun claimed(amount: Long?): Pair<PlanYearRoom, PlanYearRoom> {
        val superYear = figures(null, amount)
        val nonConcessional = RetirementProfile(AuSuperNonConcessional.id)
        return RetirementRoom.forYear(AuSuper, RetirementProfile(AuSuper.id), 2026, paidIn, 2026, superYear = superYear) to
            RetirementRoom.forYear(AuSuperNonConcessional, nonConcessional, 2026, paidIn, 2026, superYear = superYear)
    }

    @Test
    fun aDeductionClaimMovesPersonalContributionsToTheConcessionalCap() {
        val none = PlanYearRoom(3_250_000, 0, 300_000, 2_950_000) to PlanYearRoom(13_000_000, 1_000_000, 300_000, 12_000_000)
        assertEquals(none, claimed(null))
        val full = PlanYearRoom(3_250_000, 1_000_000, 300_000, 1_950_000) to PlanYearRoom(13_000_000, 0, 300_000, 13_000_000)
        assertEquals(full, claimed(1_000_000))
        assertEquals(full, claimed(1_500_000))
        val partial = PlanYearRoom(3_250_000, 250_000, 300_000, 2_700_000) to PlanYearRoom(13_000_000, 750_000, 300_000, 12_250_000)
        assertEquals(partial, claimed(250_000))
        assertEquals(0, figures(null, 500_000, personal = -100).claimedMinor)
    }

    private val employerInA = AccountMovement("2026-08-01", 2_600_000, payee = "Employer")
    private val personalInB = AccountMovement("2026-09-01", 2_000_000, payee = "Top up")

    @Test
    fun aClaimCountsOnceWhicheverPlanLinksTheAccounts() {
        val profiles =
            listOf(
                RetirementProfile(AuSuper.id, accountIds = listOf("a"), deductionClaims = mapOf(2026 to 1_000_000L)),
                RetirementProfile(AuSuperNonConcessional.id, accountIds = listOf("b"), deductionClaims = mapOf(2026 to 1_000_000L)),
            )
        val movements = mapOf("a" to listOf(employerInA), "b" to listOf(personalInB))
        assertEquals(2_000_000, SuperYear.personal(2026, profiles, movements))
        val superYear = SuperYear(null, SuperYear.personal(2026, profiles, movements), SuperYear.claim(2026, profiles))
        val inA = RetirementContributions.byPlanYear(AuSuper, listOf(employerInA), emptyMap())
        val inB = RetirementContributions.byPlanYear(AuSuperNonConcessional, listOf(personalInB), emptyMap())
        assertEquals(
            PlanYearRoom(3_250_000, 1_000_000, 2_600_000, 0),
            RetirementRoom.forYear(AuSuper, profiles[0], 2026, inA, 2026, superYear = superYear),
        )
        assertEquals(
            PlanYearRoom(13_000_000, 1_000_000, 0, 12_000_000),
            RetirementRoom.forYear(AuSuperNonConcessional, profiles[1], 2026, inB, 2026, superYear = superYear),
        )
    }

    @Test
    fun theNonConcessionalCardCountsOnlyItsOwnAccounts() {
        val unrecognisedEmployer = AccountMovement("2026-08-01", 2_600_000, payee = "SG contribution")
        val profiles =
            listOf(
                RetirementProfile(AuSuper.id, accountIds = listOf("a")),
                RetirementProfile(AuSuperNonConcessional.id, accountIds = listOf("b")),
            )
        val movements = mapOf("a" to listOf(unrecognisedEmployer), "b" to listOf(personalInB))
        val superYear = SuperYear(null, SuperYear.personal(2026, profiles, movements), SuperYear.claim(2026, profiles))
        assertEquals(4_600_000, superYear.personalMinor)
        val inB = RetirementContributions.byPlanYear(AuSuperNonConcessional, listOf(personalInB), emptyMap())

        fun room(year: SuperYear) = RetirementRoom.forYear(AuSuperNonConcessional, profiles[1], 2026, inB, 2026, superYear = year)
        assertEquals(PlanYearRoom(13_000_000, 2_000_000, 0, 11_000_000), room(superYear))
        assertEquals(PlanYearRoom(13_000_000, 1_600_000, 0, 11_400_000), room(superYear.copy(claimMinor = 3_000_000)))
    }

    @Test
    fun aClaimCoveredByAnotherAccountLeavesTheCardsOwnContributions() {
        val inA = listOf(AccountMovement("2026-08-01", 1_000_000, payee = "Top up"), employerInA.copy(amountMinor = 1_500_000))
        val profiles =
            listOf(
                RetirementProfile(AuSuper.id, accountIds = listOf("a"), deductionClaims = mapOf(2026 to 1_000_000L)),
                RetirementProfile(AuSuperNonConcessional.id, accountIds = listOf("b")),
            )
        val movements = mapOf("a" to inA, "b" to listOf(personalInB))
        val superYear = SuperYear(null, SuperYear.personal(2026, profiles, movements), SuperYear.claim(2026, profiles))
        val concessional = RetirementContributions.byPlanYear(AuSuper, inA, emptyMap())
        val nonConcessional = RetirementContributions.byPlanYear(AuSuperNonConcessional, listOf(personalInB), emptyMap())
        assertEquals(
            PlanYearRoom(3_250_000, 1_000_000, 1_500_000, 750_000),
            RetirementRoom.forYear(AuSuper, profiles[0], 2026, concessional, 2026, superYear = superYear),
        )
        assertEquals(
            PlanYearRoom(13_000_000, 2_000_000, 0, 11_000_000),
            RetirementRoom.forYear(AuSuperNonConcessional, profiles[1], 2026, nonConcessional, 2026, superYear = superYear),
        )
    }

    @Test
    fun personalContributionsCoverEverySuperAccountOnce() {
        val inA = AccountMovement("2026-08-01", 500_000, payee = "Top up")
        val profiles =
            listOf(
                RetirementProfile(AuSuper.id, accountIds = listOf("a", "b")),
                RetirementProfile(AuSuperNonConcessional.id, accountIds = listOf("b"), deductionClaims = mapOf(2026 to 2_000_000L)),
                RetirementProfile(Ira.id, accountIds = listOf("c"), deductionClaims = mapOf(2026 to 1L)),
            )
        val movements =
            mapOf(
                "a" to listOf(inA, AccountMovement("2026-10-01", -300_000, otherAccountId = "b")),
                "b" to listOf(personalInB, AccountMovement("2026-10-01", 300_000, otherAccountId = "a")),
                "c" to listOf(AccountMovement("2026-08-01", 900_000)),
            )
        val superYear = SuperYear(null, SuperYear.personal(2026, profiles, movements), SuperYear.claim(2026, profiles))
        assertEquals(SuperYear(null, 2_500_000, 2_000_000), superYear)
        assertEquals(2_000_000, superYear.claimedMinor)
        assertEquals(0, SuperYear.personal(2025, profiles, movements))
        assertNull(SuperYear.claim(2025, profiles))
        assertNull(SuperYear.claim(2026, profiles.takeLast(1)))
    }

    @Test
    fun otherPlansKeepTheirOwnSplit() {
        val years = mapOf(2026 to YearMovements(ownMinor = 100_000))
        assertEquals(PlanYearRoom(750_000, 100_000, 0, 650_000), RetirementRoom.forYear(Ira, RetirementProfile(Ira.id), 2026, years, 2026))
        assertEquals(100_000L to 0L, RetirementRoom.split(AuSuper, years.getValue(2026)))
    }

    private val accountA =
        listOf(
            AccountMovement("2026-05-01", 1_000_000),
            AccountMovement("2026-06-30", 200_000),
            AccountMovement("2026-07-01", 300_000),
            AccountMovement("2026-09-01", 500_000),
        )
    private val accountB = listOf(AccountMovement("2026-01-10", 4_000_000), AccountMovement("2026-08-01", 1_000_000))
    private val linked =
        listOf(
            RetirementProfile(AuSuper.id, accountIds = listOf("a")),
            RetirementProfile(AuSuperNonConcessional.id, accountIds = listOf("a", "b")),
            RetirementProfile(Ira.id, accountIds = listOf("c")),
        )

    private val noRates = ConversionRates(emptyMap(), emptyList())

    private fun balance(
        profiles: List<RetirementProfile> = linked,
        balances: Map<String, Long?> = mapOf("a" to 10_000_000L, "b" to 5_000_000L),
        movements: Map<String, List<AccountMovement>> = mapOf("a" to accountA, "b" to accountB),
        startDates: Map<String, String> = mapOf("a" to "2026-05-01", "b" to "2026-01-10"),
    ) = SuperBalance.forYear(2026, profiles, balances, movements, startDates, noRates)

    @Test
    fun totalSuperBalanceIsTheLinkedAccountsBalanceOnThe30JuneBefore() {
        assertEquals("2026-06-30", SuperBalance.dateFor(2026))
        assertEquals(SuperBalance(13_200_000, entered = false), balance())
        assertTrue(SuperBalance.isSuper(AuSuper.id))
        assertTrue(SuperBalance.isSuper(AuSuperNonConcessional.id))
        assertFalse(SuperBalance.isSuper(Ira.id))
    }

    @Test
    fun anEnteredBalanceWinsOverTheAccounts() {
        val entered =
            linked.map { if (it.planId == AuSuperNonConcessional.id) it.copy(superBalance = RoomStart(2026, 150_000_000)) else it }
        assertEquals(SuperBalance(150_000_000, entered = true), balance(entered))
        assertEquals(SuperBalance(150_000_000, entered = true), balance(entered, balances = emptyMap()))
        val otherYear = linked.map { it.copy(superBalance = RoomStart(2025, 150_000_000)) }
        assertEquals(SuperBalance(13_200_000, entered = false), balance(otherYear))
        val onIra = linked.map { if (it.planId == Ira.id) it.copy(superBalance = RoomStart(2026, 1)) else it }
        assertEquals(SuperBalance(13_200_000, entered = false), balance(onIra))
    }

    @Test
    fun aMissingBalanceIsUnknownRatherThanZero() {
        assertNull(balance(startDates = mapOf("a" to "2026-05-01", "b" to "2026-07-01")))
        assertNull(balance(startDates = mapOf("a" to "2026-05-01")))
        assertNull(balance(balances = mapOf("a" to null, "b" to 5_000_000L)))
        assertNull(balance(profiles = listOf(RetirementProfile(AuSuper.id), RetirementProfile(Ira.id, accountIds = listOf("c")))))
        assertNull(balance(profiles = emptyList()))
    }

    @Test
    fun aStartingBalanceAloneMakesTheBalanceKnown() {
        val afterOnly = mapOf("a" to accountA, "b" to listOf(AccountMovement("2026-08-01", 1_000_000)))
        assertEquals(SuperBalance(13_200_000, entered = false), balance(movements = afterOnly))
        assertEquals(SuperBalance(13_200_000, entered = false), balance(startDates = mapOf("a" to "2026-05-01", "b" to "2026-06-30")))
        assertNull(SuperBalance.entered(2026, linked))
    }

    @Test
    fun aBalanceInAnotherCurrencyUsesTheRateOnThatDay() {
        val rates = listOf(ExchangeRate("USD", "AUD", "1.5", "2026-06-01"), ExchangeRate("USD", "AUD", "2", "2026-08-01"))
        assertEquals(13_800_000, SuperBalance.balanceOn("2026-06-30", 10_000_000, accountA, "USD", rates))
        assertEquals(9_200_000, SuperBalance.balanceOn("2026-06-30", 10_000_000, accountA, "AUD", rates))
        assertEquals(9_200_000, SuperBalance.balanceOn("2026-06-30", 10_000_000, accountA, null, emptyList()))
        assertNull(SuperBalance.balanceOn("2026-06-30", 10_000_000, accountA, "USD", emptyList()))
        val balances = mapOf("a" to 10_000_000L, "b" to 5_000_000L)
        val movements = mapOf("a" to accountA, "b" to accountB)
        val starts = mapOf("a" to "2026-05-01", "b" to "2026-01-10")
        val converted = SuperBalance.forYear(2026, linked, balances, movements, starts, ConversionRates(mapOf("b" to "USD"), rates))
        assertEquals(SuperBalance(15_200_000, entered = false), converted)
    }

    @Test
    fun anEnteredBalanceIsSaved() {
        val claims = mapOf(2025 to 1L, 2026 to 500_000L)
        val profile = RetirementProfile(AuSuper.id, superBalance = RoomStart(2026, 12_345_600), deductionClaims = claims)
        assertEquals(profile, RetirementProfile.fromJson(AuSuper.id, profile.toJson()))
        val empty = RetirementProfile.fromJson(AuSuper.id, RetirementProfile(AuSuper.id).toJson())
        assertNull(empty.superBalance)
        assertEquals(emptyMap(), empty.deductionClaims)
    }
}
