package app.tandemforactual.data.database

/** What happens to a device copy that can't be used; see [ActualBudgetFiles.spoiled]. */
interface SpoiledCopies {
    /** Deletes the budget's copy and its encrypted form; set aside copies stay. */
    fun discard(budgetId: String)

    /**
     * [ActualBudgetFiles.retire] for a copy that can't be read: earlier set aside copies stay, and [notices] names the
     * budget.
     */
    fun setAside(
        budgetId: String,
        label: String,
    )

    /** Budgets whose unreadable copy was set aside and nobody has been told yet. */
    val notices: Set<String>

    fun forgetNotice(budgetId: String)
}
