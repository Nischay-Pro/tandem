package app.tandemforactual.ui.core.ui

import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteForDisplayTest {
    private val note =
        """
        Paid rent early
        - Reassigned 136.00 from Household → Car maintenance on December 15
        - Reassigned 1,234.56 from Dining → Overbudgeted on December 16
        - Reassigned $5.00 from To Budget → Rent on December 17
        Saving 50.00 a week
        """.trimIndent()

    @Test
    fun hideAmountsHidesTheAmountsMoveMoneyWritesIntoTheNote() {
        assertEquals(
            """
            Paid rent early
            - Reassigned $HIDDEN_AMOUNT from Household → Car maintenance on December 15
            - Reassigned $HIDDEN_AMOUNT from Dining → Overbudgeted on December 16
            - Reassigned $HIDDEN_AMOUNT from To Budget → Rent on December 17
            Saving 50.00 a week
            """.trimIndent(),
            noteForDisplay(note, hideAmounts = true),
        )
    }

    @Test
    fun theNoteIsShownAsWrittenWhenAmountsAreVisible() {
        assertEquals(note, noteForDisplay(note, hideAmounts = false))
    }
}
