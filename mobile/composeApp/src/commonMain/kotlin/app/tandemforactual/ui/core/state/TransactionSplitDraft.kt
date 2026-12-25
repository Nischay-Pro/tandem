package app.tandemforactual.ui.core.state

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * One line of a split: part of the amount as typed, in its own category, with the notes and own payee a copied line keeps.
 * A [budgetTransfer] line moves money to another budget account, so it has that account's name and no category.
 */
internal data class SplitLine(
    val key: Int,
    val amountText: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val id: String? = null,
    val notes: String = "",
    val payeeId: String? = null,
    val budgetTransfer: Boolean = false,
)

/**
 * A transaction being split across categories, and which line's category the picker is choosing, if any. Amounts are
 * minor units in the direction of the form's unsigned total, so a negative line runs the other way (a refund inside a
 * purchase); [parse] reads a line's text in the budget's currency.
 */
internal data class TransactionSplitDraft(
    val lines: List<SplitLine>,
    val pickingLineKey: Int? = null,
) {
    fun amounts(parse: (String) -> Long?): List<Long?> = lines.map { line -> line.amountText.takeIf(String::isNotBlank)?.let(parse) }

    fun remaining(
        totalMinor: Long,
        parse: (String) -> Long?,
    ): Long = totalMinor - amounts(parse).sumOf { it ?: 0L }

    /**
     * Ready to save: one line or more, as in Actual, each with a non-zero amount and any category it needs, adding up to the
     * total exactly. Lines of an off-budget account need none.
     */
    fun isReady(
        totalMinor: Long,
        parse: (String) -> Long?,
        needsCategories: Boolean = true,
    ): Boolean =
        lines.isNotEmpty() &&
            lines.all { !needsCategories || it.budgetTransfer || it.categoryId.isNotBlank() } &&
            amounts(parse).all { it != null && it != 0L } &&
            remaining(totalMinor, parse) == 0L

    /** Adds an empty line at zero, as Actual does. */
    fun addLine(): TransactionSplitDraft = copy(lines = lines + SplitLine((lines.maxOfOrNull { it.key } ?: 0) + 1))

    /** Drops a line and leaves the others as they are, or null once none is left, when Actual stops splitting. */
    fun removeLine(key: Int): TransactionSplitDraft? = copy(lines = lines.filterNot { it.key == key }).takeIf { it.lines.isNotEmpty() }

    fun setAmount(
        key: Int,
        amountText: String,
    ): TransactionSplitDraft = copy(lines = lines.map { if (it.key == key) it.copy(amountText = amountText) else it })

    fun choosingCategoryFor(key: Int): TransactionSplitDraft = copy(pickingLineKey = key)

    /** Gives the line being picked the chosen category, and closes the picker. */
    fun pickCategory(
        id: String,
        name: String,
    ): TransactionSplitDraft =
        copy(
            lines = lines.map { if (it.key == pickingLineKey) it.copy(categoryId = id, categoryName = name) else it },
            pickingLineKey = null,
        )

    /** The lines to save over an existing split: Actual's id for each line kept, a signed amount and its category. */
    fun editedLines(
        parse: (String) -> Long?,
        income: Boolean,
    ): List<SplitEditLine> =
        lines.zip(signedLines(parse, income)).map { (line, signed) ->
            val unsent = line.takeIf { it.id == null }
            SplitEditLine(
                line.id,
                signed.first,
                signed.second.takeUnless { line.budgetTransfer },
                unsent?.notes.orEmpty(),
                unsent?.payeeId,
            )
        }

    /** The lines as signed amounts and categories for saving; spending lines are negative like the transaction. */
    fun signedLines(
        parse: (String) -> Long?,
        income: Boolean,
    ): List<Pair<Long, String>> =
        lines.zip(amounts(parse)).map { (line, amount) ->
            val unsigned = amount ?: 0L
            (if (income) unsigned else -unsigned) to line.categoryId
        }

    /** The draft as text for saved instance state, read back by [decode]. */
    fun encode(): String =
        buildJsonObject {
            pickingLineKey?.let { put("picking", it) }
            put(
                "lines",
                buildJsonArray {
                    lines.forEach { line ->
                        add(
                            buildJsonObject {
                                put("key", line.key)
                                put(AMOUNT_FIELD, line.amountText)
                                put(CATEGORY_FIELD, line.categoryId)
                                put("categoryName", line.categoryName)
                                line.id?.let { put(ID_FIELD, it) }
                                put(NOTES_FIELD, line.notes)
                                line.payeeId?.let { put(PAYEE_FIELD, it) }
                                put(BUDGET_TRANSFER_KEY, line.budgetTransfer)
                            },
                        )
                    }
                },
            )
        }.toString()

    companion object {
        private const val BUDGET_TRANSFER_KEY = "budgetTransfer"

        fun decode(text: String?): TransactionSplitDraft? {
            val saved = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null

            fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull
            val lines =
                (saved["lines"] as? JsonArray)?.mapNotNull { element ->
                    val line = element as? JsonObject ?: return@mapNotNull null
                    val key = (line["key"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    SplitLine(
                        key = key,
                        amountText = line.text(AMOUNT_FIELD).orEmpty(),
                        categoryId = line.text(CATEGORY_FIELD).orEmpty(),
                        categoryName = line.text("categoryName").orEmpty(),
                        id = line.text(ID_FIELD),
                        notes = line.text(NOTES_FIELD).orEmpty(),
                        payeeId = line.text(PAYEE_FIELD),
                        budgetTransfer = (line[BUDGET_TRANSFER_KEY] as? JsonPrimitive)?.booleanOrNull == true,
                    )
                } ?: return null
            return TransactionSplitDraft(lines, (saved["picking"] as? JsonPrimitive)?.intOrNull)
        }

        /** Starts a split with the form's category and whole amount on the first line, and an empty second line. */
        fun start(
            totalText: String,
            categoryId: String,
            categoryName: String,
        ) = TransactionSplitDraft(listOf(SplitLine(1, totalText, categoryId, categoryName), SplitLine(2)))
    }
}

/**
 * The line whose category the whole [totalMinor] can keep when it stops being split: the first, if it has the whole
 * amount or no amount is given out yet. Otherwise money of other lines, or of none, would move into that category.
 */
internal fun TransactionSplitDraft.wholeLine(
    totalMinor: Long,
    parse: (String) -> Long?,
): SplitLine? {
    val amounts = amounts(parse).map { it ?: 0L }
    return lines.firstOrNull()?.takeIf { amounts.first() in setOf(0L, totalMinor) && amounts.drop(1).all { it == 0L } }
}

/** Shows the amount typed into [key] in the budget's format; an empty or unreadable amount is left as it is. */
internal fun TransactionSplitDraft.finishAmount(
    key: Int,
    parse: (String) -> Long?,
    format: (Long) -> String,
): TransactionSplitDraft {
    val text = lines.firstOrNull { it.key == key }?.amountText.orEmpty()
    val typed = text.takeIf(String::isNotBlank)?.let(parse) ?: return this
    return setAmount(key, format(typed))
}

/**
 * One line of an edited split as it is sent: the existing line it replaces, if any, its signed amount and any category. A
 * line Actual doesn't have yet also carries its notes and own payee.
 */
internal data class SplitEditLine(
    val id: String?,
    val amountMinor: Long,
    val categoryId: String?,
    val notes: String = "",
    val payeeId: String? = null,
)

/** Adds what is left to assign (or takes away what is over) to the part [key], so the parts add up to [totalMinor]. */
internal fun TransactionSplitDraft.withRemainingIn(
    key: Int,
    totalMinor: Long,
    parse: (String) -> Long?,
    format: (Long) -> String,
): TransactionSplitDraft {
    val own =
        lines
            .firstOrNull { it.key == key }
            ?.amountText
            ?.takeIf(String::isNotBlank)
            ?.let(parse) ?: 0L
    return setAmount(key, format(own + remaining(totalMinor, parse)))
}
