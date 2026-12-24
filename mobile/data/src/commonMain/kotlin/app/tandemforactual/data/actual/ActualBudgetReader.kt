package app.tandemforactual.data.actual

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.SUNDAY
import app.tandemforactual.data.planning.TaggedPayment
import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlinx.serialization.json.JsonObject

/** One budget entity, shaped exactly like the records Tandem's API built with `@actual-app/api`. */
data class ActualRecord(
    val type: String,
    val id: String,
    val body: JsonObject,
    val revision: String,
)

data class ActualSnapshot(
    val records: List<ActualRecord>,
    val displaySettings: BudgetDisplaySettings,
)

/** The records of a snapshot after [ActualBudgetReader.readMapped] turned each into a [T]. */
class MappedSnapshot<T>(
    val records: List<T>,
    val displaySettings: BudgetDisplaySettings,
)

/** Reads a synced Actual database into Tandem's budget records, with budget months computed on the device. */
class ActualBudgetReader(
    internal val db: ActualDatabase,
    internal val release: () -> ActualRelease = { ActualRelease.entries.last() },
) {
    /** [today] is the device's local date as `YYYY-MM-DD`; it sets the current month. */
    fun read(today: String): ActualSnapshot = readMapped(today) { it }.let { ActualSnapshot(it.records, it.displaySettings) }

    /** Like [read], but each transaction is passed through [transform] as it is read, so only the results are kept. */
    fun <T> readMapped(
        today: String,
        transform: (ActualRecord) -> T,
    ): MappedSnapshot<T> {
        val preferences = preferences()
        val lists = ActualListRecords(db)
        val budget = ActualCategoryRecords(db, release())
        val recurring = ActualRecurringRecords(db)
        val records = mutableListOf<ActualRecord>()
        records += lists.accountGroups()
        val notes = budget.notes()
        records += lists.accounts(notes)
        val categories = budget.categories()
        val groups = budget.groups(categories)
        groups.forEach { records += budgetRecord("category-group", withNote(it.external(), notes[it.id])) }
        categories.forEach { records += budgetRecord("category", withNote(it.external(), notes[it.id])) }
        records += lists.payees()
        records += lists.tags()
        records += lists.dashboards()
        val rules = recurring.rules()
        recurring.schedules(rules).forEach { records += budgetRecord("schedule", it) }
        rules.forEach { records += budgetRecord("rule", it) }
        budget.budgetMonths(today, preferences, groups, notes).forEach { (month, body) ->
            records +=
                budgetRecord("budget-month", body, month)
        }
        val mapped = records.mapTo(ArrayList(records.size), transform)
        ActualTransactionRecords(db).streamTo { mapped += transform(it) }
        return MappedSnapshot(mapped, budgetDisplaySettings(preferences))
    }

    internal fun preferences(): Map<String, String?> =
        db.query("SELECT id, value FROM preferences").associate { it["id"] as String to it["value"] as String? }

    /** Every transaction between two dates as CSV, in Actual's export columns, newest first. */
    fun exportCsv(
        from: String,
        to: String,
    ): String {
        val rows =
            db.query(
                "SELECT t.date, a.name AS account, p.name AS payee, c.name AS category, t.amount, t.notes, t.cleared, t.reconciled " +
                    "FROM v_transactions t LEFT JOIN accounts a ON a.id = t.account LEFT JOIN payees p ON p.id = t.payee " +
                    "LEFT JOIN categories c ON c.id = t.category WHERE t.is_parent = 0 AND t.date >= ? AND t.date <= ? " +
                    "ORDER BY t.date DESC, t.sort_order DESC",
                ActualDates.toInt(from),
                ActualDates.toInt(to),
            )
        return (listOf("Date,Account,Payee,Category,Amount,Notes,Status") + rows.map(::csvLine)).joinToString("\n") + "\n"
    }

    /** Every transaction in an account except its starting balance, oldest first, with its payee and transfer account. */
    fun accountMovements(accountId: String): List<AccountMovement> =
        db
            .query(
                "SELECT t.date, t.amount, t.notes, t.payee AS payee_id, p.name AS payee, p.transfer_acct AS other FROM v_transactions t " +
                    "LEFT JOIN payees p ON p.id = t.payee WHERE t.account = ? AND t.is_parent = 0 AND t.starting_balance_flag = 0 " +
                    "AND t.amount != 0 ORDER BY t.date",
                accountId,
            ).map { row ->
                AccountMovement(
                    ActualMonths.dateString((row["date"] as Number).toLong()),
                    (row["amount"] as Number).toLong(),
                    (row["payee"] as String?)?.takeIf { it.isNotEmpty() },
                    (row["notes"] as String?)?.takeIf { it.isNotEmpty() },
                    row["other"] as String?,
                    row["payee_id"] as String?,
                )
            }

    /** The date of an account's first transaction, its starting balance included, or null when it has none. */
    fun accountStartDate(accountId: String): String? {
        val first = db.first("SELECT MIN(date) AS first FROM v_transactions WHERE account = ? AND is_parent = 0", accountId)?.get("first")
        return (first as Number?)?.let { ActualMonths.dateString(it.toLong()) }
    }

    /** Money-in transactions on or after [fromDate] whose notes carry `#`[tag], newest first. */
    fun taggedPayments(
        tag: String,
        fromDate: String,
    ): List<TaggedPayment> =
        db
            .query(
                "SELECT id, date, amount, notes FROM v_transactions WHERE amount > 0 AND is_parent = 0 AND date >= ? AND notes LIKE ? " +
                    "ORDER BY date DESC",
                fromDate.replace("-", "").toInt(),
                "%#$tag%",
            ).map { row ->
                TaggedPayment(
                    row["id"] as String,
                    ActualDates.fromInt((row["date"] as Number).toLong()),
                    (row["amount"] as Number).toLong(),
                    row["notes"] as String,
                )
            }.filter { it.hasTag(tag) }

    /** One transaction record with its revision, by Actual id or Tandem id. */
    fun transactionRecord(id: String): ActualRecord? = ActualTransactionRecords(db).record(id)

    /** One transaction as the API's `readTransaction` returns it, by Actual id or Tandem id. */
    fun transaction(id: String): JsonObject? = ActualTransactionRecords(db).byId(id)
}

/** A payee, account or other field that a spreadsheet would read as a formula gets a leading quote. */
private fun csvText(value: Any?): String {
    val text = value?.toString().orEmpty()
    return if (text.firstOrNull()?.let { it in "=+-@\t\r" } == true) "'$text" else text
}

private fun csvCell(value: Any?): String {
    val text = value?.toString().orEmpty()
    return if (text.any { it in csvQuoted }) "\"" + text.replace("\"", "\"\"") + "\"" else text
}

private fun csvStatus(row: Row): String =
    when {
        (row["reconciled"] as Number?)?.toLong() == 1L -> "Reconciled"
        (row["cleared"] as Number?)?.toLong() == 1L -> "Cleared"
        else -> "Not cleared"
    }

private fun csvLine(row: Row): String =
    listOf(
        ActualDates.fromInt((row["date"] as Number).toLong()),
        csvText(row["account"]),
        csvText(row["payee"]),
        csvText(row["category"]),
        ActualAmounts.plainText((row["amount"] as Number).toLong()),
        csvText(row["notes"]),
        csvStatus(row),
    ).joinToString(",", transform = ::csvCell)

private val csvQuoted = setOf(',', '"', '\n', '\r')

private const val FEATURE_FLAG = "flags."

/** Actual's experimental features that are on: a `flags.` preference reading `true`, as Actual's `useFeatureFlag` reads it. */
private fun enabledFlags(preferences: Map<String, String?>): Set<String> =
    preferences.keys
        .filter { it.startsWith(FEATURE_FLAG) && preferences[it] == "true" }
        .mapTo(mutableSetOf()) { it.removePrefix(FEATURE_FLAG) }

private val numberFormats = setOf("comma-dot", "dot-comma", "space-comma", "apostrophe-dot", "comma-dot-in")

/**
 * The display settings Actual's `useFormat` reads: a currency only when `defaultCurrencyCode` names one in its table, whatever
 * `flags.currency` says, comma-dot unless another number format is set, and the symbol before the amount unless set after.
 */
internal fun budgetDisplaySettings(preferences: Map<String, String?>): BudgetDisplaySettings {
    val configured = preferences["defaultCurrencyCode"]?.takeIf { it in ACTUAL_CURRENCIES }
    val metadata = configured?.let(ACTUAL_CURRENCIES::getValue) ?: NO_ACTUAL_CURRENCY
    return BudgetDisplaySettings(
        currencyCode = configured.orEmpty(),
        currencySymbol = metadata.symbol,
        currencyFractionDigits = metadata.decimalPlaces,
        numberFormat = preferences["numberFormat"]?.takeIf { it in numberFormats } ?: NO_ACTUAL_CURRENCY.numberFormat,
        hideFraction = preferences["hideFraction"] == "true",
        currencySymbolPosition = if (preferences["currencySymbolPosition"] == "after") "after" else "before",
        currencySpaceBetweenAmountAndSymbol = preferences["currencySpaceBetweenAmountAndSymbol"] == "true",
        budgetType = if (preferences["budgetType"] == "tracking") "tracking" else "envelope",
        enabledFlags = enabledFlags(preferences),
        firstDayOfWeekIdx =
            preferences["firstDayOfWeekIdx"]?.toIntOrNull()?.takeIf { it in SUNDAY until CivilCalendar.DAYS_PER_WEEK } ?: SUNDAY,
        upcomingLength = preferences[UPCOMING_LENGTH_PREF]?.takeIf { it.isNotEmpty() } ?: DEFAULT_UPCOMING_LENGTH,
    )
}
