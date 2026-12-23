package app.tandemforactual.ui.design.icons

import app.tandemforactual.ui.design.templates.financeIcon
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ConceptIconsTest {
    @Test
    fun eachConceptHasItsOwnIcon() {
        assertEquals(Lucide.Store, ConceptIcons.payee)
        assertEquals(Lucide.Tags, ConceptIcons.category)
        assertEquals(Lucide.Folder, ConceptIcons.categoryGroup)
        assertEquals(Lucide.Landmark, ConceptIcons.account)
        assertEquals(Lucide.Receipt, ConceptIcons.transaction)
        val all =
            listOf(ConceptIcons.payee, ConceptIcons.category, ConceptIcons.categoryGroup, ConceptIcons.account, ConceptIcons.transaction)
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun labelMatchingGivesPayeesTheShopAndTransactionsTheReceipt() {
        assertEquals(ConceptIcons.payee, financeIcon("Payees"))
        assertEquals(ConceptIcons.payee, financeIcon("Merchant"))
        assertEquals(ConceptIcons.transaction, financeIcon("Transactions"))
        assertEquals(ConceptIcons.transaction, financeIcon("History"))
        assertEquals(ConceptIcons.category, financeIcon("Categories"))
        assertNotEquals(ConceptIcons.transaction, financeIcon("Payee"))
    }
}
