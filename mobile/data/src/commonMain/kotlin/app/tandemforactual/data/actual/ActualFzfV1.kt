package app.tandemforactual.data.actual

import kotlin.math.max

/** The size of fzf's scoring slab: text whose length times the query's passes it is scored by [fuzzyMatchV1]. */
internal const val FZF_SLAB_SIZE = 100 * 1024

private fun lowered(
    caseSensitive: Boolean,
    char: Char,
): Char =
    when {
        caseSensitive -> char
        char in 'A'..'Z' -> char + ASCII_CASE_OFFSET
        char.code > MAX_ASCII -> char.lowercase().first()
        else -> char
    }

/**
 * fzf's `fuzzyMatchV1`: the first place [pattern] completes in [input], narrowed back from its end, then scored. Like
 * fzf, the narrowing pass compares letters without folding accents.
 */
internal fun fuzzyMatchV1(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
): Pair<Int, Int>? {
    if (asciiFuzzyIndex(input, pattern, caseSensitive) < 0) return null
    val match = firstMatch(caseSensitive, input, pattern) ?: return null
    val start = narrowedStart(caseSensitive, input, pattern, match)
    return start to scoreV1(caseSensitive, input, pattern, start..match.last)
}

private fun firstMatch(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
): IntRange? {
    var patternIndex = 0
    var start = -1
    for (index in input.indices) {
        if (fzfPlainLetter(lowered(caseSensitive, input[index])) == pattern[patternIndex]) {
            if (start < 0) start = index
            patternIndex++
            if (patternIndex == pattern.size) return start..index
        }
    }
    return null
}

private fun narrowedStart(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
    match: IntRange,
): Int {
    var patternIndex = pattern.size - 1
    for (index in match.last downTo match.first) {
        if (lowered(caseSensitive, input[index]) == pattern[patternIndex]) {
            patternIndex--
            if (patternIndex < 0) return index
        }
    }
    return match.first
}

/** fzf's `calculateScore` over [range], where [pattern] is known to match in order. */
private fun scoreV1(
    caseSensitive: Boolean,
    input: CharArray,
    pattern: CharArray,
    range: IntRange,
): Int {
    var patternIndex = 0
    var score = 0
    var inGap = false
    var consecutive = 0
    var firstBonus = 0
    var previousClass = if (range.first > 0) charClass(input[range.first - 1]) else NON_WORD
    for (index in range) {
        val charClass = charClass(input[index])
        if (fzfPlainLetter(lowered(caseSensitive, input[index])) == pattern[patternIndex]) {
            var bonus = bonusFor(previousClass, charClass)
            if (consecutive == 0) {
                firstBonus = bonus
            } else {
                if (bonus == BONUS_BOUNDARY) firstBonus = bonus
                bonus = max(max(bonus, firstBonus), BONUS_CONSECUTIVE)
            }
            score += SCORE_MATCH + if (patternIndex == 0) bonus * BONUS_FIRST_CHAR_MULTIPLIER else bonus
            inGap = false
            consecutive++
            patternIndex++
        } else {
            score += if (inGap) SCORE_GAP_EXTENSION else SCORE_GAP_START
            inGap = true
            consecutive = 0
            firstBonus = 0
        }
        previousClass = charClass
    }
    return score
}
