package app.tandemforactual.data.regions

import app.tandemforactual.data.regions.global.pension.PublicPension
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EuStatePensionStartAgeTest {
    private val eu = PublicPensions.byId("eu-state-pension")!!

    @Test
    fun anEnteredStartAgeMustBeOneAnEuStateCanPay() {
        assertEquals(55 to 80, PublicPension.MIN_ENTERED_START_AGE to PublicPension.MAX_ENTERED_START_AGE)
        listOf(0, 1, 12, 54, 81, 99).forEach { assertFalse(eu.acceptsStartAge(it), "age $it") }
        listOf(55, 57, 60, 67, 70, 80).forEach { assertTrue(eu.acceptsStartAge(it), "age $it") }
    }

    @Test
    fun pensionsWithOfferedAgesAcceptThem() {
        assertTrue(PublicPensions.byId(SocialSecurity.ID)!!.acceptsStartAge(62))
        assertTrue(PublicPensions.byId("in-eps-pension")!!.acceptsStartAge(50))
    }
}
