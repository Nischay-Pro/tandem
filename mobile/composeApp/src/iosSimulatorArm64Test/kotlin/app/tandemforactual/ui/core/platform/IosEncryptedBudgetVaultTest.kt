package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.deleteEncryptedTandemDatabase
import app.tandemforactual.data.database.encryptedTandemDatabasePath
import app.tandemforactual.data.store.AppPreferencesStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSUserDefaults

class IosEncryptedBudgetVaultTest {
    private val vault = IosEncryptedBudgetVault()
    private val budget = "vault-test"

    @AfterTest
    fun deleteVaults() = vault.delete(budget)

    private suspend fun make(
        password: String,
        aside: Boolean = false,
    ) {
        val pending = vault.create(budget, password)
        // An empty file would open with any key.
        AppPreferencesStore(pending.database).putValue("made-with", password)
        if (aside) pending.commitSettingAside() else pending.commit()
        pending.database.close()
    }

    private suspend fun opens(password: String): Boolean = vault.open(budget, password)?.also { it.close() } != null

    private fun entries(): Map<String, String> =
        NSUserDefaults.standardUserDefaults
            .dictionaryForKey("tandem_budget_vaults")
            .orEmpty()
            .entries
            .associate { (key, value) -> key as String to value as String }

    private fun fileOf(key: String) = assertNotNull(IosVaultEntry.parse(entries().getValue(key))).fileName

    @Test
    fun theOldPasswordHandsTheSameFileToTheRightOne() =
        runBlocking {
            make("other")
            val file = fileOf(budget)
            assertFalse(vault.changePassword(budget, "nope", null, "right"))
            assertTrue(opens("other"))

            assertTrue(vault.changePassword(budget, "other", null, "right"))

            assertTrue(opens("right"))
            assertFalse(opens("other"))
            assertTrue(fileOf(budget) == file)
        }

    @Test
    fun aReplacedVaultIsSetAsideUntilTheBudgetIsRemoved() =
        runBlocking {
            make("other")
            val old = fileOf(budget)

            make("right", aside = true)

            assertTrue(opens("right"))
            assertFalse(opens("other"))
            val aside = entries().keys.single { it.startsWith("aside|$budget|") }
            assertTrue(fileOf(aside) == old)

            vault.deleteCurrent(budget)
            assertFalse(vault.hasStore(budget))
            assertTrue(budget in vault.setAsideBudgetIds)
            assertNotNull(entries()[aside])

            vault.delete(budget)
            assertNull(entries()[aside])
        }

    @Test
    fun aVaultWhoseFileIsGoneDoesntCountAsSetAside() =
        runBlocking {
            make("other")
            deleteEncryptedTandemDatabase(encryptedTandemDatabasePath(fileOf(budget)))

            make("right", aside = true)

            assertNotNull(entries().keys.singleOrNull { it.startsWith("aside|$budget|") })
            assertFalse(budget in vault.setAsideBudgetIds)
        }
}
