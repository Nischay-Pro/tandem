package app.tandemforactual.data.flow

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyFlowColumnsTest {
    private val leading = FlowGutter(natural = 80f, least = 40f)
    private val trailing = FlowGutter(natural = 70f, least = 30f)

    @Test
    fun guttersKeepTheirNaturalWidthWhenEverythingFits() {
        assertEquals(FlowColumns(400f, 80f, 70f, 80f), flowColumns(400f, 4, 10f, 60f, leading, trailing))
    }

    @Test
    fun guttersNarrowTowardsTheirLongestWordBeforeTheChartScrolls() {
        assertEquals(FlowColumns(300f, 60f, 50f, 60f), flowColumns(300f, 4, 10f, 60f, leading, trailing))
    }

    @Test
    fun aChartTooNarrowForItsWordsGrowsWiderInsteadOfBreakingThem() {
        assertEquals(FlowColumns(260f, 40f, 30f, 60f), flowColumns(200f, 4, 10f, 60f, leading, trailing))
    }

    @Test
    fun gutterShareIsCappedUnlessAWordNeedsMore() {
        assertEquals(FlowColumns(1000f, 300f, 30f, 335f), flowColumns(1000f, 3, 0f, 60f, FlowGutter(900f, 40f), FlowGutter(30f, 30f)))
        assertEquals(FlowColumns(100f, 50f, 0f, 50f), flowColumns(100f, 2, 0f, 10f, FlowGutter(80f, 50f), FlowGutter(0f, 0f)))
    }

    @Test
    fun aSingleColumnHasNoPitch() {
        assertEquals(FlowColumns(100f, 0f, 30f, 0f), flowColumns(100f, 1, 10f, 60f, FlowGutter(0f, 0f), FlowGutter(30f, 30f)))
    }
}
