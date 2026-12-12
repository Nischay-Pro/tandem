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
    private val long = "Weekly groceries and household supplies for the whole family" to "$181.70"

    @Test
    fun aNameThatWrapsLeavesLaterRowsOut() {
        val oneLine = rowsThatFit(context, List(6) { short }, 180f, 112f) { it }
        val wrapped = rowsThatFit(context, listOf(long) + List(5) { short }, 180f, 112f) { it }

        assertTrue(oneLine.size in 3..5)
        assertTrue(wrapped.size < oneLine.size)
        assertEquals(long, wrapped.first())
    }

    @Test
    fun aWiderWidgetWrapsLessSoMoreRowsFit() {
        val rows = listOf(long) + List(5) { short }

        assertTrue(rowsThatFit(context, rows, 320f, 112f) { it }.size > rowsThatFit(context, rows, 180f, 112f) { it }.size)
    }

    @Test
    fun noRowsFitWhereThereIsNoRoom() {
        assertEquals(emptyList<Pair<String, String>>(), rowsThatFit(context, listOf(short), 180f, 0f) { it })
    }

    @Test
    fun titlesWrapToTheWidgetsWidth() {
        val title = "Net worth · A household budget with a long name"

        assertTrue(titleHeightDp(context, title, 180f) > titleHeightDp(context, title, 600f))
        assertEquals(16, listWidgetSizes.size)
    }
}
