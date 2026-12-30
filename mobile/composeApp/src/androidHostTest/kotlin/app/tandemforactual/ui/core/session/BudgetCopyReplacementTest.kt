package app.tandemforactual.ui.core.session
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.discardWrite
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_download_again_keep_failed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetCopyReplacementTest {
    @Test
    fun removingABudgetWaitsForUnsyncedChangesThenDeletesItsCopy() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                session.loadLocalRecords("budget-1")

                assertNotNull(session.removeBudgetBlocker("budget-1"))
                assertNotNull(session.removeBudgetFromDevice("budget-1", null))
                assertTrue(repository.hasCachedSnapshot("budget-1"))

                repository.budgetWrites("budget-1").forEach { repository.discardWrite(it.operationId) }
                assertNull(session.removeBudgetBlocker("budget-1"))
                assertNull(session.removeBudgetFromDevice("budget-1", null))
                assertFalse(repository.hasCachedSnapshot("budget-1"))
            } finally {
                database.close()
            }
        }

    @Test
    fun removingABudgetDeletesItsPlanningRecordsAndForgetsTheirKey() =
        runBlocking {
            val database = newDatabase()
            try {
                val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
                val keyring = session.planning.keyring
                val store =
                    PlanningStore(
                        database.planningRecordDao(),
                        "budget-1",
                        { keyring.cipherFor("budget-1") },
                        UnlockedWriteLock,
                    ) { 1_000L }
                store.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
                assertTrue(database.planningRecordDao().all("budget-1").isNotEmpty())
                assertNotNull(keyring.existingKey("budget-1"))

                assertNull(session.removeBudgetFromDevice("budget-1", null))

                assertTrue(database.planningRecordDao().all("budget-1").isEmpty())
                assertNull(keyring.existingKey("budget-1"))
                session.sessionScope.coroutineContext.job
                    .cancelAndJoin()
            } finally {
                database.close()
            }
        }

    @Test
    fun downloadingABudgetAgainKeepsItsUnsentEditsToReplay() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val outbox = database.outboxDao()
                outbox.put(pendingTransactionWrite(status = "uncertain", serverOperationId = "server-1"))
                outbox.put(pendingTransactionWrite(status = "committed").copy(operationId = "done", idempotencyKey = "done-key"))
                val session = TandemMobileSession(TandemApiClient(), database, { 2_000L })
                session.loadLocalRecords("budget-1")

                assertEquals(2, session.downloadBudgetAgain("budget-1", null))
                assertFalse(repository.hasCachedSnapshot("budget-1"))
                val kept = repository.budgetWrites("budget-1")
                assertEquals(setOf("edit-1", "operation-1"), kept.map { it.operationId }.toSet())
                assertEquals(mapOf("edit-1" to "queued", "operation-1" to "uncertain"), kept.associate { it.operationId to it.status })
            } finally {
                database.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainKeepsItsUnsentEditsInTheNewVault() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            val newVault = newDatabase()
            try {
                val vaultRepository = LocalBudgetRepository(oldVault) { 1_000L }
                seedCachedBudget(vaultRepository, AppPreferencesStore(oldVault), withPendingWrite = true)
                var committed: Set<String>? = null
                var deleted = 0
                val vault =
                    object : EncryptedBudgetVault {
                        override fun hasStore(budgetId: String) = true

                        override suspend fun open(
                            budgetId: String,
                            password: String,
                        ): TandemDatabase? = null

                        override suspend fun create(
                            budgetId: String,
                            password: String,
                        ) = object : PendingEncryptedBudget {
                            override val database = newVault

                            override suspend fun commit() {
                                committed = LocalBudgetRepository(newVault) { 2_000L }.budgetWrites(budgetId).map { it.operationId }.toSet()
                            }

                            override suspend fun discard() = Unit
                        }

                        override fun delete(budgetId: String) {
                            deleted += 1
                        }

                        override fun deleteAll() = Unit
                    }
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.scheduleActionEncryptionPasswords["budget-1"] = "secret"

                assertEquals(1, session.downloadBudgetAgain("budget-1", vault))
                assertEquals(0, deleted, "committing the new vault replaces the old one")
                assertEquals(setOf("edit-1"), committed)
                assertEquals(setOf("budget-1"), session.vaultsWithUnsentEdits())
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainNeverLeavesItsEditsOnlyInMemory() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            val newVault = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = true)
                val vault = RecordingVault(newVault)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.scheduleActionEncryptionPasswords.clear()

                assertNotNull(session.downloadAgainBlocker("budget-1", password = ""))
                assertNull(session.downloadBudgetAgain("budget-1", vault, password = ""))
                assertEquals(0, vault.deleted + vault.deletedCurrent)
                assertEquals("budget-1", session.boundEncryptedBudgetId)

                assertNull(session.downloadAgainBlocker("budget-1", password = "secret"))
                assertEquals(1, session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted + vault.deletedCurrent)
                assertEquals(setOf("edit-1"), vault.committed)
                assertNull(session.boundEncryptedBudgetId)
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun aLockedEncryptedBudgetMustBeUnlockedBeforeDownloadingAgain() =
        runBlocking {
            val main = newDatabase()
            try {
                val vault = RecordingVault(main)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.encryptedStorageRequired = setOf("budget-1")

                assertNotNull(session.downloadAgainBlocker("budget-1", password = "secret"))
                assertNull(session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted + vault.deletedCurrent)
            } finally {
                main.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetAgainKeepsTheOldVaultWhenTheNewOneCantBeMade() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            try {
                val vaultRepository = LocalBudgetRepository(oldVault) { 1_000L }
                seedCachedBudget(vaultRepository, AppPreferencesStore(oldVault), withPendingWrite = true)
                val vault = RecordingVault(main, createFails = true)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)

                assertNull(session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(0, vault.deleted + vault.deletedCurrent)
                assertNull(vault.committed)
                assertEquals("budget-1", session.boundEncryptedBudgetId)
                assertTrue(vaultRepository.hasCachedSnapshot("budget-1"))
                assertEquals(listOf("edit-1"), vaultRepository.readPendingWrites("budget-1").map { it.operationId })
                assertEquals(uiText(Res.string.session_download_again_keep_failed), session.syncError)
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun aFailedDownloadAgainIsOnlyAboutItsOwnBudget() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = true)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                val vault = RecordingVault(main, createFails = true)

                assertNull(session.downloadBudgetAgainOrKeepChanges("budget-1", vault, password = "secret"))

                val failure = uiText(Res.string.session_download_again_keep_failed)
                assertEquals(failure, session.syncPresentation.shownFor("budget-1").error)
                assertNull(session.syncPresentation.shownFor("budget-2").error)
            } finally {
                main.close()
                oldVault.close()
            }
        }

    @Test
    fun downloadingAnEncryptedBudgetWithNothingUnsentDeletesItsVault() =
        runBlocking {
            val main = newDatabase()
            val oldVault = newDatabase()
            try {
                seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
                val vault = RecordingVault(main)
                val session = TandemMobileSession(TandemApiClient(), main, { 2_000L })
                session.bindEncryptedBudgetDatabase("budget-1", oldVault)
                session.markVaultUnsentEdits("budget-1", unsent = true)

                assertEquals(0, session.downloadBudgetAgain("budget-1", vault, password = "secret"))
                assertEquals(1, vault.deletedCurrent)
                assertEquals(0, vault.deleted, "vaults set aside for the budget stay")
                assertNull(vault.committed)
                assertTrue(session.vaultsWithUnsentEdits().isEmpty())
            } finally {
                main.close()
                oldVault.close()
            }
        }

    private class RecordingVault(
        private val fresh: TandemDatabase,
        private val createFails: Boolean = false,
    ) : EncryptedBudgetVault {
        var committed: Set<String>? = null
        var deleted = 0
        var deletedCurrent = 0

        override fun hasStore(budgetId: String) = true

        override fun deleteCurrent(budgetId: String) {
            deletedCurrent += 1
        }

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            check(!createFails) { "no space left" }
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit() {
                    committed = LocalBudgetRepository(fresh) { 2_000L }.budgetWrites(budgetId).map { it.operationId }.toSet()
                }

                override suspend fun discard() = Unit
            }
        }

        override fun delete(budgetId: String) {
            deleted += 1
        }

        override fun deleteAll() = Unit
    }
}
