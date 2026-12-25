package app.tandemforactual.data.database

import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.actual.normalisedText

/** Counts the changes to [foldedNotes] and [tagColumn], so rows written by an older fold are written again. */
const val SEARCH_TEXT_VERSION = 1

/** Marks the start and end of each tag in [tagColumn], so a tag is found whole and with its case. */
const val SEARCH_TAG_MARK = '\u001F'

/** The notes as search compares them, or empty when they already are that, so the text is stored once. */
fun foldedNotes(notes: String?): String = notes?.let(::normalisedText)?.takeIf { it != notes }.orEmpty()

/** The tags of the notes, each between [SEARCH_TAG_MARK]s, or empty when there are none. */
fun tagColumn(notes: String?): String =
    notes
        ?.let(::extractTagsFromText)
        ?.takeIf { it.isNotEmpty() }
        ?.joinToString(SEARCH_TAG_MARK.toString(), SEARCH_TAG_MARK.toString(), SEARCH_TAG_MARK.toString())
        .orEmpty()

/** A copy with [notes] and the search columns derived from them, the only way a row's notes change after it is read. */
fun BudgetRecordEntity.withNotes(notes: String?): BudgetRecordEntity =
    copy(notes = notes, searchText = foldedNotes(notes), searchTags = tagColumn(notes))
