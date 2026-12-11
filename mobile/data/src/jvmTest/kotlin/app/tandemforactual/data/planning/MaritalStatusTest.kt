package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.LimitReason
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.us.retirement.dcfsa.DependentCareFsa
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class MaritalStatusTest {
    @Test
    fun dependentCareIsHalvedOnlyForMarriedFilingSeparately() {
        assertEquals(750_000, DependentCareFsa.allowance(2026, 40))
        assertEquals(750_000, DependentCareFsa.allowance(2026, 40, status = MaritalStatus.SINGLE))
        assertEquals(750_000, DependentCareFsa.allowance(2026, 40, status = MaritalStatus.MARRIED))
        assertEquals(375_000, DependentCareFsa.allowance(2026, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(375_000, DependentCareFsa.allowance(2027, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(250_000, DependentCareFsa.allowance(2025, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(500_000, DependentCareFsa.allowance(2025, 40, status = MaritalStatus.MARRIED))
        assertEquals(
            LimitChange(375_000, LimitReason.HALVED_MARRIED_SEPARATELY),
            DependentCareFsa.limitChange(2026, false, MaritalStatus.MARRIED_SEPARATELY),
        )
        assertNull(DependentCareFsa.limitChange(2026, false, MaritalStatus.MARRIED))
        assertNull(DependentCareFsa.limitChange(2026, false, null))
    }

    @Test
    fun aMarriedCoupleSharesOneHsaFamilyLimitButKeepsTheirOwnCatchUps() {
        assertEquals(875_000, Hsa.allowance(2026, 40, family = true, status = MaritalStatus.SINGLE))
        assertEquals(437_500, Hsa.allowance(2026, 40, family = true, status = MaritalStatus.MARRIED))
        assertEquals(437_500, Hsa.allowance(2026, 40, family = true, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(712_500, Hsa.allowance(2026, 56, family = true, status = MaritalStatus.MARRIED, sharePercent = 70))
        assertEquals(450_000, Hsa.allowance(2027, 40, family = true, status = MaritalStatus.MARRIED))
        assertEquals(900_000, Hsa.allowance(2027, 40, family = true, status = MaritalStatus.MARRIED, sharePercent = 150))
        assertEquals(100_000, Hsa.allowance(2027, 60, family = true, status = MaritalStatus.MARRIED, sharePercent = -5))
        assertEquals(440_000, Hsa.allowance(2026, 40, status = MaritalStatus.MARRIED))
        assertEquals(LimitChange(612_500, LimitReason.SHARED_WITH_SPOUSE), Hsa.limitChange(2026, true, MaritalStatus.MARRIED, 70))
        assertNull(Hsa.limitChange(2026, false, MaritalStatus.MARRIED))
        assertNull(Hsa.limitChange(2026, true, MaritalStatus.SINGLE))
    }

    @Test
    fun ruerupDoublesForACoupleAssessedJointly() {
        assertEquals(6_165_200, Ruerup.allowance(2026, 40, status = MaritalStatus.MARRIED))
        assertEquals(5_305_600, Ruerup.allowance(2023, 40, status = MaritalStatus.MARRIED))
        assertEquals(3_082_600, Ruerup.allowance(2026, 40, status = MaritalStatus.SINGLE))
        assertEquals(3_082_600, Ruerup.allowance(2026, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(LimitChange(6_165_200, LimitReason.DOUBLED_MARRIED), Ruerup.limitChange(2027, false, MaritalStatus.MARRIED))
        assertEquals(false, Ruerup.limitFor(2027).published)
    }

    @Test
    fun riesterFollowsTheReformFrom2027() {
        assertEquals(210_000, Riester.allowance(2026, 40, status = MaritalStatus.MARRIED))
        assertEquals(234_000, Riester.allowance(2027, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(6_000, Riester.spouseMinimumMinor(2026))
        assertEquals(12_000, Riester.spouseMinimumMinor(2027))
    }

    @Test
    fun newly2027LimitsArePublished() {
        assertEquals(2_000_000, Isa.allowance(2027, 30))
        assertEquals(400_000, Lisa.allowance(2027, 30))
        assertEquals(6_000_000, UkPension.allowance(2027, 50))
        assertEquals(1_000_000, UkPension.moneyPurchaseAllowance(2027))
        assertEquals(true, Isa.limitFor(2027).published)
    }

    @Test
    fun plansWithoutHouseholdRulesIgnoreMaritalStatus() {
        assertEquals(2_450_000, K401.allowance(2026, 40, status = MaritalStatus.MARRIED_SEPARATELY))
        assertEquals(860_000, Ira.allowance(2026, 50, status = MaritalStatus.MARRIED))
        assertNull(Ira.limitChange(2026, false, MaritalStatus.MARRIED))
    }

    @Test
    fun aProfileAppliesMaritalStatusUnlessALimitWasEnteredByHand() {
        val hsa = RetirementProfile(Hsa.id, birthYear = 1970, family = true, familySharePercent = 60)
        assertEquals(60, hsa.sharePercent)
        assertEquals(625_000, hsa.allowance(Hsa, 2026, MaritalStatus.MARRIED))
        assertEquals(975_000, hsa.allowance(Hsa, 2026))
        assertEquals(LimitChange(525_000, LimitReason.SHARED_WITH_SPOUSE), hsa.limitChange(Hsa, 2026, MaritalStatus.MARRIED))
        val even = RetirementProfile(Hsa.id, family = true)
        assertEquals(50, even.sharePercent)
        assertEquals(437_500, even.allowance(Hsa, 2026, MaritalStatus.MARRIED))
        val custom = even.copy(limitOverrides = mapOf(2026 to 800_000L))
        assertEquals(800_000, custom.allowance(Hsa, 2026, MaritalStatus.MARRIED))
        assertEquals(437_500, custom.publishedAllowance(Hsa, 2026, MaritalStatus.MARRIED))
        val dcfsa = RetirementProfile(DependentCareFsa.id)
        val room = RetirementRoom.forYear(DependentCareFsa, dcfsa, 2026, emptyMap(), 2026, MaritalStatus.MARRIED_SEPARATELY)
        assertEquals(375_000, room.allowanceMinor)
        assertEquals(750_000, RetirementRoom.forYear(DependentCareFsa, dcfsa, 2026, emptyMap(), 2026).allowanceMinor)
    }

    @Test
    fun theFamilyShareIsSavedWithTheProfile() {
        val profile = RetirementProfile(Hsa.id, family = true, familySharePercent = 70)
        assertEquals(JsonPrimitive(70), profile.toJson()["familySharePercent"])
        assertEquals(profile, RetirementProfile.fromJson(Hsa.id, profile.toJson()))
        assertNull(RetirementProfile(Hsa.id).toJson()["familySharePercent"])
        val tooMuch = JsonObject(mapOf("familySharePercent" to JsonPrimitive(150)))
        assertEquals(100, RetirementProfile.fromJson(Hsa.id, tooMuch).familySharePercent)
    }

    @Test
    fun theStatusIsOneRecordSharedByEveryPlan(): Unit =
        runBlocking {
            assertNull(MaritalStatusRecord.fromJson(JsonObject(emptyMap())))
            assertNull(MaritalStatusRecord.fromJson(JsonObject(mapOf(MaritalStatusRecord.FIELD to JsonPrimitive("WIDOWED")))))
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertNull(store.maritalStatus().first())
                store.save(MaritalStatus.MARRIED_SEPARATELY)
                assertEquals(MaritalStatus.MARRIED_SEPARATELY, store.maritalStatus().first())
                store.save(MaritalStatus.MARRIED)
                assertEquals(MaritalStatus.MARRIED, store.maritalStatus().first())
                assertEquals(
                    JsonPrimitive("MARRIED"),
                    store.find(MaritalStatusRecord.ID)?.get(MaritalStatusRecord.FIELD),
                )
            } finally {
                database.close()
            }
        }
}
