package app.tandemforactual.android

import android.content.Context
import android.util.SizeF
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetMessageTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun room(heightDp: Float) = MessageRoom("Accounts", listOf(R.id.widget_budget_name), 22f, 80f, heightDp)

    @Test
    fun aMessageStaysUnderTheTitleWhileItFitsALittleSmaller() {
        assertEquals(MessagePlan(MESSAGE_SP, title = true), planMessage(FixedWidthMeasure(1f), LOCKED, room(150f)))

        val tighter = planMessage(FixedWidthMeasure(1f), LOCKED, room(75f))
        assertTrue(tighter.title)
        assertTrue(tighter.sp < MESSAGE_SP)
    }

    @Test
    fun aMessageWithNoRoomUnderTheTitleTakesItsPlaceAndShowsWhole() {
        listOf(1f, 1.3f, 2f).forEach { scale ->
            val measure = FixedWidthMeasure(scale)
            val plan = planMessage(measure, LOCKED, room(65f))
            assertTrue(measure.heightDp(LOCKED, plan.sp, bold = false, widthDp = 80f) <= 65f - if (plan.title) 22f else 0f)
        }
        assertEquals(false, planMessage(FixedWidthMeasure(1.3f), LOCKED, room(65f)).title)
    }

    @Test
    fun theLockedAccountsWidgetShowsItsWholeSentenceAtEverySize() {
        val locked = AccountBalancesWidgetSummary("Home", emptyList(), true, null, locked = true)
        val density = context.resources.displayMetrics.density
        listWidgetSizes.forEach { size ->
            val view = accountBalancesViews(context, 0, locked, size).apply(context, FrameLayout(context))
            val exactly = { dp: Float -> MeasureSpec.makeMeasureSpec((dp * density).toInt(), MeasureSpec.EXACTLY) }
            view.measure(exactly(size.width), exactly(size.height))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            val message = view.findViewById<TextView>(R.id.widget_locked)

            assertEquals(View.VISIBLE, message.visibility)
            assertTrue("$size", message.layout.height <= message.height)
        }
    }

    @Test
    fun leftToSpendStartsItsRowsUnderTheTitle() {
        val view = categoryViews(context, 0, null, SizeF(180f, 180f)).apply(context, FrameLayout(context))
        val rows = view.findViewById<LinearLayout>(R.id.widget_rows)

        assertEquals(Gravity.TOP, rows.gravity and Gravity.VERTICAL_GRAVITY_MASK)
    }

    private companion object {
        const val LOCKED = "Locked. Open Tandem to unlock it."
    }
}
