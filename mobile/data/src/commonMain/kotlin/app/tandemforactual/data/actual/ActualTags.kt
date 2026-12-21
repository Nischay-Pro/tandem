package app.tandemforactual.data.actual

/** The swatches Actual's tag color picker offers first, stored in the tags table as written here. */
val ACTUAL_TAG_COLORS =
    listOf(
        "#690CB0",
        "#D32F2F",
        "#C2185B",
        "#7B1FA2",
        "#512DA8",
        "#303F9F",
        "#1976D2",
        "#0288D1",
        "#0097A7",
        "#00796B",
        "#388E3C",
        "#689F38",
        "#AFB42B",
        "#FBC02D",
        "#FFA000",
        "#F57C00",
        "#E64A19",
        "#5D4037",
        "#616161",
        "#455A64",
    )

/** The characters JavaScript's `\s` matches, as a regex character class body. */
internal const val JS_SPACE = """\t\n\u000B\f\r \u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF"""
private val jsSpace = Regex("[$JS_SPACE]")

/** Where a tag ends: at a space, `#` or the very end; unlike `$`, not before a final U+0085, which Actual reads as part of the tag. */
internal const val TAG_END = "(?![^#$JS_SPACE])"
private val noteTag = Regex("(?<!#)#([^#$JS_SPACE]+)")
private val escapedTag = Regex("##(?=[^#$JS_SPACE])")
private val filterTag = Regex("#*([^#$JS_SPACE]+)")
private val spaceInLine = { char: Char -> char != '\r' && char != '\n' && char.isJsWhitespace() }

internal fun hasTagsTable(db: ActualDatabase) = db.first("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'tags'") != null

/** Whether JavaScript's `\s`, which ends Actual's tags and words, matches this character. */
fun Char.isJsWhitespace(): Boolean = jsSpace.matches(toString())

/** Every `#tag` in notes, matched case by case as Actual does: not escaped by another `#`, ending at a space, `#` or the end. */
internal fun tagInNotes(tag: String) = Regex("(?<!#)#${Regex.escape(tag)}$TAG_END")

/** Actual's `renameTagInNotes`: every `#old` not escaped by another `#` and ending at a space, `#` or the end. */
fun renameTagInNotes(
    notes: String,
    oldTag: String,
    newTag: String,
): String = tagInNotes(oldTag).replace(notes) { "#$newTag" }

/**
 * [notes] without any `#tag`, matched as [renameTagInNotes] matches it, each tidied as Actual's `removeTagFromNotes`
 * tidies one: spaces after the tag go when a space or the start is before it, line breaks stay, and the ends are
 * trimmed. Notes without the tag come back as they were.
 */
fun removeTagFromNotes(
    notes: String,
    tag: String,
): String {
    val matches = tagInNotes(tag).findAll(notes).toList()
    if (matches.isEmpty()) return notes
    return matches
        .asReversed()
        .fold(notes) { text, match ->
            var before = text.substring(0, match.range.first)
            var after = text.substring(match.range.last + 1)
            if (before.isEmpty() || before.last().isJsWhitespace()) {
                after = after.trimStart(spaceInLine)
                if (after.startsWith('\r') || after.startsWith('\n')) before = before.trimEnd(spaceInLine)
            }
            before + after
        }.trim(Char::isJsWhitespace)
}

/** Each tag in [notes] as Actual reads it; the range covers the `#` and the name, and the first group is the name. */
fun noteTagMatches(notes: String): Sequence<MatchResult> = noteTag.findAll(notes)

/** Actual's `extractTagsFromText`: each tag once, in the order the notes first use it. */
fun extractTagsFromText(notes: String): List<String> =
    noteTagMatches(notes)
        .map { it.groupValues[1] }
        .distinct()
        .toList()

/** Text without tags as Actual's notes show it: the `##` that escapes a tag shows as one `#`. */
fun shownNoteText(text: String): String = escapedTag.replace(text, "#")

/** Actual's `extractTagsForFilter`: each word of a tag filter once, with a single `#` before it. */
fun extractTagsForFilter(value: String): List<String> =
    filterTag
        .findAll(value)
        .map { "#" + it.groupValues[1] }
        .distinct()
        .toList()

/** Actual's `makeTagAqlRegex`: the pattern a tag filter runs on notes, matching the tag case by case. */
fun tagFilterPattern(tag: String): String = "(^|[^#])" + Regex.escape(if (tag.startsWith("#")) tag else "#$tag") + TAG_END

/** Actual's tag pickers match with fzf's smart case: a query in lowercase ignores case, and a capital in it makes the match exact. */
fun tagQueryIgnoresCase(query: String): Boolean = query == query.lowercase()
