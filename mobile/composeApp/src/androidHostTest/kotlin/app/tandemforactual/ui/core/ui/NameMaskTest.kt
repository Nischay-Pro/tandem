package app.tandemforactual.ui.core.ui

import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.RowLeading
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Wallet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NameMaskTest {
    @Test
    fun hidingNamesIsKeptAndOffByDefault() {
        val state = AppState()
        assertFalse(state.privacyMaskNames)
        state.privacyMaskNames = true
        assertTrue(AppState().apply { restorePersistentSettings(state.persistentSettings()) }.privacyMaskNames)
        assertEquals(5, MASKED_NAME.length)
    }

    @Test
    fun hiddenNamesTakeTheLogoAndLetterOffAPayeeOrAccountRow() {
        val payee = RowLeading.Payee("Taco Stand")
        val account = RowLeading.Account("Checking")

        assertEquals(payee, payee.hidingNames(maskNames = false))
        assertEquals(RowLeading.Icon(Lucide.Receipt), payee.hidingNames(maskNames = true))
        assertEquals(RowLeading.Icon(Lucide.Wallet), account.hidingNames(maskNames = true))
        assertEquals(RowLeading.Letter("1"), RowLeading.Letter("1").hidingNames(maskNames = true))
    }

    @Test
    fun aPayeeLeadingKeepsItsLogoOrLetterOnlyWhileNamesAreShown() {
        assertEquals(RowLeading.Letter("T"), payeeLeading("Taco Stand", null))
        assertEquals(RowLeading.Icon(Lucide.Receipt), payeeLeading("Taco Stand", null, maskNames = true))
        assertEquals(
            RowLeading.Icon(Lucide.Wallet),
            payeeLeading("Taco Stand", null, Lucide.Wallet, maskNames = true),
        )
    }
}
