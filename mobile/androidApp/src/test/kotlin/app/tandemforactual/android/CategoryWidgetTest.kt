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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CategoryWidgetTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun widgetSizeSetsHowManyCategoriesFit() {
        assertEquals(CategoryWidgetSize.COMPACT, CategoryWidgetSize.of(110f, 110f))
        assertEquals(CategoryWidgetSize.COMPACT, CategoryWidgetSize.of(80f, 60f))
        assertEquals(CategoryWidgetSize.COMPACT, CategoryWidgetSize.of(179f, 300f))
        assertEquals(CategoryWidgetSize.SHORT, CategoryWidgetSize.of(250f, 179f))
        assertEquals(CategoryWidgetSize.TALL, CategoryWidgetSize.of(250f, 180f))
        assertEquals(CategoryWidgetSize.TALLER, CategoryWidgetSize.of(180f, 250f))
        assertEquals(listOf(4, 2, 4, 6), CategoryWidgetSize.entries.map { it.rows })
    }

    @Test
    fun aSmallSquareWidgetListsBothChosenCategories() {
        val views = shown(163f, "Coffee", "Dining out")

        assertEquals(View.VISIBLE, views.findViewById<View>(R.id.widget_rows).visibility)
        assertEquals(2, views.findViewById<ViewGroup>(R.id.widget_rows).childCount)
        assertEquals(View.GONE, views.findViewById<View>(R.id.widget_single).visibility)
    }

    @Test
    fun oneCategoryShowsAsALargeAmount() {
        val views = shown(163f, "Coffee")

        assertEquals(View.VISIBLE, views.findViewById<View>(R.id.widget_single).visibility)
        assertEquals(View.GONE, views.findViewById<View>(R.id.widget_rows).visibility)
    }

    @Test
    fun namesTooLongForTheSmallestWidgetLeaveOneLargeAmount() {
        val categories = listOf("Household cleaning supplies", "Dining out").map { WidgetCategory(it, it, "Living", 8_988) }
        val measure = FixedWidthMeasure(1f)
        val text = { category: WidgetCategory -> category.name to "$89.88" }

        assertNull(categoryRows(measure, categories, CategoryWidgetSize.COMPACT, 110f, 60f, text))
        assertEquals(2, categoryRows(measure, categories, CategoryWidgetSize.TALL, 250f, 120f, text)?.size)
        assertEquals(0, categoryRows(measure, categories, CategoryWidgetSize.SHORT, 250f, 5f, text)?.size)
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
