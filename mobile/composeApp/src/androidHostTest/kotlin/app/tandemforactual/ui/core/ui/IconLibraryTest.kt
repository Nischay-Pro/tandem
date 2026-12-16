package app.tandemforactual.ui.core.ui

import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.categoryIconVector
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IconLibraryTest {
    @Test
    fun aGroupNeverFallsBackToTheCategoryTag() {
        val state = AppState()
        assertEquals(Lucide.Folder, state.groupIconFor("group-1", "Test group"))
        assertEquals(Lucide.Folder, state.groupIconFor("group-2", "Budget categories"))
        val picked = categoryIconLibrary.first()
        state.setGroupIconChoice("group-3", picked.key)
        assertEquals(categoryIconVector(picked.key), state.groupIconFor("group-3", "Test group"))
    }

    @Test
    fun searchMatchesLabelsAndKeysIgnoringCase() {
        val choices =
            listOf(IconChoice("piggy-bank", "Piggy bank", Lucide.WalletCards), IconChoice("Groceries", "Groceries", Lucide.WalletCards))
        assertEquals(choices, filterIconChoices(choices, " "))
        assertEquals(listOf("piggy-bank"), filterIconChoices(choices, "PIGGY").map { it.key })
        assertEquals(listOf("Groceries"), filterIconChoices(choices, "groc").map { it.key })
        assertEquals(emptyList(), filterIconChoices(choices, "rocket"))
    }

    @Test
    fun accountsCanUseEveryCategorySymbolOnceAndPickedOnesResolve() {
        val keys = accountIconLibrary.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(categoryIconLibrary.all { it.key in keys })
        assertTrue(categoryIconLibrary.none { it.key == "Automatic" })
        assertEquals(accountIconFor("Groceries"), categoryIconLibrary.first { it.key == "Groceries" }.icon)
    }

    @Test
    fun aCategoryKeepsItsColourAndColoursComeFromTheTheme() {
        val palette = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.ACTUAL_PURPLE)
        assertEquals(palette.colorFor("groceries"), palette.colorFor("groceries"))
        assertTrue(listOf("a", "groceries", groupIconKey("food"), "").all { palette.colorFor(it) in palette.categories })
        assertEquals("group:food", groupIconKey("food"))
    }
}
