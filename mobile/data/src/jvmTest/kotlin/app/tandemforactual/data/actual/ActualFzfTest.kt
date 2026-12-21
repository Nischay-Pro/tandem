package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

/** The fzf port, checked against what the fzf package Actual ships returns for the same lists. */
class ActualFzfTest {
    private fun find(
        query: String,
        items: List<String>,
        casing: FzfCasing = FzfCasing.CASE_INSENSITIVE,
        tiebreak: Boolean = false,
    ) = fzfFind(items, query, casing, tiebreak) { it }

    @Test
    fun lettersMatchInOrderWithGapsAndBestScoreFirst() {
        assertEquals(
            listOf("AMZN Mktp", "amazon.com", "Amazon Prime", "Zamazon"),
            find("amzn", listOf("Amazon Prime", "amazon.com", "AMZN Mktp", "Zamazon", "Bank"), tiebreak = true),
        )
        assertEquals(
            listOf("obaobaoba", "f-o-o-b-a-r", "foo bar", "fooBar", "foobar"),
            find("oba", listOf("foobar", "fooBar", "foo bar", "f-o-o-b-a-r", "obaobaoba"), tiebreak = true),
        )
        assertEquals(listOf("abcabc", "a_b_c", "abxbc", "aXbXc"), find("abc", listOf("aXbXc", "abxbc", "a_b_c", "abcabc"), tiebreak = true))
        assertEquals(listOf("aabaa", "a a a", "abaa"), find("aa", listOf("abaa", "aabaa", "a a a"), tiebreak = true))
    }

    @Test
    fun accentsAreIgnoredAndSmartCaseTurnsExactOnACapital() {
        assertEquals(
            listOf("Cafe", "CAFÉ", "Café Nero"),
            find("cafe", listOf("Café Nero", "Cafe", "CAFÉ", "Coffee", "Kaffee"), tiebreak = true),
        )
        assertEquals(
            listOf("Cafe", "Café Nero"),
            find("Café", listOf("Café Nero", "Cafe", "café", "CAFÉ"), FzfCasing.SMART_CASE, tiebreak = true),
        )
        assertEquals(
            listOf("Food", "FoodTruck"),
            find("F", listOf("Food", "food", "FoodTruck", "seafood"), FzfCasing.SMART_CASE, tiebreak = true),
        )
        assertEquals(
            listOf("Food", "food", "FoodTruck", "seafood"),
            find("fo", listOf("Food", "food", "FoodTruck", "seafood"), FzfCasing.SMART_CASE),
        )
        assertEquals(listOf("xaAb"), find("Ab", listOf("xaAb", "ab", "aB"), FzfCasing.SMART_CASE))
        assertEquals(listOf("δέλτα", "Δέλτα"), find("δλ", listOf("δέλτα", "Δέλτα")))
    }

    @Test
    fun wordStartsCapitalsAndDigitsScoreHigher() {
        assertEquals(listOf("cn", "c_n", "camelCaseName", "c1n"), find("cn", listOf("camelCaseName", "cn", "c_n", "c1n"), tiebreak = true))
        assertEquals(listOf("HTTPServer"), find("hs", listOf("HTTPServer")))
        assertEquals(listOf("f1", "Foo123"), find("f1", listOf("Foo123", "f1")))
        assertEquals(listOf("aXb", "xAaB", "zzab"), find("ab", listOf("xAaB", "aXb", "zzab"), tiebreak = true))
        assertEquals(listOf("Phở 24", "x2"), find("2", listOf("Phở ②", "Phở 24", "x2")))
        assertEquals(listOf("ab", "a—b"), find("ab", listOf("a—b", "ab")))
        assertEquals(listOf("Tokyo 東京"), find("東", listOf("Tokyo 東京", "京")))
    }

    @Test
    fun aBlankQueryKeepsTheFirstHundredAndMissesAreDropped() {
        assertEquals(listOf("a", "b"), find("", listOf("a", "b")))
        assertEquals(FZF_LIMIT, find("", List(FZF_LIMIT + 1) { "x$it" }).size)
        assertEquals(FZF_LIMIT, find("x", List(FZF_LIMIT + 1) { "x$it" }).size)
        assertEquals(emptyList(), find("€", listOf("abc")))
        assertEquals(emptyList(), find("abc", listOf("ab")))
        assertEquals(emptyList(), find("abd", listOf("abc")))
    }

    @Test
    fun longTextIsScoredByTheFirstMatchAsFzfDoesPastItsSlab() {
        val pad = "x".repeat(LONG)
        val abc = listOf("Ab${pad}c", "$pad a-b_c", "${pad}aBc", "abc$pad", "é$pad", "q$pad")
        assertEquals(listOf(abc[3], abc[1], abc[2], abc[0]), find("abc", abc, tiebreak = true))
        val smart = listOf("$pad${pad}ab", "$pad${pad}aB", "$pad${pad}AB")
        assertEquals(listOf(smart[1]), find("aB", smart, FzfCasing.SMART_CASE))
        val single = listOf("É$pad$pad$pad", "$pad$pad${pad}e", "$pad$pad${pad}E")
        assertEquals(listOf(single[0], single[2], single[1]), find("e", single, tiebreak = true))
        val dash = listOf("${pad}a-b", "${pad}a--b", "a$pad-b")
        assertEquals(dash, find("a-b", dash, tiebreak = true))
    }

    private companion object {
        const val LONG = 40_000
    }
}
