package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity

/** The text a search looks for, with the ids of the payees, accounts and categories whose shown names hold it. */
data class ActivitySearchText(
    val needle: String,
    val amount: Long? = null,
    val datePrefixes: List<String> = emptyList(),
    val payeeIds: Set<String> = emptySet(),
    val payeeNone: Boolean = false,
    val accountIds: Set<String> = emptySet(),
    val categoryIds: Set<String> = emptySet(),
    val categoryNone: Boolean = false,
    val payeeDeleted: Boolean = false,
    val accountNone: Boolean = false,
    val accountDeleted: Boolean = false,
    val categoryDeleted: Boolean = false,
)

/** Whether a split is shown by its parts alone, or also by itself when none of its parts is found. */
enum class ActivitySplits { PARTS_ONLY, PARENTS_TOO }

/**
 * What the shown names depend on beyond the row: the ids the budget still holds (a row pointing at another shows the
 * "deleted" name), the off-budget accounts (their rows show no category), the payees that make a row a transfer,
 * and the category a queued transfer moves a row to. A set left null is not used.
 */
data class ActivitySearchLabels(
    val payees: Set<String> = emptySet(),
    val accounts: Set<String> = emptySet(),
    val categories: Set<String> = emptySet(),
    val offBudgetAccounts: Set<String> = emptySet(),
    val transferPayees: Set<String> = emptySet(),
    val categoryRemap: Map<String, String> = emptyMap(),
)

/** Which dates a search takes: a month of any year, a day of any year, or a range with either end open. */
data class ActivitySearchDates(
    val start: String? = null,
    val end: String? = null,
    val monthOfYear: Int? = null,
    val monthDay: String? = null,
)

enum class ActivityIdColumn(
    internal val column: String,
) {
    PAYEE("payeeId"),
    ACCOUNT("accountId"),
    CATEGORY("categoryId"),
    RECORD("recordId"),
}

enum class ActivityStatusColumn(
    internal val column: String,
) {
    CLEARED("cleared"),
    RECONCILED("reconciled"),
    APPROVED("approved"),
    MATCHED("matched"),
}

enum class ActivityAmountBound { IS, AT_LEAST, AT_MOST }

/** One condition of a search; every clause has to hold. */
sealed interface ActivitySearchClause {
    data class Text(
        val text: ActivitySearchText,
    ) : ActivitySearchClause

    data class PayeeContains(
        val needle: String,
        val payeeIds: Set<String>,
        val payeeNone: Boolean,
        val payeeDeleted: Boolean = false,
    ) : ActivitySearchClause

    data class NotesContain(
        val needle: String,
    ) : ActivitySearchClause

    data class Tag(
        val tag: String,
    ) : ActivitySearchClause

    data class TagSet(
        val included: List<String>,
        val excluded: List<String>,
    ) : ActivitySearchClause

    /**
     * The column is one of [ids], null when [orNull], an id the budget no longer holds when [orDeleted], or a part with
     * no category when [orUncategorized] (which the counting rule then narrows to those that need one); with [negate],
     * anything but [ids], nulls included.
     */
    data class Ids(
        val column: ActivityIdColumn,
        val ids: Set<String>,
        val negate: Boolean = false,
        val orNull: Boolean = false,
        val orDeleted: Boolean = false,
        val orUncategorized: Boolean = false,
    ) : ActivitySearchClause

    data class Dates(
        val dates: ActivitySearchDates,
    ) : ActivitySearchClause

    /** The date starts with [prefix]. */
    data class DatePrefix(
        val prefix: String,
    ) : ActivitySearchClause

    data class Amount(
        val outflow: Boolean,
        val bound: ActivityAmountBound,
        val minor: Long,
    ) : ActivitySearchClause

    data class Status(
        val column: ActivityStatusColumn,
        val value: Boolean,
    ) : ActivitySearchClause

    data class Transfer(
        val value: Boolean,
    ) : ActivitySearchClause

    /** Never holds, for a filter whose value can't be read. */
    data object Never : ActivitySearchClause
}

/**
 * A search as the database answers it. The query holds when [text] does (or always, with no text) and [dates] either
 * hold or, unless [explicitDate], [text] does; [tag] has to be one of the notes' tags; then every clause holds.
 */
data class ActivitySearchSpec(
    val text: ActivitySearchText? = null,
    val dates: ActivitySearchDates? = null,
    val explicitDate: Boolean = false,
    val tag: String? = null,
    val clauses: List<ActivitySearchClause> = emptyList(),
    val impossible: Boolean = false,
    val labels: ActivitySearchLabels = ActivitySearchLabels(),
    val splits: ActivitySplits = ActivitySplits.PARTS_ONLY,
    /** Whether a split is found only by its parts, as a filter on a category, payee or tag set asks. */
    val partsOnly: Boolean = false,
    /** Keeps only the rows counting sees as income or spending, decided on each step's matches. */
    val counted: ActivityCountedRule? = null,
)

/** What narrows a read to one group of an order: a payee, rows with none, rows of a payee the budget no longer holds, or an amount. */
sealed interface ActivityScanFilter {
    data class Payees(
        val ids: Set<String>,
    ) : ActivityScanFilter

    data object NoPayee : ActivityScanFilter

    data class UnknownPayee(
        val held: Set<String>,
    ) : ActivityScanFilter

    /** The rows whose amount is [value] or minus it. */
    data class AbsAmount(
        val value: Long,
    ) : ActivityScanFilter
}

/** The rows any of [anyOf] takes; in a grouped order each group is read newest first before the next one. */
data class ActivityScanGroup(
    val anyOf: List<ActivityScanFilter>,
)

/**
 * How a search reads: by date going [older] or newer, or group by group with each group read newest first. [key] says
 * which order it is, so asking for the same one again is told apart from a new one.
 */
class ActivityScanOrder(
    val key: Any,
    val older: Boolean = true,
    val groupCount: Int = 0,
    val groupOf: (BudgetRecordEntity) -> Int = { 0 },
    val group: (Int) -> ActivityScanGroup? = { null },
) {
    override fun equals(other: Any?): Boolean = other is ActivityScanOrder && other.key == key && other.older == older

    override fun hashCode(): Int = 31 * key.hashCode() + older.hashCode()
}

/** Rows read in an order, and the last of them when there are more to read after it. */
class ActivityGroupedPage(
    val rows: List<BudgetRecordEntity>,
    val next: BudgetRecordEntity?,
)
