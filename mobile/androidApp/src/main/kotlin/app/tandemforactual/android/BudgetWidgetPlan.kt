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
 * How a Budget widget lays out: the [short] layout leaves out the budget's name when the usual one is too tall, and
 * [spent] and then the [labels] go only when even that has no room, so an amount is never cut off.
 */
internal class BudgetWidgetPlan(
    val short: Boolean,
    val ready: FittedAmount,
    val spent: FittedAmount?,
    val labels: Boolean = true,
)

internal fun planBudget(
    measure: WidgetTextMeasure,
    text: BudgetWidgetText,
    widthDp: Float,
    heightDp: Float,
): BudgetWidgetPlan {
    val size = BudgetWidgetSize.of(widthDp, heightDp)
    val room = heightDp - BUDGET_ENDS_DP
    val nameHeight = measure.heightDp(text.name, TITLE_SP, bold = true, widthDp = widthDp - BUDGET_SIDES_DP - ADD_BUTTON_DP)
    val column = budgetColumnDp(size, widthDp)
    val usual =
        BudgetWidgetPlan(
            short = false,
            ready = fitAmount(measure, text.ready, size.readySp, column),
            spent = if (size == BudgetWidgetSize.SMALL) null else fitAmount(measure, text.spent, size.spentSp, column),
        )
    val needed =
        text.message?.let { measure.heightDp(it, MESSAGE_SP, bold = false, widthDp = widthDp - BUDGET_SIDES_DP) }
            ?: budgetHeightDp(measure, text, usual, column, stacked = size == BudgetWidgetSize.LARGE)
    if (needed <= room - maxOf(nameHeight, ADD_BUTTON_DP)) return usual
    return shortBudget(measure, text, widthDp, room, bothAmounts = size != BudgetWidgetSize.SMALL)
}

private fun shortBudget(
    measure: WidgetTextMeasure,
    text: BudgetWidgetText,
    widthDp: Float,
    room: Float,
    bothAmounts: Boolean,
): BudgetWidgetPlan {
    val width = widthDp - BUDGET_SIDES_DP - ADD_BUTTON_DP - BUDGET_COLUMN_GAP_DP
    val half = (width - BUDGET_COLUMN_GAP_DP) / 2
    val medium = BudgetWidgetSize.MEDIUM
    val both =
        SHORT_SCALES.takeIf { bothAmounts }.orEmpty().map { scale ->
            val ready = fitAmount(measure, text.ready, medium.readySp * scale, half)
            BudgetWidgetPlan(short = true, ready, fitAmount(measure, text.spent, medium.spentSp * scale, half)) to half
        }
    val one =
        SHORT_SCALES.map { scale ->
            BudgetWidgetPlan(short = true, fitAmount(measure, text.ready, medium.readySp * scale, width), spent = null) to width
        }
    return (both + one).firstOrNull { (plan, column) -> budgetHeightDp(measure, text, plan, column, stacked = false) <= room }?.first
        ?: BudgetWidgetPlan(short = true, one.last().first.ready, spent = null, labels = false)
}

/** The height the amounts and their labels take: one above the other when [stacked], otherwise side by side. */
private fun budgetHeightDp(
    measure: WidgetTextMeasure,
    text: BudgetWidgetText,
    plan: BudgetWidgetPlan,
    columnDp: Float,
    stacked: Boolean,
): Float {
    val label = { words: String -> measure.heightDp(words, LABEL_SP, bold = false, widthDp = columnDp) }
    val ready = plan.ready.heightDp + label(text.readyLabel)
    val spent = plan.spent?.let { it.heightDp + label(text.spentLabel) } ?: 0f
    return if (stacked) ready + BUDGET_DIVIDER_DP + spent else maxOf(ready, spent)
}

/** The width, in dp, each amount column of [size] has at [widthDp], less the gap between columns. */
internal fun budgetColumnDp(
    size: BudgetWidgetSize,
    widthDp: Float = size.minWidthDp,
): Float = (widthDp - BUDGET_SIDES_DP - BUDGET_COLUMN_GAP_DP * (size.columns - 1)) / size.columns

private val SHORT_SCALES = listOf(1f, 0.8f)

/** The side, and the top and bottom, padding of the Budget widget's layouts. */
private const val BUDGET_SIDES_DP = 30f
private const val BUDGET_ENDS_DP = 30f
internal const val BUDGET_COLUMN_GAP_DP = 12f

/** The add button beside the budget's name, and the line between the large widget's amounts with its margins. */
private const val ADD_BUTTON_DP = 40f
private const val BUDGET_DIVIDER_DP = 27f
private const val LABEL_SP = 12f
private const val MESSAGE_SP = 15f
