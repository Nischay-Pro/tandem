package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.planning.Reimbursement

/**
 * [text] from [field] of a [dataset] record as a change's details may show it: names and tags hide as they do in titles,
 * and so do notes and other free text.
 */
internal fun ConflictPrivacy.value(
    dataset: String,
    field: String,
    text: String,
): String =
    when {
        text.isBlank() -> text
        field in NAME_VALUES || (field == "from" && dataset == Reimbursement.TYPE) -> name(text)
        field in NOTE_VALUES -> note(text)
        else -> text
    }

private val NAME_VALUES =
    setOf("name", "tag", "payeeName", "categoryName", "retailer", "symbol", "coinId", "matchText", "imported_description")

private val NOTE_VALUES = setOf("notes", "note", "description", "query", "sample", "pattern")
