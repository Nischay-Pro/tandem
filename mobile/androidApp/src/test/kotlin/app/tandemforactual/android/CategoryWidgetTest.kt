package app.tandemforactual.android

import android.content.Context
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.tandemforactual.data.store.CategoryWidgetSummary
import app.tandemforactual.data.store.WidgetAccount
import app.tandemforactual.data.store.WidgetCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CategoryWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private val measure = FixedWidthMeasure(1f)
    private val seven = List(7) { WidgetCategory("c$it", "Fuel $it", "Living", 8_988) }

    private fun layout(
        widthDp: Float,
        heightDp: Float,
        categories: List<WidgetCategory> = seven,
    ) = categoryLayout(measure, "Left to spend", categories, SizeF(widthDp, heightDp)) { it.name to "$89.88" }

    private fun listed(
        widthDp: Float,
        heightDp: Float,
    ): Int = layout(widthDp, heightDp).rows?.size ?: 1

    @Test
    fun narrowAndShortWidgetsHaveNoAddButton() {
        listOf(110f to 110f, 80f to 60f, 179f to 300f, 249f to 179f).forEach { (width, height) ->
            assertTrue(isCompactCategoryWidget(SizeF(width, height)))
        }
        listOf(250f to 179f, 180f to 180f).forEach { (width, height) ->
            assertFalse(isCompactCategoryWidget(SizeF(width, height)))
        }
    }

    @Test
    fun everyCategoryThatFitsIsListed() {
        assertEquals(4, listed(250f, 179f))
        assertFalse(layout(250f, 179f).compact)
        assertEquals(7, listed(250f, 340f))
        assertEquals(7, listed(170f, 340f))
    }

    @Test
    fun aWiderWidgetNeverListsFewer() {
        listOf(110f, 130f, 170f, 180f, 250f, 340f).forEach { height ->
            val counts = (110..360 step 5).map { listed(it.toFloat(), height) }
            assertEquals("at $height dp tall", counts.sorted(), counts)
        }
    }

    @Test
    fun theAddButtonGivesWayWhenOnlyThatLeavesRoomForTwo() {
        val short = layout(250f, 110f, seven.take(2))

        assertEquals(2, short.rows?.size)
        assertTrue(short.compact)
    }

    @Test
    fun aSmallSquareWidgetListsBothChosenCategories() {
        val views = shown(163f, "Coffee", "Dining out")

        assertEquals(View.VISIBLE, views.findViewById<View>(R.id.widget_rows).visibility)
        assertEquals(2, views.findViewById<ViewGroup>(R.id.widget_rows).childCount)
        assertEquals(View.GONE, views.findViewById<View>(R.id.widget_single).visibility)
    }

    @Test
    fun aWidgetWithoutTheAddButtonSaysThatATapAdds() {
        val title = { side: Float -> shown(side, "Coffee").findViewById<View>(R.id.widget_title).contentDescription }

        assertEquals("Left to spend. Tap to add a transaction", title(163f))
        assertEquals("Left to spend", title(300f))
    }

    @Test
    fun oneCategoryShowsAsALargeAmount() {
        val views = shown(163f, "Coffee")

        assertEquals(View.VISIBLE, views.findViewById<View>(R.id.widget_single).visibility)
        assertEquals(View.GONE, views.findViewById<View>(R.id.widget_rows).visibility)
    }

    @Test
    fun namesTooLongForTheSmallestWidgetLeaveOneLargeAmount() {
        val long = listOf("Household cleaning supplies", "Dining out").map { WidgetCategory(it, it, "Living", 8_988) }

        assertNull(layout(110f, 110f, long).rows)
        assertEquals(2, layout(250f, 180f, long).rows?.size)
        assertEquals(0, layout(250f, 180f, List(2) { long.first().copy(name = "Household ".repeat(40)) }).rows?.size)
    }

    private fun shown(
        sideDp: Float,
        vararg names: String,
    ): View {
        val summary = CategoryWidgetSummary("Home", names.map { WidgetCategory(it, it, "Living", 8_988) }, amountsHidden = false, null)
        return categoryViews(context, 0, summary, SizeF(sideDp, sideDp)).apply(context, FrameLayout(context))
    }

    @Test
    fun categorySetupListsCategoriesUnderTheirGroups() {
        val categories = listOf(WidgetCategory("food", "Food", "Living", 100), WidgetCategory("misc", "Misc", "", -5))
        val content = categoryContent(context, categories, listOf("misc", "gone"))

        assertEquals(listOf("Living", "Category"), content.options!!.map { it.subtitle })
        assertEquals(setOf("misc", "gone"), content.initial)
        assertTrue(content.multiple)
        assertTrue(categoryContent(context, null, emptyList()).emptyMessage.contains("app lock"))
        assertTrue(categoryContent(context, emptyList(), emptyList()).emptyMessage.contains("no categories"))
    }

    @Test
    fun quickAddStartsInTheLastUsedAccountUnlessOneIsPicked() {
        val accounts = listOf(WidgetAccount("checking", "Checking"))

        assertEquals(listOf("", "checking"), quickAddContent(context, accounts, null).options!!.map { it.id })
        assertEquals(setOf("checking"), quickAddContent(context, accounts, "checking").initial)
        assertEquals(setOf(""), quickAddContent(context, accounts, "closed").initial)
        assertEquals(setOf(""), quickAddContent(context, emptyList(), null).initial)
    }
}
