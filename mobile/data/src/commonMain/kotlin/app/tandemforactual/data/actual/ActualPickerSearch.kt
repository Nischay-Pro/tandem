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

/**
 * The [items] matching [query], in the order this picker lists them; [group] gives a category's group name. As in Actual,
 * the query isn't trimmed, and an empty one keeps the first [FZF_LIMIT] payees or tags but every category and name.
 */
fun <T> ActualPickerSearch.matches(
    items: List<T>,
    query: String,
    name: (T) -> String,
    group: (T) -> String? = { null },
): List<T> =
    when (this) {
        ActualPickerSearch.PAYEES -> fzfFind(items, query, FzfCasing.CASE_INSENSITIVE, tiebreak = true, name)
        ActualPickerSearch.CATEGORIES -> if (query.isEmpty()) items else categoryMatches(items, query, name, group)
        ActualPickerSearch.TAGS -> tagMatches(items, query, FzfCasing.SMART_CASE, name)
        ActualPickerSearch.NOTE_TAGS -> tagMatches(items, query, FzfCasing.CASE_INSENSITIVE, name)
        ActualPickerSearch.NAMES -> normalisedText(query).let { needle -> items.filter { normalisedText(name(it)).contains(needle) } }
    }

/** Whether Actual's picker notes under [shown] matches that more payees turn up by searching. */
fun ActualPickerSearch.hasMoreToSearch(shown: Int): Boolean = this == ActualPickerSearch.PAYEES && shown >= FZF_LIMIT

private fun <T> tagMatches(
    items: List<T>,
    query: String,
    casing: FzfCasing,
    name: (T) -> String,
): List<T> = fzfFind(items, query.removePrefix("#"), casing, tiebreak = true) { name(it).removePrefix("#") }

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

/**
 * Actual's schedule search when linking transactions: the [items] with any of [texts], such as the name, payee, account
 * and amount, holding the normalised [filter] or held in it. An empty filter keeps every one.
 */
fun <T> scheduleFilterMatches(
    items: List<T>,
    filter: String,
    texts: (T) -> List<String?>,
): List<T> {
    if (filter.isEmpty()) return items
    val needle = normalisedText(filter)
    return items.filter { item ->
        texts(item).any { text -> !text.isNullOrEmpty() && normalisedText(text).let { it.contains(needle) || needle.contains(it) } }
    }
}
