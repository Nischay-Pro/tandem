package app.tandemforactual.android

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VaultPasswordChangeTest {
    private val context = RuntimeEnvironment.getApplication()
    private val entries = context.getSharedPreferences(VAULT_FILE, Context.MODE_PRIVATE)
    private val vault = AndroidEncryptedBudgetVault(context)
    private val key = ByteArray(32) { it.toByte() }

    private fun entry(id: String) = checkNotNull(VaultEntry.parse(checkNotNull(entries.getString(id, null))))

    @Test
    fun onlyTheOldPasswordCanHandTheSameVaultToANewOne(): Unit =
        runBlocking {
            entries.edit().putString("b1", wrap("budget-1.db", key, "other").serialize()).commit()
            val before = entries.getString("b1", null)
            assertFalse(vault.changePassword("b1", "nope", null, "right"))
            assertFalse(vault.changePassword("b2", "other", null, "right"))
            assertEquals(before, entries.getString("b1", null))

            assertTrue(vault.changePassword("b1", "other", null, "right"))

            assertEquals("budget-1.db", entry("b1").fileName)
            assertArrayEquals(key, unwrap(entry("b1"), "right"))
            assertNull(unwrap(entry("b1"), "other"))
        }

    @Test
    fun aReplacedVaultKeepsItsFileAndOpensUnderANameOfItsOwn() {
        val file = context.getDatabasePath("old.db").apply { parentFile?.mkdirs() }
        file.writeText("old vault")
        entries.edit().putString("b1", wrap("old.db", key, "other").serialize()).commit()

        entries.setAside("b1", wrap("new.db", key, "right"))

        assertEquals("new.db", entry("b1").fileName)
        val aside = entries.all.keys.single { it.startsWith("aside|b1|") }
        assertEquals("old.db", entry(aside).fileName)
        assertArrayEquals(key, unwrap(entry(aside), "other"))
        assertTrue(file.exists())

        vault.deleteCurrent("b1")
        assertTrue("downloading again keeps it", file.exists())
        assertEquals(setOf("b1"), vault.setAsideBudgetIds)
        assertFalse(vault.hasStore("b1"))
        assertEquals(setOf(aside), entries.all.keys)
    }

    @Test
    fun aVaultNoMigrationReachesIsKeptAsideAndTheBudgetHasNone() {
        context.getDatabasePath("old.db").apply { parentFile?.mkdirs() }.writeText("old vault")
        val old = wrap("old.db", key, "other").serialize()
        entries.edit().putString("b1", old).commit()

        entries.setAside("b1")
        entries.setAside("b2")

        assertFalse(vault.hasStore("b1"))
        assertEquals(setOf("b1"), vault.setAsideBudgetIds)
        assertEquals(listOf(old), entries.all.values.toList())
    }

    @Test
    fun aVaultWhoseFileIsGoneDoesntCountAsSetAside() {
        entries.edit().putString("b1", wrap("gone.db", key, "other").serialize()).commit()

        entries.setAside("b1", wrap("new.db", key, "right"))

        assertEquals(2, entries.all.size)
        assertEquals(emptySet<String>(), vault.setAsideBudgetIds)
    }

    @Test
    fun aSaveTheDeviceRefusesLeavesTheOldVaultAsItWas() {
        entries.edit().putString("b1", wrap("old.db", key, "other").serialize()).commit()
        val before = entries.all.toMap()
        val full = RefusingPreferences(entries)

        assertThrows(IllegalStateException::class.java) { full.setAside("b1", wrap("new.db", key, "right")) }

        assertEquals(before, entries.all)
    }

    /** Changes what's in memory and then fails to write it, as SharedPreferences does on a full device. */
    private class RefusingPreferences(
        private val saved: SharedPreferences,
    ) : SharedPreferences by saved {
        override fun edit(): SharedPreferences.Editor {
            val editor = saved.edit()
            return object : SharedPreferences.Editor by editor {
                override fun commit(): Boolean {
                    editor.commit()
                    return false
                }
            }
        }
    }

    @Test
    fun erasingEverythingDeletesEveryVaultFileWhetherOrNotAnEntryNamesIt() {
        val files = vaultFiles()
        entries.edit().putString("b1", wrap(files.first().name, key, "right").serialize()).commit()

        vault.deleteAll()

        assertEquals(listOf("tandem.db"), files.filter { it.exists() }.map { it.name })
        assertEquals(emptyMap<String, Any>(), entries.all)
    }

    @Test
    fun erasingEverythingStillDeletesTheVaultsWhenTheEntriesCannotBeRead() {
        val files = vaultFiles()
        val unreadable =
            object : ContextWrapper(context) {
                override fun getApplicationContext(): Context = this

                override fun getSharedPreferences(
                    name: String?,
                    mode: Int,
                ): SharedPreferences =
                    object : SharedPreferences by entries {
                        override fun getAll(): Map<String, *> = error("unreadable")
                    }
            }

        AndroidEncryptedBudgetVault(unreadable).deleteAll()

        assertEquals(listOf("tandem.db"), files.filter { it.exists() }.map { it.name })
    }

    private fun vaultFiles(): List<File> {
        val saved = "budget-1b4e28ba-2fa1-11d2-883f-0016d3cca427.db"
        val unsaved = "budget-6f1c2d9a-3b7e-4a51-9c0d-2e8f4b6a1d35.db"
        return listOf(saved, unsaved, "$unsaved-wal", "tandem.db")
            .map { context.getDatabasePath(it) }
            .onEach { it.apply { parentFile?.mkdirs() }.writeText("left behind") }
    }

    @Test
    fun removingABudgetAlsoDeletesTheVaultsSetAsideForIt() {
        val file = context.getDatabasePath("old.db").apply { parentFile?.mkdirs() }
        file.writeText("old vault")
        entries
            .edit()
            .putString("b1", wrap("new.db", key, "right").serialize())
            .putString("aside|b1|1", wrap("old.db", key, "other").serialize())
            .putString("b10", wrap("another.db", key, "right").serialize())
            .commit()

        vault.delete("b1")

        assertFalse(file.exists())
        assertEquals(setOf("b10"), entries.all.keys)
    }
}
