package app.tandemforactual.ui.core.format

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_saved_search_filters
import app.tandemforactual.ui.generated.resources.transactions_amount_use_comma
import app.tandemforactual.ui.generated.resources.transactions_divide_by_zero
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UiTextSaverTest {
    private val scope = SaverScope { true }

    private fun roundTrip(text: UiText?): UiText? = with(UiTextSaver) { scope.save(text) }?.let(UiTextSaver::restore)

    @Test
    fun keepsResourcePluralAndPlainText() {
        val nested = uiText(Res.string.transactions_amount_use_comma, pluralUiText(Res.plurals.activity_saved_search_filters, 3, 3))
        assertEquals(nested, roundTrip(nested))
        val comma = uiText(Res.string.transactions_amount_use_comma, "12,00")
        assertEquals(comma, roundTrip(comma))
        val plural = pluralUiText(Res.plurals.activity_saved_search_filters, 1, 1)
        assertEquals(plural, roundTrip(plural))
        assertEquals("Server said no".asUiText(), roundTrip("Server said no".asUiText()))
        val named = uiText(Res.string.transactions_amount_use_comma, named("Groceries"))
        assertEquals(named, roundTrip(named))
        val builder = uiText(Res.string.transactions_amount_use_comma, StringBuilder("x"))
        assertEquals(uiText(Res.string.transactions_amount_use_comma, "x"), roundTrip(builder))
    }

    @Test
    fun dropsMissingOrMalformedText() {
        assertNull(roundTrip(null))
        assertNull(UiTextSaver.restore(listOf("string", "no_such_text", emptyList<Any>())))
        assertNull(UiTextSaver.restore(listOf("plural", "no_such_text", emptyList<Any>(), 2)))
        assertNull(UiTextSaver.restore(listOf("string", "transactions_amount_use_comma", listOf(listOf("string", "gone")))))
        assertNull(UiTextSaver.restore(listOf("other", "transactions_amount_use_comma")))
        assertNull(UiTextSaver.restore(listOf("string")))
        assertNull(UiTextSaver.restore("not a list"))
    }

    @Test
    fun keypadMessageSurvivesRecreation() {
        val state = AmountEntryState(keypadVisible = true, amountEntryMessage = uiText(Res.string.transactions_divide_by_zero))
        val saved = with(AmountEntryState.Saver) { scope.save(state) }
        val restored = AmountEntryState.Saver.restore(checkNotNull(saved))

        assertEquals(uiText(Res.string.transactions_divide_by_zero), restored?.amountEntryMessage)
        assertEquals(true, restored?.keypadVisible)
    }
}
