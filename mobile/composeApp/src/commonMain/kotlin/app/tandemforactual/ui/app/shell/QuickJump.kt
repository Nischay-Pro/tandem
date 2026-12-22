package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.keyboard.Shortcut
import app.tandemforactual.ui.core.keyboard.ShortcutAction
import app.tandemforactual.ui.core.keyboard.ShortcutScope
import app.tandemforactual.ui.core.state.AppRoute

internal enum class QuickJumpKind { COMMAND, SCREEN, ACCOUNT, CATEGORY }

internal sealed interface QuickJumpTarget {
    data class Command(
        val shortcut: Shortcut,
    ) : QuickJumpTarget

    data class Screen(
        val route: AppRoute,
    ) : QuickJumpTarget

    data class Account(
        val id: String,
    ) : QuickJumpTarget

    data class Category(
        val id: String,
        val groupId: String,
    ) : QuickJumpTarget
}

internal data class QuickJumpItem(
    val title: String,
    val kind: QuickJumpKind,
    val target: QuickJumpTarget,
    val keys: List<String> = emptyList(),
)

private val NOT_IN_QUICK_JUMP = setOf(ShortcutAction.QUICK_JUMP, ShortcutAction.TAB, ShortcutAction.OPEN, ShortcutAction.SETTINGS)

/** The global shortcut rows Quick Jump can run now; a row that would change a read-only budget is left out. */
internal fun quickJumpCommands(
    shortcuts: List<Shortcut>,
    readOnly: Boolean,
    tracking: Boolean,
    route: AppRoute,
): List<Shortcut> =
    shortcuts.filter {
        it.scope == ShortcutScope.GLOBAL && it.action !in NOT_IN_QUICK_JUMP && shortcutRunnable(it.action, readOnly, tracking, route)
    }

/**
 * How well [query] matches [text], or null when it doesn't: the letters must appear in order. A match at the start of
 * the text or of a word scores highest, then one anywhere in it, then letters spread out.
 */
internal fun quickJumpScore(
    query: String,
    text: String,
): Int? {
    val needle = normalisedText(query.trim())
    if (needle.isEmpty()) return 0
    val haystack = normalisedText(text)
    val at = haystack.indexOf(needle)
    if (at >= 0) {
        val boundary = at == 0 || !haystack[at - 1].isLetterOrDigit()
        return CONTAINS_SCORE + (if (boundary) BOUNDARY_SCORE else 0) - at -
            (haystack.length - needle.length) / EXTRA_LENGTH_PENALTY_DIVISOR
    }
    var score = 0
    var from = 0
    var last = -2
    for (char in needle) {
        if (char.isWhitespace()) continue
        val found = haystack.indexOf(char, from)
        if (found < 0) return null
        score +=
            when {
                found == last + 1 -> ADJACENT_SCORE
                found == 0 || !haystack[found - 1].isLetterOrDigit() -> WORD_START_SCORE
                else -> 1
            }
        last = found
        from = found + 1
    }
    return score
}

/** The items matching [query], best first and in their given order on a tie; every item, up to [limit], when it's blank. */
internal fun quickJumpResults(
    items: List<QuickJumpItem>,
    query: String,
    limit: Int = QUICK_JUMP_LIMIT,
): List<QuickJumpItem> {
    if (query.isBlank()) return items.take(limit)
    return items
        .mapNotNull { item -> quickJumpScore(query, item.title)?.let { item to it } }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }
}

/** Moves the highlighted row by [delta], wrapping round at either end. */
internal fun quickJumpMove(
    selected: Int,
    delta: Int,
    size: Int,
): Int = if (size <= 0) 0 else ((selected + delta) % size + size) % size

private const val CONTAINS_SCORE = 1_000
private const val BOUNDARY_SCORE = 500
private const val ADJACENT_SCORE = 8
private const val WORD_START_SCORE = 6
private const val EXTRA_LENGTH_PENALTY_DIVISOR = 4
private const val QUICK_JUMP_LIMIT = 60
