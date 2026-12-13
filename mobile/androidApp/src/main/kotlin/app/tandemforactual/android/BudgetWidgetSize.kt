package app.tandemforactual.android

/** The widget's layouts by the smallest size, in dp, each one needs; the launcher shows the largest that fits. */
internal enum class BudgetWidgetSize(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val layout: Int,
    val readySp: Float,
    val spentSp: Float,
    val columns: Int,
) {
    SMALL(minWidthDp = 180f, minHeightDp = 110f, layout = R.layout.widget_budget_small, readySp = 24f, spentSp = 0f, columns = 1),
    MEDIUM(minWidthDp = 250f, minHeightDp = 110f, layout = R.layout.widget_budget, readySp = 24f, spentSp = 18f, columns = 2),
    LARGE(minWidthDp = 250f, minHeightDp = 200f, layout = R.layout.widget_budget_large, readySp = 34f, spentSp = 20f, columns = 1),
    ;

    companion object {
        fun of(
            widthDp: Float,
            heightDp: Float,
        ): BudgetWidgetSize = entries.lastOrNull { widthDp >= it.minWidthDp && heightDp >= it.minHeightDp } ?: SMALL
    }
}
