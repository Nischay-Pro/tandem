package app.tandemforactual.data.flow

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    private fun spec(
        labelHeight: Float = 20f,
        labels: Map<String, FlowSize> = flow.nodes.associate { it.id to FlowSize(40f, labelHeight) },
    ) = FlowLayoutSpec(
        width = 404f,
        height = 200f,
        leading = 50f,
        pitch = 100f,
        nodeWidth = 10f,
        nodeGap = 8f,
        minBarHeight = 2f,
        labelGap = 4f,
        labels = labels,
    )

    private fun near(
        expected: Float,
        actual: Float,
    ) = assertTrue(kotlin.math.abs(expected - actual) < 0.5f, "expected $expected but was $actual")

    private fun overlaps(
        a: FlowRect,
        b: FlowRect,
    ) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun barsAreSizedByValueAndRibbonsFillThem() {
        val layout = layoutMoneyFlow(flow, spec())
        val boxes = layout.nodes.associateBy { it.id }

        assertEquals(200f, layout.height)
        assertEquals(listOf(0, 0, 1, 2, 3), layout.nodes.map { it.column })
        assertEquals(listOf(50f, 50f, 150f, 250f, 350f), layout.nodes.map { it.left })
        near(126f, boxes.getValue("a").bottom - boxes.getValue("a").top)
        near(42f, boxes.getValue("b").bottom - boxes.getValue("b").top)
        near(168f, boxes.getValue("hub").bottom - boxes.getValue("hub").top)
        near(105f, boxes.getValue("g").bottom - boxes.getValue("g").top)
        val leaving = layout.bands.filter { it.x0 == 160f }
        near(168f, leaving.sumOf { it.thickness.toDouble() }.toFloat())
        near(boxes.getValue("hub").top, leaving.minOf { it.y0 })
    }

    @Test
    fun outerLabelsSitOutsideTheRibbonsAndInnerLabelsAboveTheirBars() {
        val layout = layoutMoneyFlow(flow, spec())
        val boxes = layout.nodes.associateBy { it.id }
        val a = boxes.getValue("a")
        val hub = boxes.getValue("hub")
        val s = boxes.getValue("s")

        assertEquals(listOf(FlowLabelSide.START, FlowLabelSide.START), listOf(a.side, boxes.getValue("b").side))
        assertEquals(FlowRect(6f, a.top + 63f - 10f, 46f, a.top + 63f + 10f), a.label)
        assertEquals(FlowLabelSide.ABOVE, hub.side)
        assertEquals(FlowRect(135f, hub.slotTop, 175f, hub.slotTop + 20f), hub.label)
        near(hub.label.bottom + 4f, hub.top)
        assertEquals(FlowLabelSide.END, s.side)
        assertEquals(364f, s.label.left)
        assertTrue(layout.nodes.all { it.label.left >= 0f && it.label.right <= layout.width })
        assertTrue(layout.bands.all { it.x0 >= a.label.right && it.x1 <= s.label.left })
        val bars = layout.nodes.map { FlowRect(it.left, it.top, it.left + layout.nodeWidth, it.bottom) }
        layout.nodes.forEach { box ->
            assertTrue(bars.none { overlaps(it, box.label) }, "${box.id}'s label covers a bar")
            assertTrue(layout.nodes.none { it != box && overlaps(it.label, box.label) }, "${box.id}'s label covers another")
            assertTrue(box.label.top >= box.slotTop && box.label.bottom <= box.slotBottom)
        }
    }

    @Test
    fun aLinkThatSkipsAColumnPassesThroughItWithoutAGap() {
        val layout = layoutMoneyFlow(flow, spec())
        val skip = layout.bands.filter { it.link == 3 }

        assertEquals(2, skip.size)
        assertEquals(skip[0].x1, skip[1].x0)
        near(skip[0].y1, skip[1].y0)
        assertEquals(250f, skip[1].x0)
    }

    @Test
    fun tapsFindBarsLabelsAndBands() {
        val layout = layoutMoneyFlow(flow, spec())
        val a = layout.nodes.first { it.id == "a" }

        assertEquals(FlowHit.Node("a"), layout.hit(55f, 50f, 4f))
        assertEquals(FlowHit.Node("a"), layout.hit(20f, 75f, 4f))
        assertEquals(FlowHit.Node("hub"), layout.hit(140f, 10f, 4f))
        assertEquals(FlowHit.Link(2), layout.hit(205f, 80f, 4f))
        assertEquals(FlowHit.Link(3), layout.hit(205f, 170f, 4f))
        assertNull(layout.hit(400f, 2f, 4f))
        assertEquals(FlowRect(6f, a.slotTop, 64f, a.slotBottom), layout.target(a, 4f))
        assertFalse(a.label.contains(47f, 75f))
    }

    @Test
    fun bandTargetsSitMidRibbonAndStepAsideFromLabels() {
        val layout = layoutMoneyFlow(flow, spec())
        val target = layout.bandTarget(0, 140f)!!

        near(46f, target.left)
        near(13f, target.top)
        near(135f, target.right)
        near(153f, target.bottom)
        assertNull(layout.bandTarget(99, 24f))
    }

    @Test
    fun tallLabelsMakeTheChartTallerSoNoneOverlap() {
        val layout = layoutMoneyFlow(flow, spec(labelHeight = 300f))
        val a = layout.nodes.first { it.id == "a" }
        val b = layout.nodes.first { it.id == "b" }
        val hub = layout.nodes.first { it.id == "hub" }

        near(608f / 0.7f, layout.height)
        assertTrue(b.slotTop >= a.slotBottom + 8f - 0.01f)
        assertTrue(b.bottom - b.top >= 2f)
        assertTrue(hub.label.bottom + 4f <= hub.top + 0.01f)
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
                spec(labels = emptyMap()),
            )
        assertEquals(2f, zero.nodes.first().bottom - zero.nodes.first().top)
        assertEquals(0f, zero.bands.single().thickness)
        assertEquals(listOf(FlowLabelSide.START, FlowLabelSide.END), zero.nodes.map { it.side })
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
