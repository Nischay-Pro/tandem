package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.ui.core.state.SplitLine
import kotlin.test.Test
import kotlin.test.assertEquals

class SplitCategoryCountTest {
    @Test
    fun aTransferPartWithoutACategoryIsNotCounted() {
        val lines =
            listOf(
                SplitLine(1, "40.00", "groceries", "Groceries"),
                SplitLine(2, "25.00", "dining", "Dining out"),
                SplitLine(3, "35.00", budgetTransfer = true),
            )

        assertEquals(2, lines.splitCategoryCount())
    }

    @Test
    fun aTransferPartThatNamesACategoryIsCounted() {
        val lines = listOf(SplitLine(1, "40.00", "groceries", "Groceries", budgetTransfer = true), SplitLine(2, "60.00", "rent", "Rent"))

        assertEquals(2, lines.splitCategoryCount())
    }
}
