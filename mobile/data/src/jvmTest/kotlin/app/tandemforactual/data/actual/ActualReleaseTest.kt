package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

class ActualReleaseTest {
    @Test
    fun aServerVersionPicksTheRulesOfTheReleaseItRuns() {
        assertEquals(ActualRelease.ACTUAL_26_11, ActualRelease.of("26.11.0"))
        assertEquals(ActualRelease.ACTUAL_26_11, ActualRelease.of("26.11.3"))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of("26.12.0"))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of("26.12.0-nightly"))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of("27.1.0"))
    }

    @Test
    fun anOlderServerGetsTheOldestRulesAndAnUnknownOneTheNewest() {
        assertEquals(ActualRelease.ACTUAL_26_11, ActualRelease.of("26.10.0"))
        assertEquals(ActualRelease.ACTUAL_26_11, ActualRelease.of("25.12.0"))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of(null))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of("26"))
        assertEquals(ActualRelease.ACTUAL_26_12, ActualRelease.of("dev"))
    }

    @Test
    fun theGrammarFollowsTheRelease() {
        val weekly = "#template average 4 weeks on Friday"
        assertEquals("weeklyAverage", goalTemplatesFromNote(weekly, ActualRelease.ACTUAL_26_12).single().type)
        assertEquals("error", goalTemplatesFromNote(weekly, ActualRelease.ACTUAL_26_11).single().type)
        val negative = "#template -100 by 2027-01"
        assertEquals("error", goalTemplatesFromNote(negative, ActualRelease.ACTUAL_26_12).single().type)
        assertEquals(-100.0, goalTemplatesFromNote(negative, ActualRelease.ACTUAL_26_11).single().amount)
    }
}
