package app.tandemforactual.android

/** What a Budget widget says, before it is measured; a [message] shows in place of the amounts. */
internal class BudgetWidgetText(
    val name: String,
    val ready: String,
    val readyLabel: String,
    val spent: String,
    val spentLabel: String,
    val message: String? = null,
)

/**
 * How a Budget widget lays out: [size] names the layout, or is null for the short one without the budget's name. When
 * that is still too tall, [spent], the [labels] and the [addButton] go in turn before text gets smaller than usual, so
 * no amount or message is ever cut off.
 */
internal class BudgetWidgetPlan(
    val size: BudgetWidgetSize?,
    val ready: FittedAmount,
    val spent: FittedAmount? = null,
    val labels: Boolean = true,
    val addButton: Boolean = true,
    val messageSp: Float = MESSAGE_SP,
)

internal fun planBudget(
    measure: WidgetTextMeasure,
    text: BudgetWidgetText,
    widthDp: Float,
    heightDp: Float,
): BudgetWidgetPlan = BudgetPlanner(measure, text, widthDp, heightDp).plan()

private class BudgetPlanner(
    private val measure: WidgetTextMeasure,
    private val text: BudgetWidgetText,
    private val widthDp: Float,
    private val heightDp: Float,
) {
    private val room = heightDp - BUDGET_ENDS_DP
    private val fullWidth = widthDp - BUDGET_SIDES_DP
    private val besideButton = fullWidth - ADD_BUTTON_DP - BUDGET_COLUMN_GAP_DP

    fun plan(): BudgetWidgetPlan {
        val size = BudgetWidgetSize.of(widthDp, heightDp)
        val sizes = if (size == BudgetWidgetSize.LARGE) listOf(size, BudgetWidgetSize.MEDIUM) else listOf(size)
        return sizes.firstNotNullOfOrNull(::withName) ?: text.message?.let(::shortMessage) ?: shortAmounts()
    }

    private fun withName(size: BudgetWidgetSize): BudgetWidgetPlan? {
        val name = measure.heightDp(text.name, TITLE_SP, bold = true, widthDp = fullWidth - ADD_BUTTON_DP)
        val column = budgetColumnDp(size, widthDp)
        val spent = if (size == BudgetWidgetSize.SMALL) null else fit(text.spent, size.spentSp, column)
        val plan = BudgetWidgetPlan(size, fit(text.ready, size.readySp, column), spent)
        val needed = text.message?.let { messageHeight(it, MESSAGE_SP, fullWidth) } ?: amountsHeight(plan, column)
        return plan.takeIf { needed <= room - maxOf(name, ADD_BUTTON_DP) }
    }

    private fun shortMessage(message: String): BudgetWidgetPlan {
        val ready = fit(text.ready, SHORT.readySp, besideButton)
        if (messageHeight(message, MESSAGE_SP, besideButton) <= room) return BudgetWidgetPlan(size = null, ready)
        val scale = SHRINKING.firstOrNull { messageHeight(message, MESSAGE_SP * it, fullWidth) <= room } ?: SHRINKING.last()
        return BudgetWidgetPlan(size = null, ready, addButton = false, messageSp = MESSAGE_SP * scale)
    }

    private fun shortAmounts(): BudgetWidgetPlan {
        val half = (besideButton - BUDGET_COLUMN_GAP_DP) / 2
        val both =
            SHORT_SCALES.takeIf { widthDp >= SHORT.minWidthDp }.orEmpty().map { scale ->
                val ready = fit(text.ready, SHORT.readySp * scale, half)
                BudgetWidgetPlan(size = null, ready, fit(text.spent, SHORT.spentSp * scale, half)) to half
            }
        val one = SHORT_SCALES.map { BudgetWidgetPlan(size = null, fit(text.ready, SHORT.readySp * it, besideButton)) to besideButton }
        return (both + one).firstOrNull { (plan, column) -> amountsHeight(plan, column) <= room }?.first ?: amountAlone()
    }

    private fun amountAlone(): BudgetWidgetPlan {
        val beside = SHORT_SCALES.map { fit(text.ready, SHORT.readySp * it, besideButton) }.firstOrNull { it.heightDp <= room }
        if (beside != null) return BudgetWidgetPlan(size = null, beside, labels = false)
        val sizes = SHRINKING.map { fit(text.ready, SHORT.readySp * it, fullWidth) }
        return BudgetWidgetPlan(size = null, sizes.firstOrNull { it.heightDp <= room } ?: sizes.last(), labels = false, addButton = false)
    }

    /** The height the amounts and their labels take: one above the other in the large layout, otherwise side by side. */
    private fun amountsHeight(
        plan: BudgetWidgetPlan,
        columnDp: Float,
    ): Float {
        val label = { words: String -> measure.heightDp(words, LABEL_SP, bold = false, widthDp = columnDp) }
        val ready = plan.ready.heightDp + label(text.readyLabel)
        val spent = plan.spent?.let { it.heightDp + label(text.spentLabel) } ?: 0f
        return if (plan.size == BudgetWidgetSize.LARGE) ready + BUDGET_DIVIDER_DP + spent else maxOf(ready, spent)
    }

    private fun messageHeight(
        message: String,
        sp: Float,
        width: Float,
    ): Float = measure.heightDp(message, sp, bold = false, widthDp = width)

    private fun fit(
        amount: String,
        maxSp: Float,
        width: Float,
    ): FittedAmount = fitAmount(measure, amount, maxSp, width)
}

/** The width, in dp, each amount column of [size] has at [widthDp], less the gap between columns. */
internal fun budgetColumnDp(
    size: BudgetWidgetSize,
    widthDp: Float = size.minWidthDp,
): Float = (widthDp - BUDGET_SIDES_DP - BUDGET_COLUMN_GAP_DP * (size.columns - 1)) / size.columns

/** The layout whose type sizes the short one uses, and which it needs the width of to show both amounts. */
private val SHORT = BudgetWidgetSize.MEDIUM
private val SHORT_SCALES = listOf(1f, 0.8f)

/** Ever smaller type for text that must show whole on a tiny widget. */
private val SHRINKING = generateSequence(1f) { it * 0.8f }.take(12).toList()

/** The side, and the top and bottom, padding of the Budget widget's layouts. */
private const val BUDGET_SIDES_DP = 30f
private const val BUDGET_ENDS_DP = 30f
internal const val BUDGET_COLUMN_GAP_DP = 12f

/** The add button beside the budget's name, and the line between the large widget's amounts with its margins. */
private const val ADD_BUTTON_DP = 40f
private const val BUDGET_DIVIDER_DP = 27f
private const val LABEL_SP = 12f
internal const val MESSAGE_SP = 15f
