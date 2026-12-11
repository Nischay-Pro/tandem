package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BankSyncSignFlipsTest {
    private suspend fun flipInForeground(
        main: TandemDatabase,
        budget: TandemDatabase,
        keys: MemoryCredentialStore,
        accountId: String,
    ) {
        val planning = PlanningController(TandemApiClient(), { budget }, PreferenceWriteLock(main), { 1_000L }) {}
        planning.keyring = PlanningKeyring(keys)
        planning.saveBankSyncSignFlip("b1", accountId, flip = true)
    }

    @Test
    fun backgroundSyncReadsAnEncryptedBudgetsFlipsFromItsOwnDatabase(): Unit =
        runBlocking {
            val main = newPlanningTestDatabase()
            val vault = newPlanningTestDatabase()
            try {
                val keys = MemoryCredentialStore()
                flipInForeground(main, vault, keys, "card")

                assertEquals(setOf("card"), BankSyncSignFlips.read(vault, keys, "b1"))
                assertEquals(emptySet(), BankSyncSignFlips.read(main, keys, "b1"))
            } finally {
                vault.close()
                main.close()
            }
        }

    @Test
    fun backgroundSyncReadsAnUnencryptedBudgetsFlipsFromTheMainDatabase(): Unit =
        runBlocking {
            val main = newPlanningTestDatabase()
            try {
                val keys = MemoryCredentialStore()
                assertEquals(emptySet(), BankSyncSignFlips.read(main, keys, "b1"))
                flipInForeground(main, main, keys, "checking")

                assertEquals(setOf("checking"), BankSyncSignFlips.read(main, keys, "b1"))
                assertEquals(emptySet(), BankSyncSignFlips.read(main, null, "b1"))
            } finally {
                main.close()
            }
        }
}
