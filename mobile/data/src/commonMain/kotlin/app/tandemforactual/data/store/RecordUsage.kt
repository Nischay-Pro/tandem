package app.tandemforactual.data.store

/** What a payee, category, group, account or rule is still tied to on this device, counted before it is deleted or closed. */
data class RecordUsage(
    val transactions: Long = 0,
    val rules: Long = 0,
    val childCategories: Long = 0,
    val schedules: Long = 0,
    val balanceMinor: Long? = null,
    val budgetedMonths: Long = 0,
) {
    /** Whether deleting the record leaves something to move, as Actual asks for a category: transactions or a budgeted amount. */
    val needsTransfer: Boolean get() = transactions > 0 || budgetedMonths > 0
}
