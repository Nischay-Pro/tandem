package app.tandemforactual.android

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/** An amount as a widget draws it: [text] at [sp], [heightDp] tall; [spoken] is the amount as written, for TalkBack. */
internal class FittedAmount(
    val spoken: String,
    val text: String,
    val sp: Float,
    val heightDp: Float,
)

/**
 * Sizes [amount] to fit [widthDp] on one line, from [maxSp] down to [AMOUNT_FLOOR] of it. If it still doesn't fit, it
 * may break after a group separator, so no digit is ever hidden.
 */
internal fun fitAmount(
    measure: WidgetTextMeasure,
    amount: String,
    maxSp: Float,
    widthDp: Float,
): FittedAmount {
    val floor = maxSp * AMOUNT_FLOOR
    var sp = maxSp
    while (sp > floor && measure.widthDp(amount, sp, bold = true) + FIT_MARGIN_DP > widthDp) {
        sp = maxOf(floor, sp - SP_STEP)
    }
    val fits = measure.widthDp(amount, sp, bold = true) + FIT_MARGIN_DP <= widthDp
    val text = if (fits) amount else amount.replace(separator, "$1\u200B")
    return FittedAmount(amount, text, sp, measure.heightDp(text, sp, bold = true, widthDp = widthDp))
}

internal fun fitAmount(
    context: Context,
    amount: String,
    maxSp: Float,
    widthDp: Float,
): FittedAmount = fitAmount(PaintMeasure(context), amount, maxSp, widthDp)

/** What TalkBack reads for [shown]: it, then any [hidden] labels the widget had no room to draw. */
internal fun spokenWith(
    shown: String,
    hidden: List<String>,
): String = (listOf(shown) + hidden).filter { it.isNotBlank() }.joinToString(", ")

/** Sets the text view [id] to [amount] at its fitted size. */
internal fun RemoteViews.setAmount(
    id: Int,
    amount: FittedAmount,
) {
    setTextViewText(id, amount.text)
    setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, amount.sp)
    setContentDescription(id, amount.spoken)
}

/** Shows [amount] in [shown] at its fitted size and hides [hidden], the same amount in the other colour. */
internal fun RemoteViews.showAmount(
    shown: Int,
    hidden: Int,
    amount: FittedAmount,
) {
    setAmount(shown, amount)
    setViewVisibility(shown, View.VISIBLE)
    setViewVisibility(hidden, View.GONE)
}

/** How one list row lays out: the amount beside the name, or under it when it would leave the name too little room. */
internal class RowPlan(
    val name: String,
    val amount: FittedAmount,
    val stacked: Boolean,
    val heightDp: Float,
)

/** Plans a row of a widget [widthDp] wide, as widget_category_row or widget_category_row_stacked draw it. */
internal fun planRow(
    measure: WidgetTextMeasure,
    name: String,
    amount: String,
    widthDp: Float,
): RowPlan {
    val rowWidth = widthDp - WIDGET_SIDES_DP - ROW_END_DP
    val amountWidth = measure.widthDp(amount, ROW_SP, bold = true)
    if (amountWidth + AMOUNT_GAP_DP <= rowWidth * (1 - NAME_SHARE)) {
        val beside = fitAmount(measure, amount, ROW_SP, rowWidth)
        val nameHeight = measure.heightDp(name, ROW_SP, bold = false, widthDp = rowWidth - AMOUNT_GAP_DP - amountWidth)
        return RowPlan(name, beside, stacked = false, heightDp = maxOf(nameHeight, beside.heightDp) + ROW_PADDING_DP)
    }
    val under = fitAmount(measure, amount, ROW_SP, rowWidth)
    val nameHeight = measure.heightDp(name, ROW_SP, bold = false, widthDp = rowWidth)
    return RowPlan(name, under, stacked = true, heightDp = nameHeight + under.heightDp + ROW_PADDING_DP)
}

/** A row drawn from its [plan], its amount in the negative colour when [negative]; TalkBack reads [more] after it. */
internal fun amountRow(
    context: Context,
    plan: RowPlan,
    negative: Boolean,
    more: String?,
): RemoteViews {
    val layout = if (plan.stacked) R.layout.widget_category_row_stacked else R.layout.widget_category_row
    val row = RemoteViews(context.packageName, layout)
    row.setTextViewText(R.id.widget_row_name, plan.name)
    val shown = if (negative) R.id.widget_row_amount_negative else R.id.widget_row_amount
    row.showAmount(shown, if (negative) R.id.widget_row_amount else R.id.widget_row_amount_negative, plan.amount)
    row.setContentDescription(shown, spokenWith(plan.amount.spoken, listOfNotNull(more)))
    return row
}

private val separator = Regex("([,.'\u00A0\u202F ])(?=\\d)")

/** The smallest an amount shrinks to, as a share of its usual size, before it breaks onto a second line instead. */
internal const val AMOUNT_FLOOR = 0.6f

/** The least share of a row's width the name keeps beside its amount; below it, the amount goes under the name. */
private const val NAME_SHARE = 0.4f
private const val SP_STEP = 0.5f
private const val FIT_MARGIN_DP = WRAP_SLACK_DP + 2f
private const val ROW_END_DP = 6f
private const val AMOUNT_GAP_DP = 12f
private const val ROW_PADDING_DP = 6f
internal const val ROW_SP = 14f
