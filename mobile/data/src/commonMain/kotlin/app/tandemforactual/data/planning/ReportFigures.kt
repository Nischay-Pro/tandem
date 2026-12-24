package app.tandemforactual.data.planning

/** What the entries of one row or interval add up to: each side's money and how many entries made it. */
internal class ReportSums {
    var assets = 0L
        private set
    var debts = 0L
        private set
    var deposits = 0
        private set
    var payments = 0
        private set

    fun add(
        amountMinor: Long,
        deposit: Boolean,
    ) {
        if (deposit) {
            assets += amountMinor
            deposits++
        } else {
            debts += amountMinor
            payments++
        }
    }

    fun add(other: ReportSums) {
        assets += other.assets
        debts += other.debts
        deposits += other.deposits
        payments += other.payments
    }
}

/**
 * A report's entries added up as they arrive, for each row and each of its intervals, in the order the rows first
 * appear, so no entry is kept.
 */
internal class ReportFigures(
    private val split: ReportInterval,
    private val weekStart: Int,
) {
    private val total = LinkedHashMap<ReportSlot, ReportSums>()
    private val byKey = HashMap<ReportSlot, HashMap<String, ReportSums>>()

    /** The rows that have an entry, in the order their first one arrived. */
    val slots: Set<ReportSlot> get() = total.keys

    fun add(entry: ReportEntry) {
        total.getOrPut(entry.slot, ::ReportSums).add(entry.amountMinor, entry.deposit)
        byKey
            .getOrPut(entry.slot, ::HashMap)
            .getOrPut(ReportIntervals.keyOf(split, entry.date, weekStart), ::ReportSums)
            .add(entry.amountMinor, entry.deposit)
    }

    fun of(slot: ReportSlot): ReportSums? = total[slot]

    fun of(
        slot: ReportSlot,
        key: String,
    ): ReportSums? = byKey[slot]?.get(key)

    fun intervals(slot: ReportSlot): Map<String, ReportSums> = byKey[slot].orEmpty()
}
