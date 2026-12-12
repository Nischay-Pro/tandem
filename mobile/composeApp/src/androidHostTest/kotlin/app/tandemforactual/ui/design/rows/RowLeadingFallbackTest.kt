package app.tandemforactual.ui.design.rows

import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.WalletCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class RowLeadingFallbackTest {
    private val everyKind =
        listOf(
            RowLeading.Icon(null),
            RowLeading.Merchant(null),
            RowLeading.Payee(null),
            RowLeading.Account(null),
            RowLeading.Category("c1", "Zorbing"),
            RowLeading.Flag("ZZ", Lucide.Globe),
        )

    @Test
    fun noRowFallsBackToTheGenericDot() {
        everyKind.forEach { assertNotEquals(Lucide.CircleDot, leadingVector(it, null, null), it.toString()) }
    }

    @Test
    fun fallbacksAreFixedSymbolsNotGuessesFromTheTitle() {
        assertEquals(Lucide.Receipt, leadingVector(RowLeading.Icon(null), null, null))
        assertEquals(Lucide.Store, leadingVector(RowLeading.Merchant(null), null, null))
        assertEquals(Lucide.WalletCards, leadingVector(RowLeading.Account(null), null, null))
        assertNull(leadingVector(RowLeading.None, null, null))
        assertNull(leadingVector(RowLeading.Letter("A"), null, null))
    }

    @Test
    fun categoryRowsShowTheIconTheBudgetScreenShows() {
        val logos =
            RowLogos(
                payee = { null },
                account = { null },
                categoryIcon = { id, _ -> if (id == "picked") Lucide.PiggyBank else null },
            )

        assertEquals(Lucide.PiggyBank, leadingVector(RowLeading.Category("picked", "Groceries"), null, logos))
        assertEquals(Lucide.Receipt, leadingVector(RowLeading.Category("other", "Zorbing"), null, logos))
    }
}
