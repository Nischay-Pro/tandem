package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

/** What 26.11 and 26.12 do differently from 27.1. Delete with [Legacy2612]. */
class Legacy2612Test {
    private fun <T> each(rule: ActualRelease.() -> T) =
        listOf(ActualRelease.ACTUAL_26_11, ActualRelease.ACTUAL_26_12, ActualRelease.ACTUAL_27_1).map(rule)

    @Test
    fun shortMonthsAreSkippedUpTo26_12() {
        assertEquals(listOf(ShortMonths.SKIP, ShortMonths.SKIP, ShortMonths.LAST_DAY), each { shortMonths })
    }

    @Test
    fun percentageSplitsAddUpFrom27_1() {
        assertEquals(listOf(false, false, true), each { percentSplitsAddUp })
    }

    @Test
    fun tooEarlyPaymentsAreIgnoredFrom27_1() {
        assertEquals(listOf(false, false, true), each { tooEarlyPaymentsIgnored })
    }

    @Test
    fun earlyPostsAdvanceFrom26_12() {
        assertEquals(listOf(false, true, true), each { advancesEarlyPosts })
    }

    @Test
    fun reportCardsAreBuiltInFrom27_1() {
        assertEquals(listOf(false, false, true), each { builtInReportCards })
    }

    @Test
    fun noteFiltersReadTheSplitsNoteFrom27_1() {
        assertEquals(listOf(false, false, true), each { splitNoteFilters })
    }

    @Test
    fun lastMonthEndsLastMonthFrom27_1() {
        assertEquals(listOf(false, false, true), each { lastMonthEndsLastMonth })
    }

    @Test
    fun groupAndTagConditionsAreOfferedFrom27_1() {
        assertEquals(listOf(false, false, true), each { groupAndTagConditions })
    }

    @Test
    fun wildcardsAreLiteralFrom27_1() {
        assertEquals(listOf(false, false, true), each { literalWildcards })
    }

    @Test
    fun roundingNoiseIsNothingFrom27_1() {
        assertEquals(listOf(false, false, true), each { roundingNoiseIgnored })
    }

    @Test
    fun sankeyCardsGroupByShareFrom271() {
        assertEquals(listOf(false, false, true), each { sankeyGroupsByShare })
    }

    @Test
    fun automationsAreCheckedFrom27_1() {
        assertEquals(listOf(false, false, true), each { checksAutomations })
    }
}
