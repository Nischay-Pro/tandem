package app.tandemforactual.ui

import app.tandemforactual.ui.core.platform.IosVaultEntry
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IosVaultEntryTest {
    @Test
    fun aChangedPasswordOpensTheSameFileAndTheOldOneNoLongerDoes() {
        val made = IosVaultEntry("budget-1.db")
        val key = assertNotNull(made.databaseKey("other"))
        val saved = assertNotNull(IosVaultEntry.parse(made.serialize()))
        assertContentEquals(key, saved.databaseKey("other"))

        val changed = assertNotNull(IosVaultEntry.parse(saved.withPassword(key, "right").serialize()))

        assertContentEquals(key, changed.databaseKey("right"))
        assertNull(changed.databaseKey("other"))
        assertNull(IosVaultEntry.parse("budget-1.db"))
        assertNull(IosVaultEntry.parse("budget-1.db|not hex"))
    }
}
