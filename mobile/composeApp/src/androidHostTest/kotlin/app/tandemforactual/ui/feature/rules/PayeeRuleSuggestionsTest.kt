package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.database.ImportedTextCount
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_suggestion_caught_all
import app.tandemforactual.ui.generated.resources.rules_suggestion_caught_some
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PayeeRuleSuggestionsTest {
    private val names = mapOf("gym" to "Fitness First", "shop" to "Corner Shop", "cafe" to "Bean There")

    private fun text(
        payeeId: String,
        vararg texts: String,
    ) = texts.map { ImportedText(payeeId, it) }

    private fun suggestions(
        history: List<ImportedText>,
        names: Map<String, String>,
        inRules: Set<String>,
    ) = payeeRuleSuggestions(
        importedTextHistory(
            history.groupingBy { it }.eachCount().map { (pair, total) ->
                ImportedTextCount(pair.payeeId, pair.text, total)
            },
        ),
        names,
        inRules,
    )

    @Test
    fun aPayeeTheBankNamesDifferentlyGetsARuleTriedOnHistory() {
        val history =
            text("gym", "FF CLUBS 0412 LONDON", "FF CLUBS 0512 LONDON", "Fitness First") +
                text("shop", "Corner Shop", "Corner Shop")
        val suggestion = suggestions(history, names, emptySet()).single()
        assertEquals("gym", suggestion.payeeId)
        assertTrue(history.filter { it.payeeId == "gym" }.count { it.text.contains(suggestion.match, ignoreCase = true) } >= 2)
        assertEquals(2, suggestion.catches)
        assertEquals(1, suggestion.misses)
        assertEquals(pluralUiText(Res.plurals.rules_suggestion_caught_some, 2, 2, 1), suggestionTally(suggestion))
    }

    @Test
    fun noRuleIsSuggestedWhenItWouldCatchAnotherPayeeOrOneAlreadyHasARule() {
        val clash = text("gym", "CARD PAYMENT", "CARD PAYMENT") + text("cafe", "CARD PAYMENT")
        assertEquals(emptyList(), suggestions(clash, names, emptySet()))
        val ruled = text("gym", "FF CLUBS 0412", "FF CLUBS 0512")
        assertEquals(emptyList(), suggestions(ruled, names, setOf("gym")))
        assertEquals(emptyList(), suggestions(text("gym", "FF CLUBS 0412"), names, emptySet()))
    }

    @Test
    fun theSuggestionBecomesAFirstStageImportedPayeeRule() {
        val draft = PayeeRuleSuggestion("gym", "Fitness First", "FF CLUBS", 3, 0).toRuleDraft()
        val body = draft.toRequestBody { null }.getOrThrow().toString()
        assertTrue(""""stage":"pre"""" in body)
        assertTrue(""""field":"imported_payee"""" in body && """"text":"FF CLUBS"""" in body)
        assertTrue(""""field":"payee"""" in body && """"text":"gym"""" in body)
        assertEquals(
            pluralUiText(Res.plurals.rules_suggestion_caught_all, 3, 3),
            suggestionTally(PayeeRuleSuggestion("gym", "", "x", 3, 0)),
        )
    }

    @Test
    fun countingEachPairOnceGivesTheSuggestionsOfReadingEveryTransaction() {
        val blanks = text("gym", "", " ", "", " ", "\u00A0", "\u3000", "\u00A0") + text("p1", "", "", "")
        val payees = (0 until PAYEES).associate { "p$it" to "Payee $it" } + names
        val generated =
            (0 until TRANSACTIONS).map { i ->
                val payee = "p${i * 7 % PAYEES}"
                val text =
                    when {
                        i % 5 == 0 -> payees.getValue(payee)
                        i % 11 == 0 -> "SHARED CARD PAYMENT"
                        else -> "${'A' + i * 7 % PAYEES / 26}${'A' + i * 7 % PAYEES % 26} CLUBS 04${i % 9} LONDON"
                    }
                ImportedText(payee, text)
            }
        val history = generated + text("gym", "FF CLUBS 0412 LONDON", "FF CLUBS 0512 LONDON", "Fitness First") + blanks
        val inRules = setOf("p3", "p8")

        val expected = everyTransaction(history, payees, inRules)
        assertTrue(expected.isNotEmpty())
        assertEquals(expected, suggestions(history, payees, inRules))
        assertEquals(everyTransaction(history, payees, emptySet()), suggestions(history, payees, emptySet()))
    }

    private fun everyTransaction(
        history: List<ImportedText>,
        names: Map<String, String>,
        inRules: Set<String>,
    ): List<PayeeRuleSuggestion> =
        history
            .filter { it.text.isNotBlank() }
            .groupBy { it.payeeId }
            .mapNotNull { (payeeId, own) ->
                val name = names[payeeId]?.takeIf { payeeId !in inRules } ?: return@mapNotNull null
                val unresolved = own.filterNot { it.text.trim().equals(name, ignoreCase = true) }
                val match = commonText(unresolved) ?: return@mapNotNull null
                val hits = history.filter { it.text.contains(match, ignoreCase = true) }
                val catches = hits.count { it.payeeId == payeeId }
                if (catches < 2 || hits.any { it.payeeId != payeeId }) return@mapNotNull null
                PayeeRuleSuggestion(payeeId, name, match, catches, own.size - catches)
            }.sortedWith(compareByDescending<PayeeRuleSuggestion> { it.catches }.thenBy { it.payeeName })

    private fun commonText(texts: List<ImportedText>): String? {
        if (texts.size < 2) return null
        val words =
            texts
                .groupingBy {
                    app.tandemforactual.data.store
                        .cleanPayeeName(it.text, emptySet())
                        .name
                }.eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?.split(' ')
                .orEmpty()
        return words.indices
            .reversed()
            .map { words.subList(0, it + 1).joinToString(" ") }
            .firstOrNull { match -> texts.count { it.text.contains(match, ignoreCase = true) } >= 2 }
            ?.takeIf { it.length >= 3 }
    }

    private companion object {
        const val PAYEES = 40
        const val TRANSACTIONS = 900
    }
}
