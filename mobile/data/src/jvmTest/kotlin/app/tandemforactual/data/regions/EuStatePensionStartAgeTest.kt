package app.tandemforactual.data.regions

import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.regions.global.pension.PublicPension
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class EuStatePensionStartAgeTest {
    private val eu = PublicPensions.byId("eu-state-pension")!!

    @Test
    fun anEnteredStartAgeMustBeOneAnEuStateCanPay() {
        assertEquals(55 to 80, PublicPension.MIN_ENTERED_START_AGE to PublicPension.MAX_ENTERED_START_AGE)
        listOf(0, 1, 12, 54, 81, 99).forEach { assertFalse(eu.acceptsStartAge(it), "age $it") }
        listOf(55, 57, 60, 67, 70, 80).forEach { assertTrue(eu.acceptsStartAge(it), "age $it") }
    }

    @Test
    fun aSavedOrSyncedEstimateWithAnAgeOutOfRangeIsIgnored() {
        listOf(12, 99).forEach { assertNull(PensionEstimate.fromJson(eu.id, PensionEstimate(eu.id, 50_000, it).toJson())) }
        assertEquals(PensionEstimate(eu.id, 50_000, 60), PensionEstimate.fromJson(eu.id, PensionEstimate(eu.id, 50_000, 60).toJson()))
        assertNull(PensionEstimate.fromJson(eu.id, JsonObject(mapOf("monthlyMinor" to JsonPrimitive(50_000)))))
        assertEquals(PensionEstimate("gone", 50_000, 12), PensionEstimate.fromJson("gone", PensionEstimate("gone", 50_000, 12).toJson()))
    }

    @Test
    fun pensionsWithOfferedAgesAcceptThem() {
        assertTrue(PublicPensions.byId(SocialSecurity.ID)!!.acceptsStartAge(62))
        assertTrue(PublicPensions.byId("in-eps-pension")!!.acceptsStartAge(50))
    }
}
