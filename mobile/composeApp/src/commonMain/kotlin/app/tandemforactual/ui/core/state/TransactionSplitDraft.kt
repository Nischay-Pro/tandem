package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** One line of a split: part of the amount as typed, in its own category, with the notes and own payee a copied line keeps. */
internal data class SplitLine(
    val key: Int,
    val amountText: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val id: String? = null,
    val notes: String = "",
    val payeeId: String? = null,
)

/** One line of a new split as it is saved: its signed amount, category, notes and, when it has one, its own payee. */
internal data class NewSplitPart(
    val amountMinor: Long,
    val categoryId: String,
    val notes: String = "",
    val payeeId: String? = null,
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

    /** Ready to save: at least two lines, each with a non-zero amount and a category, adding up to the total exactly. */
    fun isReady(
        totalMinor: Long,
        parse: (String) -> Long?,
    ): Boolean =
        lines.size >= 2 &&
            lines.all { it.categoryId.isNotBlank() } &&
            amounts(parse).all { it != null && it != 0L } &&
            remaining(totalMinor, parse) == 0L

    /** Adds an empty line at zero, as Actual does. */
    fun addLine(): TransactionSplitDraft = copy(lines = lines + SplitLine((lines.maxOfOrNull { it.key } ?: 0) + 1))

    fun removeLine(key: Int): TransactionSplitDraft = copy(lines = lines.filterNot { it.key == key })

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
            SplitEditLine(line.id, signed.first, signed.second)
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

    /** The lines of a new split as they are saved, each with its notes and own payee. */
    fun newParts(
        parse: (String) -> Long?,
        income: Boolean,
    ): List<NewSplitPart> =
        lines.zip(signedLines(parse, income)).map { (line, signed) ->
            NewSplitPart(signed.first, signed.second, line.notes, line.payeeId)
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
                            },
                        )
                    }
                },
            )
        }.toString()

    companion object {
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

/** What [key] would hold to use up the rest of the total: the total less every other part, as Actual's "Use remaining" sets. */
internal fun TransactionSplitDraft.remainingFor(
    key: Int,
    totalMinor: Long,
    parse: (String) -> Long?,
): Long = totalMinor - lines.zip(amounts(parse)).sumOf { (line, amount) -> if (line.key == key) 0L else amount ?: 0L }

/** One line of an edited split as it is sent: the existing line it replaces, if any, its signed amount and category. */
internal data class SplitEditLine(
    val id: String?,
    val amountMinor: Long,
    val categoryId: String,
)
