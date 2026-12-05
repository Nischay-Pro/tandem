package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActualReleaseTest {
    @Test
    fun aServerVersionPicksTheRulesOfTheReleaseItRuns() {
        ActualRelease.entries.forEach { release ->
            assertEquals(release, ActualRelease.of(release.firstVersion))
            assertEquals(release, ActualRelease.of("${release.major}.${release.minor}.3-nightly"))
        }
        val newest = ActualRelease.entries.last()
        assertEquals(newest, ActualRelease.of("${newest.major + 1}.1.0"))
        assertNull(newest.legacy)
        ActualRelease.entries.forEach { assertEquals(it.legacy?.apiKeys != false, it.apiKeys, it.name) }
        ActualRelease.entries.forEach { assertEquals(it.legacy?.dateRanges != false, it.dateRanges, it.name) }
    }

    @Test
    fun anOlderServerGetsTheOldestRulesAndAnUnknownOneTheNewest() {
        val oldest = ActualRelease.entries.first()
        assertEquals(oldest, ActualRelease.of("${oldest.major}.${oldest.minor - 1}.0"))
        assertEquals(oldest, ActualRelease.of("${oldest.major - 1}.12.0"))
        assertEquals(ActualRelease.entries.last(), ActualRelease.of(null))
        assertEquals(ActualRelease.entries.last(), ActualRelease.of("26"))
        assertEquals(ActualRelease.entries.last(), ActualRelease.of("dev"))
    }

    @Test
    fun theNewestGrammarHasWeeklyAveragesAndNoNegativeTargets() {
        assertEquals("weeklyAverage", goalTemplatesFromNote("#template average 4 weeks on Friday").single().type)
        assertEquals("error", goalTemplatesFromNote("#template -100 by 2027-01").single().type)
    }
}
