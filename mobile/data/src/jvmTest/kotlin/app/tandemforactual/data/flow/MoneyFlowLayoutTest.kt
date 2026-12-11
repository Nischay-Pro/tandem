package app.tandemforactual.data.flow

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoneyFlowLayoutTest {
    private val flow =
        MoneyFlow(
            listOf(
                testNode("a", FlowNodeKind.PAYEE, FlowLayer.PAYEE),
                testNode("b", FlowNodeKind.PAYEE, FlowLayer.PAYEE),
                testNode("hub", FlowNodeKind.INCOME, FlowLayer.BUDGET),
                testNode("g", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP),
                testNode("s", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY),
            ),
            listOf(
                FlowLink("a", "hub", 300),
                FlowLink("b", "hub", 100),
                FlowLink("hub", "g", 250),
                FlowLink("hub", "s", 150),
            ),
        )

    private fun spec(labels: Float = 20f) =
        FlowLayoutSpec(
            width = 400f,
            height = 200f,
            nodeWidth = 10f,
            nodeGap = 8f,
            minBarHeight = 2f,
            labelHeights = flow.nodes.associate { it.id to labels },
        )

    private fun near(
        expected: Float,
        actual: Float,
    ) = assertTrue(kotlin.math.abs(expected - actual) < 0.5f, "expected $expected but was $actual")

    @Test
    fun barsAreSizedByValueAndRibbonsFillThem() {
        val layout = layoutMoneyFlow(flow, spec())
        val boxes = layout.nodes.associateBy { it.id }

        assertEquals(200f, layout.height)
        assertEquals(100f, layout.pitch)
        assertEquals(listOf(0, 0, 1, 2, 3), layout.nodes.map { it.column })
        near(144f, boxes.getValue("a").bottom - boxes.getValue("a").top)
        near(48f, boxes.getValue("b").bottom - boxes.getValue("b").top)
        near(192f, boxes.getValue("hub").bottom - boxes.getValue("hub").top)
        near(152f, boxes.getValue("b").slotTop)
        val leaving = layout.bands.filter { it.link == 2 || (it.link == 3 && it.x0 == 110f) }
        near(192f, leaving.sumOf { it.thickness.toDouble() }.toFloat())
        near(boxes.getValue("hub").top, leaving.minOf { it.y0 })
    }

    @Test
    fun aLinkThatSkipsAColumnPassesThroughItWithoutAGap() {
        val layout = layoutMoneyFlow(flow, spec())
        val skip = layout.bands.filter { it.link == 3 }

        assertEquals(2, skip.size)
        assertEquals(skip[0].x1, skip[1].x0)
        near(skip[0].y1, skip[1].y0)
        assertEquals(200f, skip[1].x0)
    }

    @Test
    fun tapsFindBarsLabelsAndBands() {
        val layout = layoutMoneyFlow(flow, spec())

        assertEquals(FlowHit.Node("a"), layout.hit(5f, 50f, 4f))
        assertEquals(FlowHit.Node("a"), layout.hit(50f, 72f, 4f))
        assertEquals(FlowHit.Link(3), layout.hit(150f, 170f, 4f))
        assertEquals(FlowHit.Link(2), layout.hit(150f, 40f, 4f))
        assertNull(layout.hit(399f, 5f, 4f))
    }

    @Test
    fun tallLabelsMakeTheChartTallerSoNoneOverlap() {
        val layout = layoutMoneyFlow(flow, spec(labels = 300f))
        val a = layout.nodes.first { it.id == "a" }
        val b = layout.nodes.first { it.id == "b" }

        near(608f / 0.7f, layout.height)
        assertTrue(b.slotTop >= a.slotBottom + 8f - 0.01f)
        assertTrue(b.bottom - b.top >= 2f)
    }

    @Test
    fun emptyOrZeroFlowsLayOutWithoutBars() {
        val empty = layoutMoneyFlow(MoneyFlow(emptyList(), emptyList()), spec())
        assertTrue(empty.nodes.isEmpty())
        assertEquals(200f, empty.height)

        val zero =
            layoutMoneyFlow(
                MoneyFlow(
                    listOf(testNode("a", FlowNodeKind.PAYEE, FlowLayer.PAYEE), testNode("hub", FlowNodeKind.INCOME, FlowLayer.BUDGET)),
                    listOf(FlowLink("a", "hub", 0)),
                ),
                spec(),
            )
        assertEquals(2f, zero.nodes.first().bottom - zero.nodes.first().top)
        assertEquals(0f, zero.bands.single().thickness)
    }

    @Test
    fun ribbonsCurveSmoothlyBetweenTheirEnds() {
        val band = FlowBand(0, 0f, 0f, 100f, 100f, 10f)

        near(0f, band.topAt(0f))
        near(50f, band.topAt(50f))
        near(100f, band.topAt(100f))
        assertTrue(band.topAt(25f) < 25f)
        assertEquals(7f, FlowBand(0, 5f, 7f, 5f, 9f, 1f).topAt(5f))
    }
}
