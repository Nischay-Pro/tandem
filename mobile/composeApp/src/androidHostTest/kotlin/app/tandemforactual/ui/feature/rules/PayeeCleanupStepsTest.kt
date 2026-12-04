package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_payee_count
import app.tandemforactual.ui.generated.resources.rules_payee_count_filtered
import kotlin.test.Test
import kotlin.test.assertEquals

class PayeeCleanupStepsTest {
    private val kept = PayeeUsage("b", "POS TESCO #4521", 10)
    private val others = listOf(PayeeUsage("a", "POS TESCO 12/11", 3), PayeeUsage("c", "Tesco", 1))

    @Test
    fun everyOtherPayeeMergesIntoTheKeptOneWhichThenTakesTheTidyName() {
        val group = PayeeDuplicateGroup("Tesco", "b", listOf(kept) + others, emptyList(), safe = true)
        assertEquals(
            listOf(
                PayeeCleanupStep.Merge("a", "b"),
                PayeeCleanupStep.Merge("c", "b"),
                PayeeCleanupStep.Rename("b", "Tesco"),
            ),
            payeeCleanupSteps(group),
        )
    }

    @Test
    fun aKeptPayeeAlreadyNamedRightIsNotRenamed() {
        val tidy = PayeeUsage("c", "Tesco", 12)
        val group = PayeeDuplicateGroup("Tesco", "c", listOf(tidy, PayeeUsage("a", "POS TESCO", 2)), emptyList(), safe = true)
        assertEquals(listOf(PayeeCleanupStep.Merge("a", "c")), payeeCleanupSteps(group))
    }

    @Test
    fun theSummarySaysHowManyPayeesAreShown() {
        assertEquals(pluralUiText(Res.plurals.rules_payee_count, 120, "120"), payeeCountSummary(120, 120, searching = false))
        assertEquals(
            pluralUiText(Res.plurals.rules_payee_count_filtered, 120, "4", "120"),
            payeeCountSummary(4, 120, searching = true),
        )
    }

    @Test
    fun aGroupMarkedNotTheSameIsRememberedByItsMembersInAnyOrder() {
        val group = PayeeDuplicateGroup("Tesco", "b", listOf(kept) + others, emptyList(), safe = true)
        val key = payeeGroupKey(group)
        assertEquals("a,b,c", key)
        val stored = encodePayeeGroupKeys(setOf(key, "x,y"))
        assertEquals(setOf("a,b,c", "x,y"), decodePayeeGroupKeys(stored))
        assertEquals(emptySet(), decodePayeeGroupKeys(null))
        assertEquals(emptySet(), decodePayeeGroupKeys(""))
    }
}
