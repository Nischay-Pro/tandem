package app.tandemforactual.data.actual

import kotlin.math.max
import kotlin.math.min

/** The most results Actual's fzf pickers show. */
const val FZF_LIMIT = 100

internal const val SCORE_MATCH = 16
internal const val SCORE_GAP_START = -3
internal const val SCORE_GAP_EXTENSION = -1
internal const val BONUS_BOUNDARY = SCORE_MATCH / 2
private const val BONUS_NON_WORD = SCORE_MATCH / 2
private const val BONUS_CAMEL_123 = BONUS_BOUNDARY + SCORE_GAP_EXTENSION
internal const val BONUS_CONSECUTIVE = -(SCORE_GAP_START + SCORE_GAP_EXTENSION)
internal const val BONUS_FIRST_CHAR_MULTIPLIER = 2
internal const val MAX_ASCII = 127
internal const val ASCII_CASE_OFFSET = 32
internal const val NON_WORD = 0
private const val LOWER = 1
private const val UPPER = 2
private const val LETTER = 3
private const val NUMBER = 4

private val NUMBER_CATEGORIES = setOf(CharCategory.DECIMAL_DIGIT_NUMBER, CharCategory.LETTER_NUMBER, CharCategory.OTHER_NUMBER)

/** How an fzf picker treats capitals: smart case ignores them until the query has one. */
enum class FzfCasing { SMART_CASE, CASE_INSENSITIVE }

private class FzfHit<T>(
    val item: T,
    val index: Int,
    val length: Int,
    val start: Int,
    val score: Int,
)

/**
 * The fzf package's `new Fzf(items, options).find(query)` as Actual's pickers call it: the typed letters must appear in
 * order but not side by side, accents are ignored, the best score comes first, and on equal scores [tiebreak] puts
 * shorter text and then an earlier match first. Equal results keep list order. A blank query keeps every item.
 */
fun <T> fzfFind(
    items: List<T>,
    query: String,
    casing: FzfCasing,
    tiebreak: Boolean,
    text: (T) -> String,
): List<T> {
    if (query.isEmpty()) return items.take(FZF_LIMIT)
    val caseSensitive = casing == FzfCasing.SMART_CASE && query.lowercase() != query
    val pattern = (if (casing == FzfCasing.CASE_INSENSITIVE) query.lowercase() else query).map(::fzfPlainLetter).toCharArray()
    val hits =
        items.mapIndexedNotNull { index, item ->
            val input = text(item).toCharArray()
            if (pattern.size > input.size) return@mapIndexedNotNull null
            fuzzyMatch(caseSensitive, input, pattern)?.let { (start, score) -> FzfHit(item, index, input.size, start, score) }
        }
    val order =
        compareByDescending<FzfHit<T>> { it.score }
            .thenBy { if (tiebreak) it.length else 0 }
            .thenBy { if (tiebreak) it.start else 0 }
            .thenBy { it.index }
    return hits.sortedWith(order).take(FZF_LIMIT).map { it.item }
}

internal fun charClass(char: Char): Int =
    when {
        char in 'a'..'z' -> LOWER
        char in 'A'..'Z' -> UPPER
        char in '0'..'9' -> NUMBER
        char.code <= MAX_ASCII -> NON_WORD
        char.uppercase() != char.toString() -> LOWER
        char.lowercase() != char.toString() -> UPPER
        char.category in NUMBER_CATEGORIES -> NUMBER
        char.isLetter() -> LETTER
        else -> NON_WORD
    }

internal fun bonusFor(
    previous: Int,
    current: Int,
): Int =
    when {
        previous == NON_WORD && current != NON_WORD -> BONUS_BOUNDARY
        previous == LOWER && current == UPPER -> BONUS_CAMEL_123
        previous != NUMBER && current == NUMBER -> BONUS_CAMEL_123
        current == NON_WORD -> BONUS_NON_WORD
        else -> 0
    }

private fun CharArray.indexOf(
    char: Char,
    from: Int,
    until: Int,
): Int = (from until until).firstOrNull { this[it] == char } ?: -1

private fun trySkip(
    input: CharArray,
    caseSensitive: Boolean,
    char: Char,
    from: Int,
): Int {
    val lower = input.indexOf(char, from, input.size)
    if (lower == from) return from
    val upper =
        if (!caseSensitive && char in 'a'..'z') input.indexOf(char - ASCII_CASE_OFFSET, from, if (lower < 0) input.size else lower) else -1
    return if (upper >= 0) upper else lower
}

internal fun asciiFuzzyIndex(
    input: CharArray,
    pattern: CharArray,
    caseSensitive: Boolean,
): Int {
    if (input.any { it.code > MAX_ASCII }) return 0
    if (pattern.any { it.code > MAX_ASCII }) return -1
    var firstIndex = 0
    var index = 0
    for (patternIndex in pattern.indices) {
        index = trySkip(input, caseSensitive, pattern[patternIndex], index)
        if (index < 0) return -1
        if (patternIndex == 0 && index > 0) firstIndex = index - 1
        index++
    }
    return firstIndex
}

private class FirstRow(
    size: Int,
    patternSize: Int,
) {
    val scores = IntArray(size)
    val runs = IntArray(size)
    val bonuses = IntArray(size)
    val firsts = IntArray(patternSize)
    var matched = 0
    var last = 0
    var maxScore = 0
    var maxPosition = 0
}

/** fzf's `fuzzyMatchV2` with accents ignored, or `fuzzyMatchV1` past its slab: the match's start and score, or null on a miss. */
private fun fuzzyMatch(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
): Pair<Int, Int>? {
    if (input.size * pattern.size > FZF_SLAB_SIZE) return fuzzyMatchV1(caseSensitive, input, pattern)
    val from = asciiFuzzyIndex(input, pattern, caseSensitive)
    if (from < 0) return null
    val row = firstRow(caseSensitive, input, pattern, from)
    if (row.matched != pattern.size) return null
    if (pattern.size == 1) return row.maxPosition to row.maxScore
    return otherRows(input, pattern, row)
}

private fun folded(
    caseSensitive: Boolean,
    char: Char,
    charClass: Int,
): Char =
    when {
        char.code <= MAX_ASCII -> if (!caseSensitive && charClass == UPPER) char + ASCII_CASE_OFFSET else char
        !caseSensitive && charClass == UPPER -> fzfPlainLetter(char.lowercase().first())
        else -> fzfPlainLetter(char)
    }

private fun firstRow(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
    from: Int,
): FirstRow {
    val row = FirstRow(input.size, pattern.size)
    var next = pattern[0]
    var previousScore = 0
    var previousClass = NON_WORD
    var inGap = false
    for (column in from until input.size) {
        val charClass = charClass(input[column])
        val char = folded(caseSensitive, input[column], charClass)
        input[column] = char
        val bonus = bonusFor(previousClass, charClass)
        row.bonuses[column] = bonus
        previousClass = charClass
        if (char == next) {
            if (row.matched < pattern.size) {
                row.firsts[row.matched] = column
                row.matched++
                next = pattern[min(row.matched, pattern.size - 1)]
            }
            row.last = column
        }
        if (char == pattern[0]) {
            val score = SCORE_MATCH + bonus * BONUS_FIRST_CHAR_MULTIPLIER
            row.scores[column] = score
            row.runs[column] = 1
            if (pattern.size == 1 && score > row.maxScore) {
                row.maxScore = score
                row.maxPosition = column
                if (bonus == BONUS_BOUNDARY) break
            }
            inGap = false
        } else {
            row.scores[column] = max(previousScore + if (inGap) SCORE_GAP_EXTENSION else SCORE_GAP_START, 0)
            inGap = true
        }
        previousScore = row.scores[column]
    }
    return row
}

private fun otherRows(
    input: CharArray,
    pattern: CharArray,
    first: FirstRow,
): Pair<Int, Int> {
    val start = first.firsts[0]
    val width = first.last - start + 1
    val scores = IntArray(width * pattern.size)
    val runs = IntArray(width * pattern.size)
    first.scores.copyInto(scores, 0, start, first.last + 1)
    first.runs.copyInto(runs, 0, start, first.last + 1)
    for (patternIndex in 1 until pattern.size) {
        val row = patternIndex * width
        var inGap = false
        for (column in first.firsts[patternIndex]..first.last) {
            val offset = row + column - start
            val left = if (column == first.firsts[patternIndex]) 0 else scores[offset - 1]
            val gap = left + if (inGap) SCORE_GAP_EXTENSION else SCORE_GAP_START
            var match = 0
            var run = 0
            if (pattern[patternIndex] == input[column]) {
                match = scores[offset - width - 1] + SCORE_MATCH
                var bonus = first.bonuses[column]
                run = runs[offset - width - 1] + 1
                if (bonus == BONUS_BOUNDARY) {
                    run = 1
                } else if (run > 1) {
                    bonus = max(bonus, max(BONUS_CONSECUTIVE, first.bonuses[column - run + 1]))
                }
                if (match + bonus < gap) {
                    match += first.bonuses[column]
                    run = 0
                } else {
                    match += bonus
                }
            }
            runs[offset] = run
            inGap = match < gap
            val score = max(max(match, gap), 0)
            if (patternIndex == pattern.size - 1 && score > first.maxScore) {
                first.maxScore = score
                first.maxPosition = column
            }
            scores[offset] = score
        }
    }
    return matchStart(scores, runs, first, width, pattern.size) to first.maxScore
}

private fun matchStart(
    scores: IntArray,
    runs: IntArray,
    first: FirstRow,
    width: Int,
    patternSize: Int,
): Int {
    var patternIndex = patternSize - 1
    var column = first.maxPosition
    var preferMatch = true
    while (true) {
        val row = patternIndex * width
        val offset = row + column - first.firsts[0]
        val score = scores[offset]
        val diagonal = if (patternIndex > 0 && column >= first.firsts[patternIndex]) scores[offset - width - 1] else 0
        val left = if (column > first.firsts[patternIndex]) scores[offset - 1] else 0
        val beatsLeft = score > left || (score == left && preferMatch)
        if (score > diagonal && beatsLeft) {
            if (patternIndex == 0) return column
            patternIndex--
        }
        val below = offset + width + 1
        preferMatch = runs[offset] > 1 || (below < runs.size && runs[below] > 0)
        column--
    }
}
