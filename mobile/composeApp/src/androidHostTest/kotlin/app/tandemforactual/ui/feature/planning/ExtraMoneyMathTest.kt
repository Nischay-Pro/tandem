package app.tandemforactual.ui.feature.planning

import kotlin.test.Test
import kotlin.test.assertEquals

class ExtraMoneyMathTest {
    private fun matched(
        rate: Long,
        room: Long,
    ): (Long) -> Long = { added -> minOf(added, room) * rate / 100 }

    @Test
    fun oneExtraAmountIsSplitAcrossPlansInsteadOfCountedForEach() {
        assertEquals(60_000, bestMatchGain(120_000, listOf(matched(50, 600_000), matched(50, 600_000))))
    }

    @Test
    fun theRicherMatchIsFilledFirstAndLeftoverGoesToTheNext() {
        assertEquals(100_000 + 25_000, bestMatchGain(150_000, listOf(matched(50, 100_000), matched(100, 100_000))))
    }

    @Test
    fun aSinglePlanOrNothingToAddKeepsTheSimpleAnswer() {
        assertEquals(30_000, bestMatchGain(100_000, listOf(matched(100, 30_000))))
        assertEquals(0, bestMatchGain(0, listOf(matched(100, 30_000))))
        assertEquals(0, bestMatchGain(10_000, emptyList()))
        assertEquals(0, bestMatchGain(10_000, listOf(matched(0, 1), matched(0, 1))))
    }

    @Test
    fun theStartingAmountIsAboutFivePercentInStoredHundredthsForEveryCurrency() {
        assertEquals(500_000, WhatIfStart.of(10_000_000))
        assertEquals(10_000, WhatIfStart.of(250_000))
        assertEquals(100, WhatIfStart.of(0))
    }
}
