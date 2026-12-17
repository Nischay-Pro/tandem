package app.tandemforactual.data.flow

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyFlowFoldTest {
    private val flow =
        MoneyFlow(
            listOf(
                testNode("work", FlowNodeKind.PAYEE, FlowLayer.PAYEE),
                testNode("hub", FlowNodeKind.INCOME, FlowLayer.BUDGET),
                testNode("g1", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP),
                testNode("g2", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP),
                testNode("saved", FlowNodeKind.SAVED, FlowLayer.CATEGORY_GROUP),
                testNode("c1", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY),
                testNode("c2", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY),
                testNode("c3", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY),
                testNode("c4", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY),
            ),
            listOf(
                FlowLink("work", "hub", 10000),
                FlowLink("hub", "g1", 9700),
                FlowLink("hub", "g2", 100),
                FlowLink("hub", "saved", 200),
                FlowLink("g1", "c1", 9500),
                FlowLink("g1", "c2", 100),
                FlowLink("g1", "c3", 100),
                FlowLink("g2", "c4", 100),
            ),
        )

    @Test
    fun thinNodesSharingAnOtherAreFoldedInPlaceAndTotalsStay() {
        val folded = foldThinNodes(flow, minShare = 0.02, perGroup = true)

        assertEquals(listOf("c1", "g1__other", "c4"), folded.column(FlowLayer.CATEGORY))
        assertEquals(listOf("g1", "g2", "saved"), folded.column(FlowLayer.CATEGORY_GROUP))
        assertEquals(listOf("c2", "c3"), folded.node("g1__other")!!.parts.map { it.name })
        assertEquals(200L, folded.value("g1__other"))
        assertEquals(listOf(10000L, 200L, 10000L), listOf(folded.value("hub"), folded.value("saved"), folded.total))
    }

    @Test
    fun aThinNodeThatCannotFoldDoesNotStopLargerOnesFolding() {
        val lopsided =
            MoneyFlow(
                flow.nodes,
                flow.links.map {
                    when (it.to) {
                        "g2", "c4" -> it.copy(amount = 50)
                        "saved" -> it.copy(amount = 250)
                        else -> it
                    }
                },
            )

        val folded = foldThinNodes(lopsided, minShare = 0.02, perGroup = true)

        assertEquals(listOf("c1", "g1__other", "c4"), folded.column(FlowLayer.CATEGORY))
        assertEquals(listOf("c2", "c3"), folded.node("g1__other")!!.parts.map { it.name })
        assertEquals(listOf("g1", "g2", "saved"), folded.column(FlowLayer.CATEGORY_GROUP))
    }

    @Test
    fun withoutGroupsEveryThinNodeInAColumnSharesOneOther() {
        val folded = foldThinNodes(flow, minShare = 0.02, perGroup = false)

        assertEquals(listOf("c1", "category__other"), folded.column(FlowLayer.CATEGORY))
        assertEquals(300L, folded.value("category__other"))
        assertEquals(flow.linkText().filter { it.startsWith("hub>") }.toSet(), folded.linkText().filter { it.startsWith("hub>") }.toSet())
    }

    @Test
    fun anOtherAddsUpTheSharesWorkedOutForWhatItFoldsAndOtherNodesKeepTheirOwn() {
        val shared = MoneyFlow(flow.nodes, flow.links, mapOf("c1" to 0.5, "c2" to 0.125, "c3" to 0.25))

        val folded = foldThinNodes(shared, minShare = 0.02, perGroup = true)

        assertEquals(0.375, folded.share("g1__other"))
        assertEquals(0.5, folded.share("c1"))
        assertEquals(0.01, folded.share("c4"))
        assertEquals(0.0, MoneyFlow(flow.nodes, emptyList()).share("c1"))
    }

    @Test
    fun nothingThinMeansNothingChanges() {
        val folded = foldThinNodes(flow, minShare = 0.0, perGroup = true)

        assertEquals(flow.nodes, folded.nodes)
        assertEquals(flow.linkText(), folded.linkText())
    }
}
