package app.tandemforactual.android

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRowsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val short = "Fuel" to "$84.00"
    private val wraps = "Household cleaning supplies" to "$181.70"
    private val tall = "Weekly groceries and household supplies for the whole family and the dog" to "$181.70"

    @Test
    fun aNameThatWrapsLeavesLaterRowsOut() {
        val oneLine = rowsThatFit(context, List(6) { short }, 180f, 112f, minimum = 1) { it }
        val wrapped = rowsThatFit(context, listOf(wraps) + List(5) { short }, 180f, 112f, minimum = 1) { it }

        assertTrue(oneLine.size in 3..5)
        assertTrue(wrapped.size < oneLine.size)
        assertEquals(wraps, wrapped.first())
    }

    @Test
    fun aWiderWidgetWrapsLessSoMoreRowsFit() {
        val rows = listOf(tall) + List(5) { short }

        val wide = rowsThatFit(context, rows, 320f, 140f, minimum = 1) { it }
        val narrow = rowsThatFit(context, rows, 180f, 140f, minimum = 1) { it }

        assertTrue(wide.size > narrow.size)
    }

    @Test
    fun aFirstNameTooTallToFitStillShowsWhenOneRowIsRequired() {
        val rows = listOf(tall, short)

        assertEquals(listOf(tall), rowsThatFit(context, rows, 180f, 40f, minimum = 1) { it })
        assertEquals(emptyList<Pair<String, String>>(), rowsThatFit(context, rows, 180f, 40f, minimum = 0) { it })
        assertEquals(0, rowsThatFit(context, emptyList<Pair<String, String>>(), 180f, 40f, minimum = 1) { it }.size)
    }

    @Test
    fun titlesWrapToTheWidgetsWidth() {
        val title = "Net worth · A household budget with a long name"

        assertTrue(titleHeightDp(context, title, 180f) > titleHeightDp(context, title, 600f))
        assertEquals(16, listWidgetSizes.size)
    }
}
