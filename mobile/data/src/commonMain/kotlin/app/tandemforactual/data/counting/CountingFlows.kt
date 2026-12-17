package app.tandemforactual.data.counting

/** Outflows with no category: not spending, as in Actual's budget, but counted so the person can be told about them. */
data class UncategorizedOutflow(
    val count: Int,
    val amountMinor: Long,
)

/**
 * Money in and out over [window], in the budget's currency. Spending is net of refunds, so a category can be negative.
 * [unconverted] holds counted amounts, by currency, that had no exchange rate and are left out of every total here.
 */
data class CountedFlows(
    val window: CountingWindow,
    val spendingByCategory: Map<String, Long>,
    val incomeByCategory: Map<String, Long>,
    val uncategorizedIncomeMinor: Long,
    val uncategorizedOutflow: UncategorizedOutflow,
    val unconverted: Map<String, Long>,
    val approximate: Boolean,
) {
    val spendingMinor: Long get() = spendingByCategory.values.sum()

    val incomeMinor: Long get() = incomeByCategory.values.sum() + uncategorizedIncomeMinor
}

/** How a counted row counts: spending in its category, income, or an uncategorized deposit or outflow. */
enum class FlowKind { SPENDING, INCOME, UNCATEGORIZED_IN, UNCATEGORIZED_OUT }

/** One counted row: [amountMinor] is its signed amount in the budget's currency, so spending is negative and a refund positive. */
data class CountedRow(
    val transaction: CountedTransaction,
    val kind: FlowKind,
    val amountMinor: Long,
)

/** Every row [Counting.flows] counts over a window, and the amounts left out for want of a rate. */
data class CountedRows(
    val rows: List<CountedRow>,
    val unconverted: Map<String, Long>,
    val approximate: Boolean,
)

/** Whether [tx] is a flow at all: a split line or plain row in an on-budget account, not a transfer between two of them. */
internal fun CountingBook.isFlow(
    tx: CountedTransaction,
    window: CountingWindow,
): Boolean {
    val betweenOnBudget = tx.transferAccountId != null && onBudget(tx.transferAccountId)
    return !tx.isParent && !betweenOnBudget && onBudget(tx.accountId) && window.contains(tx.date)
}

internal fun flowKind(
    tx: CountedTransaction,
    category: CountedCategory?,
    options: CountingOptions,
): FlowKind? =
    when {
        tx.categoryId == null -> uncategorizedKind(tx)
        category == null -> null
        category.income -> FlowKind.INCOME.takeUnless { category.startingBalances || tx.startingBalance }
        else -> FlowKind.SPENDING.takeIf { spendingCounts(tx, category, options) }
    }

private fun uncategorizedKind(tx: CountedTransaction): FlowKind? =
    when {
        tx.startingBalance || tx.amountMinor == 0L -> null
        tx.amountMinor > 0L -> FlowKind.UNCATEGORIZED_IN
        else -> FlowKind.UNCATEGORIZED_OUT
    }

private fun spendingCounts(
    tx: CountedTransaction,
    category: CountedCategory,
    options: CountingOptions,
): Boolean {
    val hiddenOk = options.hiddenCategoriesInSpending || !category.hidden
    return hiddenOk && (options.offBudgetTransfersAsSpending || tx.transferAccountId == null)
}

internal class FlowTally(
    private val counted: CountedRows,
) {
    private val spending = LinkedHashMap<String, Long>()
    private val income = LinkedHashMap<String, Long>()
    private var uncategorizedIn = 0L
    private var outCount = 0
    private var outAmount = 0L

    fun add(row: CountedRow) {
        val amount = row.amountMinor
        val category = row.transaction.categoryId.orEmpty()
        when (row.kind) {
            FlowKind.SPENDING -> {
                spending[category] = (spending[category] ?: 0L) - amount
            }

            FlowKind.INCOME -> {
                income[category] = (income[category] ?: 0L) + amount
            }

            FlowKind.UNCATEGORIZED_IN -> {
                uncategorizedIn += amount
            }

            FlowKind.UNCATEGORIZED_OUT -> {
                outCount++
                outAmount -= amount
            }
        }
    }

    fun flows(window: CountingWindow): CountedFlows =
        CountedFlows(
            window,
            spending.toMap(),
            income.toMap(),
            uncategorizedIn,
            UncategorizedOutflow(outCount, outAmount),
            counted.unconverted,
            counted.approximate,
        )
}
