package app.tandemforactual.ui.core.tags

import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.ui.design.rows.NoteTagLook
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteTagLooksTest {
    @Test
    fun eachTagLooksAsItWasSavedAndTheFirstOfANameWins() {
        val tags =
            listOf(
                BudgetTag("1", "food", "#ff0000", null, false),
                BudgetTag("2", "trip", null, "Holidays", true),
                BudgetTag("3", "food", "#00ff00", null, false),
            )
        assertEquals(
            mapOf("food" to NoteTagLook(Color(255, 0, 0), false), "trip" to NoteTagLook(null, true)),
            noteTagLooks(tags),
        )
    }
}
