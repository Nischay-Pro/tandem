package app.tandemforactual.ui.core.ui

import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteForDisplayTest {
    private val note =
        "Paid rent early\n- Reassigned 136.00 from Household → Car maintenance on December 15\n" +
            "- Reassigned 1,234.56 from Dining → Overbudgeted on December 16\n- Reassigned $5.00 from To Budget → Rent on December 17\n" +
            "Saving 50.00 a week"

    @Test
    fun hideAmountsHidesTheAmountsMoveMoneyWritesIntoTheNote() {
        assertEquals(
            "Paid rent early\n- Reassigned $HIDDEN_AMOUNT from Household → Car maintenance on December 15\n" +
                "- Reassigned $HIDDEN_AMOUNT from Dining → Overbudgeted on December 16\n" +
                "- Reassigned $HIDDEN_AMOUNT from To Budget → Rent on December 17\nSaving 50.00 a week",
            noteForDisplay(note, hideAmounts = true),
        )
    }

    @Test
    fun theNoteIsShownAsWrittenWhenAmountsAreVisible() {
        assertEquals(note, noteForDisplay(note, hideAmounts = false))
    }
}
