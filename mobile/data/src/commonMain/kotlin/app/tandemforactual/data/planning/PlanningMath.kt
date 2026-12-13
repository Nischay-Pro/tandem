package app.tandemforactual.data.planning

/** A payoff estimate from supplied terms only: whole months and total interest, rounded to the minor unit. */
data class PayoffEstimate(
    val months: Int,
    val totalInterestMinor: Long,
)

data class DebtInput(
    val id: String,
    val balanceMinor: Long,
    val aprBasisPoints: Int,
    val minimumMinor: Long,
)

/** One month of a loan's repayment: what was paid, how it split into interest and principal, and what was left. */
data class AmortisationRow(
    val month: Int,
    val paymentMinor: Long,
    val interestMinor: Long,
    val principalMinor: Long,
    val balanceMinor: Long,
)

enum class PayoffStrategy { AVALANCHE, SNOWBALL }

/** A month-by-month payoff: when each debt is cleared, the total interest, and the remaining balance after each month. */
data class DebtPlan(
    val months: Int,
    val totalInterestMinor: Long,
    val payoffMonth: Map<String, Int>,
    val order: List<String>,
    val balances: List<Long>,
)

object PlanningMath {
    private const val MAX_MONTHS = 600

    /** A year's rate in basis points, spread over its months. */
    private const val BASIS_POINT_MONTHS = WHOLE_BASIS_POINTS.toLong() * MONTHS_PER_YEAR

    /**
     * Months to repay [balanceMinor] at [aprBasisPoints] with a fixed [paymentMinor], compounding monthly. Null when the
     * payment never covers the interest or the debt would outlast fifty years, so no false payoff date is shown.
     */
    fun payoff(
        balanceMinor: Long,
        aprBasisPoints: Int,
        paymentMinor: Long,
    ): PayoffEstimate? {
        if (balanceMinor <= 0) return PayoffEstimate(0, 0)
        if (paymentMinor <= 0) return null
        var balance = balanceMinor
        var interest = 0L
        var months = 0
        var covered = true
        while (balance > 0 && covered && months <= MAX_MONTHS) {
            val charge = monthlyInterest(balance, aprBasisPoints)
            covered = charge < paymentMinor
            interest += charge
            balance = balance + charge - paymentMinor
            months++
        }
        return PayoffEstimate(months, interest).takeIf { covered && months <= MAX_MONTHS }
    }

    /**
     * The month-by-month repayment of [balanceMinor] at [aprBasisPoints] with a fixed [paymentMinor], the last month
     * paying only what is left. Null for the same reasons [payoff] is.
     */
    fun amortisation(
        balanceMinor: Long,
        aprBasisPoints: Int,
        paymentMinor: Long,
    ): List<AmortisationRow>? {
        if (payoff(balanceMinor, aprBasisPoints, paymentMinor) == null) return null
        val rows = mutableListOf<AmortisationRow>()
        var balance = balanceMinor
        while (balance > 0) {
            val charge = monthlyInterest(balance, aprBasisPoints)
            val payment = minOf(paymentMinor, balance + charge)
            balance = balance + charge - payment
            rows += AmortisationRow(rows.size + 1, payment, charge, payment - charge, balance)
        }
        return rows
    }

    /**
     * Pays every minimum each month and puts [extraMinor], plus minimums freed by debts already paid off, on the target
     * debt: highest APR first for avalanche, smallest balance first for snowball. Null when the payments never cover the
     * interest or the plan would run past fifty years.
     */
    fun plan(
        debts: List<DebtInput>,
        extraMinor: Long,
        strategy: PayoffStrategy,
    ): DebtPlan? {
        val order = payoffOrder(debts, strategy)
        val run = DebtRun(debts, order, debts.sumOf { it.minimumMinor } + extraMinor.coerceAtLeast(0))
        var month = 0
        var covered = true
        while (covered && run.anyOwed()) {
            month++
            covered = month <= MAX_MONTHS && run.payMonth(month)
        }
        return if (covered) DebtPlan(month, run.interest, run.payoffMonth, order, run.balances) else null
    }

    private fun payoffOrder(
        debts: List<DebtInput>,
        strategy: PayoffStrategy,
    ): List<String> =
        when (strategy) {
            PayoffStrategy.AVALANCHE -> {
                debts.sortedWith(
                    compareByDescending<DebtInput> { it.aprBasisPoints }.thenBy { it.balanceMinor },
                )
            }

            PayoffStrategy.SNOWBALL -> {
                debts.sortedWith(compareBy<DebtInput> { it.balanceMinor }.thenByDescending { it.aprBasisPoints })
            }
        }.map { it.id }

    /** Every debt's balance as months are paid: each minimum first, then the rest of [budget] on the debts in [order]. */
    private class DebtRun(
        private val debts: List<DebtInput>,
        private val order: List<String>,
        private val budget: Long,
    ) {
        private val balance = debts.associate { it.id to it.balanceMinor.coerceAtLeast(0) }.toMutableMap()
        val payoffMonth = balance.filterValues { it == 0L }.mapValues { 0 }.toMutableMap()
        val balances = mutableListOf<Long>()
        var interest = 0L

        fun anyOwed(): Boolean = balance.values.any { it > 0 }

        /** Pays [month]; false when the payments don't even cover the interest. */
        fun payMonth(month: Int): Boolean {
            val (available, charged) = payMinimums()
            if (available <= 0 && charged >= budget) return false
            interest += charged
            payExtra(available)
            balance.filterValues { it == 0L }.keys.forEach { payoffMonth.getOrPut(it) { month } }
            balances += balance.values.sum()
            return true
        }

        /** Adds each owed debt's interest and pays its minimum; returns the budget left and the interest charged. */
        private fun payMinimums(): Pair<Long, Long> {
            var available = budget
            var charged = 0L
            for (debt in debts) {
                val owed = balance.getValue(debt.id)
                if (owed == 0L) continue
                val charge = monthlyInterest(owed, debt.aprBasisPoints)
                charged += charge
                val pay = minOf(owed + charge, debt.minimumMinor)
                balance[debt.id] = owed + charge - pay
                available -= pay
            }
            return available to charged
        }

        private fun payExtra(extra: Long) {
            var available = extra
            for (id in order) {
                if (available <= 0) break
                val pay = minOf(balance.getValue(id), available)
                balance[id] = balance.getValue(id) - pay
                available -= pay
            }
        }
    }

    /** How much to set aside each month to reach [targetMinor] from [savedMinor] in [monthsLeft] months, rounded up. */
    fun monthlyToTarget(
        targetMinor: Long,
        savedMinor: Long,
        monthsLeft: Int,
    ): Long {
        val remaining = (targetMinor - savedMinor).coerceAtLeast(0)
        if (remaining == 0L) return 0
        val months = monthsLeft.coerceAtLeast(1).toLong()
        return remaining / months + if (remaining % months == 0L) 0L else 1L
    }

    /** Whole months from [fromIsoDate] to [toIsoDate] (yyyy-MM-dd), counting a partial month as one. */
    fun monthsBetween(
        fromIsoDate: String,
        toIsoDate: String,
    ): Int {
        val (fy, fm, fd) = fromIsoDate.split('-').map(String::toInt)
        val (ty, tm, td) = toIsoDate.split('-').map(String::toInt)
        val months = (ty - fy) * MONTHS_PER_YEAR + (tm - fm) + if (td > fd) 1 else 0
        return months.coerceAtLeast(0)
    }

    /** A month's interest on [balanceMinor] at a yearly [aprBasisPoints], rounded half up. */
    private fun monthlyInterest(
        balanceMinor: Long,
        aprBasisPoints: Int,
    ): Long = roundDiv(balanceMinor * aprBasisPoints, BASIS_POINT_MONTHS)

    private fun roundDiv(
        value: Long,
        divisor: Long,
    ): Long = (value + divisor / 2) / divisor
}
