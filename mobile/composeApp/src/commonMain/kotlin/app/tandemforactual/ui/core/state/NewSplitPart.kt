package app.tandemforactual.ui.core.state

/** One line of a new split as it is saved: its signed amount, category, notes and, when it has one, its own payee. */
internal data class NewSplitPart(
    val amountMinor: Long,
    val categoryId: String,
    val notes: String = "",
    val payeeId: String? = null,
)

/** The lines of a new split as they are saved, each with its notes and own payee. */
internal fun TransactionSplitDraft.newParts(
    parse: (String) -> Long?,
    income: Boolean,
): List<NewSplitPart> =
    lines.zip(signedLines(parse, income)).map { (line, signed) ->
        NewSplitPart(signed.first, signed.second, line.notes, line.payeeId)
    }
