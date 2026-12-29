package app.tandemforactual.ui.feature.insights

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YearReviewPackTest {
    private fun parts(
        vararg heights: Int,
        gap: Int,
    ) = heights.map { YearReviewMeasure(it, gap) }

    @Test
    fun whatFitsOneViewStandsAsItIs() {
        val packing = yearReviewPack(parts(40, 50, gap = 10), parts(40, 50, gap = 5), listOf(100), 80)

        assertFalse(packing.compact)
        assertFalse(packing.scrolls)
        assertEquals(listOf(YearReviewView(listOf(0, 1), 100)), packing.views)
    }

    @Test
    fun whatAlmostFitsIsDrawnCloser() {
        val packing = yearReviewPack(parts(40, 50, gap = 30), parts(40, 50, gap = 5), listOf(100), 80)

        assertTrue(packing.compact)
        assertEquals(listOf(YearReviewView(listOf(0, 1), 95)), packing.views)
    }

    @Test
    fun aWiderLimitIsUsedOnlyWhenTheFirstIsTooSmall() {
        val packing = yearReviewPack(parts(40, 50, gap = 10), parts(40, 50, gap = 5), listOf(60, 100), 80)

        assertFalse(packing.compact)
        assertFalse(packing.scrolls)
    }

    @Test
    fun aViewIsFilledUntilTheNextPartDoesNotFit() {
        val heights = intArrayOf(30, 20, 40, 40, 90, 10)
        val compact = parts(*heights, gap = 5)

        val packing = yearReviewPack(parts(*heights, gap = 10), compact, listOf(100), 100)

        assertTrue(packing.compact)
        assertTrue(packing.scrolls)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3), listOf(4), listOf(5)), packing.views.map { it.atoms })
    }

    @Test
    fun aPartTallerThanAViewHasViewsToItself() {
        val heights = intArrayOf(20, 250, 20)

        val packing = yearReviewPack(parts(*heights, gap = 5), parts(*heights, gap = 5), listOf(100), 100)

        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), packing.views.map { it.atoms })
        assertEquals(listOf(1, 3, 1), packing.views.map { it.slots })
    }

    @Test
    fun aSingleLeftoverTakesOneMoreFromAViewThatKeepsTwo() {
        val parts = parts(20, 20, 20, 20, 20, gap = 0)

        val packing = yearReviewPack(parts, parts, listOf(80), 80)

        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), packing.views.map { it.atoms })
        assertEquals(listOf(60, 40), packing.views.map { it.height })
    }

    @Test
    fun aViewOfTwoGivesNothingAway() {
        val parts = parts(40, 40, 40, gap = 0)

        val packing = yearReviewPack(parts, parts, listOf(80), 80)

        assertEquals(listOf(listOf(0, 1), listOf(2)), packing.views.map { it.atoms })
    }

    @Test
    fun aPageWithNothingIsOneEmptyView() {
        val packing = yearReviewPack(emptyList(), emptyList(), listOf(100), 100)

        assertEquals(listOf(YearReviewView(emptyList(), 0)), packing.views)
        assertFalse(packing.scrolls)
    }

    @Test
    fun anyPageKeepsItsOrderAndFillsItsViews() {
        val random = Random(7)
        repeat(2_000) {
            val count = random.nextInt(1, 12)
            val normal = List(count) { YearReviewMeasure(random.nextInt(0, 260), random.nextInt(0, 16)) }
            val compact = normal.map { YearReviewMeasure(random.nextInt(0, it.height + 1), random.nextInt(0, it.gap + 1)) }
            val room = random.nextInt(0, 200)
            val slack = random.nextInt(0, 16)

            val packing = yearReviewPack(normal, compact, listOf(room), room, slack)

            assertEquals(normal.indices.toList(), packing.views.flatMap { it.atoms })
            if (!packing.scrolls) return@repeat
            packing.views.zipWithNext().forEachIndexed { number, (view, next) ->
                // A view that gave its last part to a lone leftover would be overfull with it back.
                val gaveOne = number == packing.views.size - 2 && next.atoms.size == 2
                val following = next.atoms.take(if (gaveOne) 2 else 1).sumOf { compact[it].gap + compact[it].height }
                assertTrue(view.height + following > maxOf(room, 1), "$view could hold the start of $next")
            }
            packing.views.forEach { view ->
                assertTrue(view.height <= view.slots * maxOf(room, 1) + slack, "$view is taller than its room")
                if (view.slots > 1) assertEquals(1, view.atoms.size, "$view shares a tall part's views")
            }
        }
    }
}
