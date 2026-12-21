package app.tandemforactual.data.actual

/** How one of Actual's pickers matches what is typed, and the order it lists the matches in. */
enum class ActualPickerSearch {
    /** `PayeeAutocomplete`: fzf ignoring case, with shorter names and then earlier matches first on a tie. */
    PAYEES,

    /** `filterCategorySuggestions`: fzf ignoring case on the name, then on the group and name for the others. */
    CATEGORIES,

    /** `filterTags`: fzf in smart case without a leading `#`, with shorter tags and then earlier matches first on a tie. */
    TAGS,

    /** `useFilteredTags`, for tags typed in notes: as [TAGS] but ignoring case. */
    NOTE_TAGS,

    /** The default autocomplete filter and Actual's list searches: names holding the normalised query, in list order. */
    NAMES,
}

/** The [items] matching [query], in the order this picker lists them; [group] gives a category's group name. A blank query keeps all. */
fun <T> ActualPickerSearch.matches(
    items: List<T>,
    query: String,
    name: (T) -> String,
    group: (T) -> String? = { null },
): List<T> =
    when {
        query.isEmpty() -> items
        this == ActualPickerSearch.PAYEES -> fzfFind(items, query, FzfCasing.CASE_INSENSITIVE, tiebreak = true, name)
        this == ActualPickerSearch.CATEGORIES -> categoryMatches(items, query, name, group)
        this == ActualPickerSearch.TAGS -> fzfFind(items, query.removePrefix("#"), FzfCasing.SMART_CASE, tiebreak = true, name)
        this == ActualPickerSearch.NOTE_TAGS -> fzfFind(items, query.removePrefix("#"), FzfCasing.CASE_INSENSITIVE, tiebreak = true, name)
        else -> normalisedText(query).let { needle -> items.filter { normalisedText(name(it)).contains(needle) } }
    }

private fun <T> categoryMatches(
    items: List<T>,
    query: String,
    name: (T) -> String,
    group: (T) -> String?,
): List<T> {
    val byName = fzfFind(items, query, FzfCasing.CASE_INSENSITIVE, tiebreak = false, name)
    val named = byName.toSet()
    val byGroup =
        fzfFind(items.filterNot(named::contains), query, FzfCasing.CASE_INSENSITIVE, tiebreak = false) { item ->
            group(item)?.let { "$it ${name(item)}" } ?: name(item)
        }
    return (byName + byGroup).take(FZF_LIMIT)
}
