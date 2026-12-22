package app.tandemforactual.ui.core.session

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_locked_vault
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VaultUnsentEditsTest {
    @Test
    fun markersAreKeptPerBudgetInMainStorage() =
        runBlocking {
            val main = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
                session.markVaultUnsentEdits("budget-1", unsent = true)
                session.markVaultUnsentEdits("budget-2", unsent = true)
                session.markVaultUnsentEdits("budget-2", unsent = true)
                assertEquals(setOf("budget-1", "budget-2"), session.vaultsWithUnsentEdits())

                session.markVaultUnsentEdits("budget-1", unsent = false)
                assertEquals(setOf("budget-2"), TandemMobileSession(TandemApiClient(), main, { 1_000L }).vaultsWithUnsentEdits())

                val withoutStorage = TandemMobileSession(TandemApiClient(), null, { 1_000L })
                withoutStorage.markVaultUnsentEdits("budget-1", unsent = true)
                assertTrue(withoutStorage.vaultsWithUnsentEdits().isEmpty())
            } finally {
                main.close()
            }
        }

    @Test
    fun theBoundVaultsUnsentEditsAreRecordedUntilAnotherStorageIsBound() =
        runBlocking {
            val main = newDatabase()
            val vault = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
                session.watchVaultUnsentEdits("budget-1")
                assertNull(session.vaultUnsentEditsWatch)

                vault.outboxDao().put(write(status = "queued"))
                session.bindEncryptedBudgetDatabase("budget-1", vault)
                session.watchVaultUnsentEdits("budget-1")
                eventually { "budget-1" in session.vaultsWithUnsentEdits() }

                vault.outboxDao().put(write(status = "committed"))
                eventually { session.vaultsWithUnsentEdits().isEmpty() }

                session.unbindEncryptedBudgetDatabase()
                assertNull(session.vaultUnsentEditsWatch)
            } finally {
                main.close()
                vault.close()
            }
        }

    @Test
    fun aLockedVaultWithUnsentEditsBlocksErasingAndErasingForgetsMarkersAndPlanningKeys() =
        runBlocking {
            val main = newDatabase()
            val vault = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
                session.markVaultUnsentEdits("budget-2", unsent = true)
                assertEquals(uiText(Res.string.session_sign_out_blocked_locked_vault), session.signOutBlocker())
                assertFalse(session.signOutAndClearLocalData())
                assertEquals(setOf("budget-2"), session.vaultsWithUnsentEdits())

                session.bindEncryptedBudgetDatabase("budget-2", vault)
                assertNull(session.signOutBlocker(), "the open vault is checked directly")
                session.planning.keyring.key("budget-2")
                assertNotNull(session.planning.keyring.existingKey("budget-2"))

                assertTrue(session.signOutAndClearLocalData())
                assertTrue(session.vaultsWithUnsentEdits().isEmpty())
                assertNull(session.planning.keyring.existingKey("budget-2"))
            } finally {
                main.close()
                vault.close()
            }
        }

    @Test
    fun aVaultWithUnsentEditsIsKeptWhenThePasswordDoesntOpenIt() =
        runBlocking {
            val main = newDatabase()
            try {
                val vault = FakeVault(newDatabase(), hasStore = true)
                val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })
                session.markVaultUnsentEdits("budget-1", unsent = true)

                assertEquals(
                    EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS,
                    session.unlockEncryptedBudget(vault, "budget-1", "new password"),
                )
                assertEquals(0, vault.created)
                assertNull(session.boundEncryptedBudgetId)
                assertEquals(setOf("budget-1"), session.vaultsWithUnsentEdits())
            } finally {
                main.close()
            }
        }

    @Test
    fun aStaleSyncCompleteFlagNeverCommitsANewVault() =
        runBlocking {
            val main = newDatabase()
            val fresh = newDatabase()
            try {
                val vault = FakeVault(fresh, hasStore = false)
                val session = TandemMobileSession(TandemApiClient(), main, { 1_000L })
                session.syncCompleteBudgetId = "budget-1"

                val result = session.unlockEncryptedBudget(vault, "budget-1", "password")

                assertNotEquals(EncryptedBudgetUnlockResult.UNLOCKED, result)
                assertEquals(1, vault.created)
                assertFalse(vault.committed)
                assertTrue(vault.discarded)
                assertNull(session.boundEncryptedBudgetId)
            } finally {
                main.close()
                fresh.close()
            }
        }

    @Test
    fun unlockingAnExistingVaultStartsRecordingItsUnsentEdits() =
        runBlocking<Unit> {
            val main = newDatabase()
            val existing = newDatabase()
            try {
                existing.outboxDao().put(write(status = "uncertain"))
                val vault = FakeVault(newDatabase(), hasStore = true, existing = existing)
                val session = TandemMobileSession(TandemApiClient(budgetFiles = SealedCopy), main, { 1_000L })

                assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, "budget-1", SEALED_COPY_PASSWORD))
                eventually { "budget-1" in session.vaultsWithUnsentEdits() }
                assertNotNull(session.vaultUnsentEditsWatch)
            } finally {
                main.close()
                existing.close()
            }
        }

    private class FakeVault(
        private val fresh: TandemDatabase,
        private val hasStore: Boolean,
        private val existing: TandemDatabase? = null,
    ) : EncryptedBudgetVault {
        var created = 0
        var committed = false
        var discarded = false

        override fun hasStore(budgetId: String) = hasStore

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = existing

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            created += 1
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit() {
                    committed = true
                }

                override suspend fun discard() {
                    discarded = true
                }
            }
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }

    private suspend fun eventually(check: suspend () -> Boolean) {
        withTimeout(5_000) {
            while (!check()) delay(20)
        }
    }

    private fun newDatabase(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun write(status: String) =
        OutboxOperationEntity(
            operationId = "operation-1",
            idempotencyKey = "key-1",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "transaction-1",
            action = "UPDATE",
            baseRevision = "revision-1",
            baseSnapshotJson = "{}",
            patchJson = "{}",
            optimisticJson = "{}",
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = status,
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
}
