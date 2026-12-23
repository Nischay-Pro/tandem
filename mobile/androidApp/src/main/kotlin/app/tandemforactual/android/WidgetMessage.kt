package app.tandemforactual.android

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/** The room a list widget has for a sentence in place of its rows, under the [title] shown by [headerIds]. */
internal class MessageRoom(
    val title: String,
    val headerIds: List<Int>,
    val headerDp: Float,
    val widthDp: Float,
    val heightDp: Float,
)

/** The text size a sentence shows at, and whether the title above it stays. */
internal data class MessagePlan(
    val sp: Float,
    val title: Boolean,
)

/** The largest text [message] shows whole at, a little smaller at most under the title, which otherwise gives up its place. */
internal fun planMessage(
    measure: WidgetTextMeasure,
    message: String,
    room: MessageRoom,
): MessagePlan {
    fun fits(plan: MessagePlan): Boolean {
        val left = room.heightDp - if (plan.title) room.headerDp else 0f
        return measure.heightDp(message, plan.sp, bold = false, widthDp = room.widthDp) <= left
    }
    val sizes = generateSequence(MESSAGE_SP) { it - 1f }.takeWhile { it >= SMALLEST_MESSAGE_SP }.toList()
    val plans =
        sizes.filter { it >= SMALLEST_TITLED_MESSAGE_SP }.map { MessagePlan(it, title = true) } +
            sizes.map { MessagePlan(it, title = false) }
    return plans.firstOrNull(::fits) ?: plans.last()
}

/** Shows [message] whole in place of the widget's rows; TalkBack hears the title even when it had to go. */
internal fun RemoteViews.showMessage(
    context: Context,
    message: String,
    room: MessageRoom,
    spoken: String = message,
) {
    val plan = planMessage(PaintMeasure(context), message, room)
    setViewVisibility(R.id.widget_locked, View.VISIBLE)
    setTextViewText(R.id.widget_locked, message)
    setTextViewTextSize(R.id.widget_locked, TypedValue.COMPLEX_UNIT_SP, plan.sp)
    setContentDescription(R.id.widget_locked, if (plan.title) spoken else "${room.title}: $spoken")
    if (!plan.title) room.headerIds.forEach { setViewVisibility(it, View.GONE) }
}

private const val SMALLEST_TITLED_MESSAGE_SP = 12f
private const val SMALLEST_MESSAGE_SP = 6f
