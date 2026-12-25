package app.tandemforactual.ui.feature.review

import app.tandemforactual.data.store.UNCATEGORIZED_WINDOW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReviewWindowFollowTest {
    private val everything = (1..450).map { "imported-%03d".format(it) }

    private fun window(
        decided: Set<String>,
        skipped: Int,
    ) = everything.filterNot { it in decided }.take(UNCATEGORIZED_WINDOW + skipped)

    @Test
    fun categorizingTheWholeWindowInARowGoesOnWithoutGapOrRepeat() {
        var queue = ReviewQueue(window(emptySet(), 0))
        val decided = linkedSetOf<String>()
        val seen = mutableListOf<String>()

        repeat(everything.size) {
            val id = queue.current ?: error("the queue ran dry after ${seen.size} cards")
            seen += id
            queue = queue.categorize("groceries")
            decided += id
            if (queue.pending.isEmpty()) queue = queue.refresh(window(decided, 0))
        }

        assertEquals(everything, seen)
        assertTrue(queue.done)
    }

    @Test
    fun theQueueRunsEmptyOnlyUntilTheNextWindowIsRead() {
        var queue = ReviewQueue(window(emptySet(), 0))
        val decided = linkedSetOf<String>()

        repeat(UNCATEGORIZED_WINDOW) {
            decided += queue.current!!
            queue = queue.categorize("groceries")
        }

        assertTrue(queue.done)
        assertTrue(everything.size - decided.size > 0)

        queue = queue.refresh(window(decided, 0))

        assertEquals(everything[UNCATEGORIZED_WINDOW], queue.current)
        assertEquals(UNCATEGORIZED_WINDOW, queue.pending.size)
    }

    @Test
    fun skippingTheWholeWindowReadsOnAndTheSkippedOnesComeBackLast() {
        var queue = ReviewQueue(window(emptySet(), 0))
        val seen = mutableListOf<String>()
        var skipped = 0

        repeat(everything.size) {
            val id = queue.current ?: error("the queue ran dry after ${seen.size} cards")
            seen += id
            queue = queue.skip()
            skipped += 1
            queue = queue.refresh(window(emptySet(), skipped))
        }

        assertEquals(everything, seen)
        assertTrue(queue.done)
        assertEquals(everything.size, queue.skipped.size)
        assertEquals(everything, queue.revisitSkipped().pending)
    }

    @Test
    fun aCardCategorizedOnAnotherDeviceMeanwhileDropsOutWithoutADuplicate() {
        var queue = ReviewQueue(window(emptySet(), 0))
        val elsewhere = setOf(everything[1], everything[250])

        queue = queue.refresh(window(elsewhere, 0))

        assertEquals(everything[0], queue.current)
        assertTrue(everything[1] !in queue.pending)
        assertEquals(queue.pending.size, queue.pending.toSet().size)
        assertEquals(UNCATEGORIZED_WINDOW, queue.pending.size)
    }
}
