package app.tandemforactual.data.migration

import app.tandemforactual.data.counting.STARTING_BALANCE_PAYEE
import kotlin.math.abs

private const val COLUMN_DESTINATION = "destination_name"
private const val COLUMN_SOURCE_TYPE = "source_type"
private const val COLUMN_DESTINATION_TYPE = "destination_type"
private const val TYPE_WITHDRAWAL = "withdrawal"
private const val TYPE_DEPOSIT = "deposit"
private const val TYPE_TRANSFER = "transfer"
private const val TYPE_OPENING_BALANCE = "opening balance"

/** Accounts that owe money: a deposit from one is borrowed, a withdrawal to one pays it off. Kept off budget. */
private val LIABILITY_ACCOUNT_TYPES = setOf("loan", "debt", "mortgage")

/** Where both sides of an exchange between currencies go: they can't be linked, and neither is income or spending of note. */
private const val EXCHANGE_CATEGORY = "Transfer"

/** The category borrowed money arrives in when the file gives none, so it isn't counted as income. */
private const val LOAN_CATEGORY = "Loans"

/** Firefly III's own accounts for the far side of opening balances, reconciliations and liability credits. */
private val BOOKKEEPING_ACCOUNT_TYPES = setOf("initial balance account", "reconciliation account", "liability credit account")

/**
 * Firefly III CSV export adapter.
 * A `deposit` with a category is a candidate for income, which [prepareCommit] settles per category for the whole file.
 * A `transfer`, and money to or from a liability account, stage both sides. The rows Firefly books against its own
 * bookkeeping accounts go to the real account with the sign of the side it's on.
 * Prefers native `transaction_journal_id` / `internal_reference` for `imported_id`, and tracks distinct `currency_code` values.
 */
class FireflyCsvAdapter(
    headers: List<String>,
    private val expectedCurrency: String? = null,
    private val dateOrder: MigrationDateOrder = MigrationDateOrder.AUTO,
) {
    private val index = headers.mapIndexed { idx, name -> name.trim().lowercase() to idx }.toMap()
    private val occurrences = mutableMapOf<String, Int>()
    val seenCurrencies: MutableSet<String> = mutableSetOf()

    fun parse(cells: List<String>): RowParseResult {
        val rawDate = cell(cells, "date").take(ISO_DATE_LENGTH)
        val date = parseMigrationDate(rawDate, dateOrder)
        val skipReason =
            when {
                date == null -> "invalid_date"
                date < MIN_ACTUAL_DATE -> "date_before_1995"
                currencyMismatch(cell(cells, "currency_code")) -> "currency_mismatch"
                else -> null
            }
        if (skipReason != null) return RowParseResult.Skip(skipReason)
        val rawAmount = parseMinorUnits(cell(cells, "amount")) ?: return RowParseResult.Skip("invalid_amount")
        val row = stagedRow(cells, date!!, rawAmount)
        return sides(cells, row)
    }

    private fun sides(
        cells: List<String>,
        row: StagedTransaction,
    ): RowParseResult {
        val type = cell(cells, "type").lowercase()
        val source = cell(cells, "source_name")
        val destination = cell(cells, COLUMN_DESTINATION)
        val borrowed = type == TYPE_DEPOSIT && isType(cells, COLUMN_SOURCE_TYPE, LIABILITY_ACCOUNT_TYPES)
        val repaid = type == TYPE_WITHDRAWAL && isType(cells, COLUMN_DESTINATION_TYPE, LIABILITY_ACCOUNT_TYPES)
        val moved = type == TYPE_TRANSFER || repaid
        return when {
            borrowed && source.isNotEmpty() && source != row.accountName -> loanSides(row, source)
            !moved || destination.isEmpty() || destination == row.accountName -> RowParseResult.Ok(row)
            else -> transferSides(cells, row, destination)
        }
    }

    private fun stagedRow(
        cells: List<String>,
        date: String,
        rawAmount: Long,
    ): StagedTransaction {
        val type = cell(cells, "type").lowercase()
        val account = fireflyAccount(cells, type)
        val amount = fireflyAmount(cells, rawAmount, type, account)
        val opening = type == TYPE_OPENING_BALANCE
        val payee = if (opening) STARTING_BALANCE_PAYEE else fireflyPayee(cells, type)
        val category = cell(cells, "category").ifEmpty { cell(cells, "category_name") }.ifEmpty { null }
        val notes = combineNotesAndTags(cell(cells, "notes").ifEmpty { cell(cells, "description") }, cell(cells, "tags"))
        val nativeId =
            cell(cells, "transaction_journal_id")
                .ifEmpty { cell(cells, "journal_id") }
                .ifEmpty { cell(cells, "internal_reference") }
                .ifEmpty { null }
        val typeColumn = if (account == cell(cells, "source_name")) COLUMN_SOURCE_TYPE else COLUMN_DESTINATION_TYPE
        return StagedTransaction(
            source = MigrationSource.FIREFLY,
            accountName = account,
            dateIso = date,
            amountMinor = amount,
            payeeName = payee,
            importedPayee = payee,
            categoryName = category,
            notes = notes,
            importedId =
                nativeId?.let { "firefly:$it" }
                    ?: occurrenceImportedId("firefly", account, date, amount, payee.orEmpty(), occurrences),
            income = type == TYPE_DEPOSIT && category != null,
            openingBalance = opening,
            offBudgetAccount = isType(cells, typeColumn, LIABILITY_ACCOUNT_TYPES),
        )
    }

    private fun loanSides(
        received: StagedTransaction,
        lender: String,
    ): RowParseResult {
        val borrower =
            received.copy(
                payeeName = lender,
                importedPayee = lender,
                categoryName = received.categoryName ?: LOAN_CATEGORY,
                income = false,
                transferAccount = lender,
                transferKey = received.importedId,
            )
        val loan =
            borrower.copy(
                accountName = lender,
                categoryName = null,
                offBudgetAccount = true,
                amountMinor = -received.amountMinor,
                payeeName = received.accountName,
                importedPayee = received.accountName,
                importedId = "${received.importedId}:loan",
                transferAccount = received.accountName,
            )
        return RowParseResult.Ok(borrower, loan)
    }

    private fun transferSides(
        cells: List<String>,
        outgoing: StagedTransaction,
        destination: String,
    ): RowParseResult {
        val foreign = cell(cells, "foreign_currency_code").uppercase()
        val exchanged = foreign.isNotEmpty() && foreign != cell(cells, "currency_code").uppercase()
        val received =
            if (exchanged) parseMinorUnits(cell(cells, "foreign_amount")) else outgoing.amountMinor
        val incoming =
            outgoing.copy(
                accountName = destination,
                amountMinor = abs(received ?: 0L),
                payeeName = outgoing.accountName,
                importedPayee = outgoing.accountName,
                categoryName = null,
                offBudgetAccount = isType(cells, COLUMN_DESTINATION_TYPE, LIABILITY_ACCOUNT_TYPES),
                importedId = "${outgoing.importedId}:in",
                transferAccount = outgoing.accountName,
                transferKey = outgoing.importedId,
            )
        if (!exchanged) {
            return RowParseResult.Ok(outgoing.copy(transferAccount = destination, transferKey = outgoing.importedId), incoming)
        }
        val unlinked = { side: StagedTransaction ->
            side.copy(categoryName = side.categoryName ?: EXCHANGE_CATEGORY, transferAccount = null, transferKey = null)
        }
        val unexpected = expectedCurrency != null && foreign != expectedCurrency.uppercase()
        return if (received == null || unexpected) {
            RowParseResult.Ok(unlinked(outgoing), counterpartSkipped = "currency_mismatch")
        } else {
            RowParseResult.Ok(unlinked(outgoing), unlinked(incoming))
        }
    }

    private fun currencyMismatch(raw: String): Boolean {
        val code = raw.uppercase()
        if (code.isEmpty()) return false
        seenCurrencies += code
        return expectedCurrency != null && code != expectedCurrency.uppercase()
    }

    private fun fireflyAmount(
        cells: List<String>,
        rawAmount: Long,
        type: String,
        account: String,
    ): Long =
        when {
            type == TYPE_WITHDRAWAL || type == TYPE_TRANSFER -> -abs(rawAmount)
            type == TYPE_DEPOSIT -> abs(rawAmount)
            isType(cells, COLUMN_DESTINATION_TYPE, BOOKKEEPING_ACCOUNT_TYPES) -> -abs(rawAmount)
            isType(cells, COLUMN_SOURCE_TYPE, BOOKKEEPING_ACCOUNT_TYPES) && account == cell(cells, COLUMN_DESTINATION) -> abs(rawAmount)
            else -> rawAmount
        }

    private fun fireflyAccount(
        cells: List<String>,
        type: String,
    ): String {
        val source = cell(cells, "source_name")
        val destination = cell(cells, COLUMN_DESTINATION)
        val intoDestination = type == TYPE_DEPOSIT || isType(cells, COLUMN_SOURCE_TYPE, BOOKKEEPING_ACCOUNT_TYPES)
        val account = if (intoDestination) destination.ifEmpty { source } else source.ifEmpty { destination }
        return account.ifEmpty { "Imported Account" }
    }

    private fun isType(
        cells: List<String>,
        column: String,
        types: Set<String>,
    ): Boolean = cell(cells, column).lowercase() in types

    private fun fireflyPayee(
        cells: List<String>,
        type: String,
    ): String? =
        when (type) {
            TYPE_DEPOSIT -> cell(cells, "source_name")
            else -> cell(cells, COLUMN_DESTINATION)
        }.ifEmpty { cell(cells, "description") }.ifEmpty { null }

    private fun cell(
        cells: List<String>,
        name: String,
    ): String = index[name]?.let { cells.getOrNull(it) }?.trim().orEmpty()
}
