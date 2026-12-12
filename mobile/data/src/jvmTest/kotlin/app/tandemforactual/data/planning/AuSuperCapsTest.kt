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
        val carried = RetirementProfile(AuSuper.id, roomStart = RoomStart(2026, 1_000_000), deductionClaim = RoomStart(2026, 400_000))
        val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))
        val withCarry = PlanYearRoom(4_250_000, 400_000, 500_000, 3_350_000, carriesForward = true, personalMinor = 1_000_000)
        assertEquals(withCarry, RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026))
        assertEquals(withCarry, RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026, superBalance = 49_999_999))
        val withoutCarry = PlanYearRoom(3_250_000, 400_000, 500_000, 2_350_000, personalMinor = 1_000_000)
        assertEquals(withoutCarry, RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026, superBalance = 50_000_000))
        assertEquals(withoutCarry, RetirementRoom.forYear(AuSuper, carried, 2026, years, 2026, superBalance = 50_000_001))
    }

    @Test
    fun nonConcessionalCapIsNilFromTheTransferBalanceCap() {
        val profile = RetirementProfile(AuSuperNonConcessional.id, deductionClaim = RoomStart(2026, 400_000))
        val years = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 500_000))

        fun room(balance: Long?) = RetirementRoom.forYear(AuSuperNonConcessional, profile, 2026, years, 2026, superBalance = balance)
        assertEquals(PlanYearRoom(13_000_000, 600_000, 500_000, 12_400_000, personalMinor = 1_000_000), room(null))
        assertEquals(PlanYearRoom(13_000_000, 600_000, 500_000, 12_400_000, personalMinor = 1_000_000), room(209_999_999))
        assertEquals(PlanYearRoom(0, 600_000, 500_000, 0, personalMinor = 1_000_000), room(210_000_000))
        assertEquals(PlanYearRoom(0, 600_000, 500_000, 0, personalMinor = 1_000_000), room(210_000_001))
        val entered = profile.copy(limitOverrides = mapOf(2026 to 5_000_000L))
        assertEquals(
            PlanYearRoom(5_000_000, 600_000, 500_000, 4_400_000, personalMinor = 1_000_000),
            RetirementRoom.forYear(AuSuperNonConcessional, entered, 2026, years, 2026, superBalance = 210_000_000),
        )
    }

    private val paidIn = mapOf(2026 to YearMovements(ownMinor = 1_000_000, employerMinor = 300_000))

    private fun claimed(
        amount: Long?,
        year: Int = 2026,
    ): Pair<PlanYearRoom, PlanYearRoom> {
        val claim = amount?.let { RoomStart(year, it) }
        val concessional = RetirementProfile(AuSuper.id, deductionClaim = claim)
        val nonConcessional = RetirementProfile(AuSuperNonConcessional.id, deductionClaim = claim)
        return RetirementRoom.forYear(AuSuper, concessional, 2026, paidIn, 2026) to
            RetirementRoom.forYear(AuSuperNonConcessional, nonConcessional, 2026, paidIn, 2026)
    }

    @Test
    fun aDeductionClaimMovesPersonalContributionsToTheConcessionalCap() {
        val none =
            PlanYearRoom(3_250_000, 0, 300_000, 2_950_000, personalMinor = 1_000_000) to
                PlanYearRoom(13_000_000, 1_000_000, 300_000, 12_000_000, personalMinor = 1_000_000)
        assertEquals(none, claimed(null))
        assertEquals(none, claimed(250_000, year = 2025))
        val full =
            PlanYearRoom(3_250_000, 1_000_000, 300_000, 1_950_000, personalMinor = 1_000_000) to
                PlanYearRoom(13_000_000, 0, 300_000, 13_000_000, personalMinor = 1_000_000)
        assertEquals(full, claimed(1_000_000))
        assertEquals(full, claimed(1_500_000))
        val partial =
            PlanYearRoom(3_250_000, 250_000, 300_000, 2_700_000, personalMinor = 1_000_000) to
                PlanYearRoom(13_000_000, 750_000, 300_000, 12_250_000, personalMinor = 1_000_000)
        assertEquals(partial, claimed(250_000))
    }

    @Test
    fun aDeductionClaimLeavesOtherPlansAlone() {
        val ira = RetirementProfile(Ira.id, deductionClaim = RoomStart(2026, 50_000))
        val years = mapOf(2026 to YearMovements(ownMinor = 100_000))
        assertEquals(PlanYearRoom(750_000, 100_000, 0, 650_000), RetirementRoom.forYear(Ira, ira, 2026, years, 2026))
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
        val profile = RetirementProfile(AuSuper.id, superBalance = RoomStart(2026, 12_345_600), deductionClaim = RoomStart(2026, 500_000))
        assertEquals(profile, RetirementProfile.fromJson(AuSuper.id, profile.toJson()))
        val empty = RetirementProfile.fromJson(AuSuper.id, RetirementProfile(AuSuper.id).toJson())
        assertNull(empty.superBalance)
        assertNull(empty.deductionClaim)
    }
}
