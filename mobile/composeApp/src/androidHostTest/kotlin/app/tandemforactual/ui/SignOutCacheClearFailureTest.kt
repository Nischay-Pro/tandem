package app.tandemforactual.ui
import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.resource
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_credential_restore_failed
import app.tandemforactual.ui.generated.resources.session_sign_out_blocked_pending
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_credential_lost
import app.tandemforactual.ui.generated.resources.session_sign_out_purge_revoked
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SignOutCacheClearFailureTest {
    @Test
    fun failedLocalPurgeRestoresSavedCredentialAndKeepsCachedBudget() =
        runBlocking { verifyLocalPurgeFailure(credentialRestoreFails = false) }

    @Test
    fun failedCredentialRestoreKeepsCachedBudgetAndReportsRecoveryGuidance() =
        runBlocking { verifyLocalPurgeFailure(credentialRestoreFails = true) }

    private suspend fun verifyLocalPurgeFailure(credentialRestoreFails: Boolean) {
        val context: Context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(DATABASE_NAME)
        val database = openDatabase(context)
        val repository = LocalBudgetRepository(database) { NOW }
        var savedCredential: String? = storedSession()
        var revokeCalls = 0
        var credentialClearCalls = 0
        var credentialRestoreCalls = 0
        val credentialStore =
            object : DeviceCredentialStore {
                override fun read(): String? = savedCredential

                override fun write(value: String) {
                    credentialRestoreCalls += 1
                    if (credentialRestoreFails) throw IllegalStateException("credential write failed")
                    savedCredential = value
                }

                override fun clear() {
                    assertEquals(1, revokeCalls, "Actual device revocation must precede credential clearing")
                    credentialClearCalls += 1
                    savedCredential = null
                    database.close()
                }
            }
        val apiClient = TandemApiClient()
        val session =
            TandemMobileSession(
                apiClient = apiClient,
                database = database,
                nowEpochMillis = { NOW },
                credentialStore = credentialStore,
                revokeCurrentDeviceForSignOut = {
                    revokeCalls += 1
                    assertNotNull(savedCredential)
                    assertNotNull(repository.findRecord(BUDGET, "transaction", TRANSACTION_ID))
                },
            )
        try {
            seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = false)
            session.restoreStoredSession()

            assertTrue(session.isAuthenticated)
            assertFalse(session.signOutAndClearLocalData())

            assertEquals(1, revokeCalls)
            assertEquals(1, credentialClearCalls)
            assertEquals(1, credentialRestoreCalls)
            assertEquals(if (credentialRestoreFails) null else storedSession(), savedCredential)
            assertPurgeFailureReported(session, credentialRestoreFails)
        } finally {
            database.close()
        }
        assertCachedBudgetKept(context)
    }

    private fun assertPurgeFailureReported(
        session: TandemMobileSession,
        credentialRestoreFails: Boolean,
    ) {
        assertTrue(session.isAuthenticated, "A failed purge must keep the in-memory session")
        assertNotNull(session.authenticatedDevice)
        assertEquals(
            if (credentialRestoreFails) {
                uiText(Res.string.session_sign_out_purge_credential_lost)
            } else {
                uiText(Res.string.session_sign_out_purge_revoked)
            },
            session.signOutError,
        )
        assertEquals(!credentialRestoreFails, session.isCredentialStored)
        assertEquals(
            if (credentialRestoreFails) uiText(Res.string.session_credential_restore_failed) else null,
            session.credentialStorageError,
        )
        assertFalse(session.isSigningOut)
    }

    private suspend fun assertCachedBudgetKept(context: Context) {
        val reopenedDatabase = openDatabase(context)
        try {
            val cachedTransaction =
                LocalBudgetRepository(reopenedDatabase) { NOW }
                    .findRecord(BUDGET, "transaction", TRANSACTION_ID)
            assertEquals(TRANSACTION_JSON, cachedTransaction?.remoteJson)
            assertEquals(CACHE_OWNER_JSON, AppPreferencesStore(reopenedDatabase).read()[CACHE_OWNER_KEY])
        } finally {
            reopenedDatabase.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    @Test
    fun signOutPreflightPreservesEveryUnresolvedEditWithoutRevokingTheDevice() =
        runBlocking {
            listOf("queued", "sending", "uncertain", "conflict", "rejected").forEach { status ->
                val database = newInMemoryDatabase()
                try {
                    val repository = LocalBudgetRepository(database) { NOW }
                    seedCachedBudget(repository, AppPreferencesStore(database), withPendingWrite = true)
                    val queued = repository.readPendingWrites(BUDGET).single()
                    database.outboxDao().put(
                        queued.copy(
                            status = status,
                            attemptCount = if (status == "queued") 0 else 1,
                        ),
                    )
                    var savedCredential: String? = storedSession()
                    var revokeCalls = 0
                    var credentialClearCalls = 0
                    val credentialStore =
                        object : DeviceCredentialStore {
                            override fun read(): String? = savedCredential

                            override fun write(value: String) {
                                savedCredential = value
                            }

                            override fun clear() {
                                credentialClearCalls += 1
                                savedCredential = null
                            }
                        }
                    val apiClient = TandemApiClient()
                    val session =
                        TandemMobileSession(
                            apiClient = apiClient,
                            database = database,
                            nowEpochMillis = { NOW },
                            credentialStore = credentialStore,
                            revokeCurrentDeviceForSignOut = { revokeCalls += 1 },
                        )
                    session.restoreStoredSession()

                    assertFalse(session.signOutAndClearLocalData(), "$status edits must block sign-out")

                    assertEquals(0, revokeCalls, "$status edits must not revoke the device")
                    assertEquals(0, credentialClearCalls, "$status edits must not clear the credential")
                    assertEquals(storedSession(), savedCredential)
                    assertEquals(status, repository.readPendingWrites(BUDGET).single().status)
                    assertEquals(
                        OPTIMISTIC_TRANSACTION_JSON,
                        repository.findRecord(BUDGET, "transaction", TRANSACTION_ID)?.localJson,
                    )
                    assertTrue(session.isAuthenticated)
                    assertEquals(Res.string.session_sign_out_blocked_pending, session.signOutError.resource())
                } finally {
                    database.close()
                }
            }
        }

    @Test
    fun signingOutWithAnEncryptedBudgetOpenChecksAndClearsBothStores() =
        runBlocking {
            val main = newInMemoryDatabase()
            val vault = newInMemoryDatabase()
            try {
                val mainRepository = LocalBudgetRepository(main) { NOW }
                val vaultRepository = LocalBudgetRepository(vault) { NOW }
                seedCachedBudget(mainRepository, AppPreferencesStore(main), withPendingWrite = true)
                seedCachedBudget(vaultRepository, AppPreferencesStore(vault), withPendingWrite = false)
                var savedCredential: String? = storedSession()
                val credentialStore =
                    object : DeviceCredentialStore {
                        override fun read(): String? = savedCredential

                        override fun write(value: String) {
                            savedCredential = value
                        }

                        override fun clear() {
                            savedCredential = null
                        }
                    }
                val session =
                    TandemMobileSession(
                        apiClient = TandemApiClient(),
                        database = main,
                        nowEpochMillis = { NOW },
                        credentialStore = credentialStore,
                        revokeCurrentDeviceForSignOut = {},
                    )
                session.restoreStoredSession()
                session.bindEncryptedBudgetDatabase("encrypted-budget", vault)

                assertFalse(session.signOutAndClearLocalData(), "an unsent edit in the main store must block sign-out")
                assertEquals(Res.string.session_sign_out_blocked_pending, session.signOutError.resource())

                main.outboxDao().put(mainRepository.readPendingWrites(BUDGET).single().copy(status = "committed"))
                assertTrue(session.signOutAndClearLocalData())
                assertNull(mainRepository.findRecord(BUDGET, "transaction", TRANSACTION_ID))
                assertNull(vaultRepository.findRecord(BUDGET, "transaction", TRANSACTION_ID))
                assertNull(session.boundEncryptedBudgetId)
            } finally {
                main.close()
                vault.close()
            }
        }

    private suspend fun seedCachedBudget(
        repository: LocalBudgetRepository,
        preferences: AppPreferencesStore,
        withPendingWrite: Boolean,
    ) {
        repository.applyFullSnapshot(
            budgetId = BUDGET,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = TRANSACTION_ID,
                        revision = "revision-1",
                        bodyJson = TRANSACTION_JSON,
                        generation = "generation-1",
                    ),
                ),
        )
        preferences.putValue(CACHE_OWNER_KEY, CACHE_OWNER_JSON)
        if (withPendingWrite) {
            repository.enqueueWrite(
                LocalWriteRequest(
                    operationId = "pending-edit",
                    idempotencyKey = "pending-edit-key",
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = TRANSACTION_ID,
                    action = LocalWriteAction.UPDATE,
                    baseRevision = "revision-1",
                    baseSnapshotJson = TRANSACTION_JSON,
                    patchJson = """{"amount":1200}""",
                    optimisticJson = OPTIMISTIC_TRANSACTION_JSON,
                    createdAtEpochMs = NOW,
                    optimisticProjection = LocalRecordProjection("2026-11-10", "checking", null, null, 1200L, null),
                ),
            )
        }
    }

    private fun openDatabase(context: Context): TandemDatabase =
        Room
            .databaseBuilder<TandemDatabase>(context = context, name = context.getDatabasePath(DATABASE_NAME).absolutePath)
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun newInMemoryDatabase(): TandemDatabase =
        Room
            .inMemoryDatabaseBuilder<TandemDatabase>()
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    private fun storedSession(): String =
        """{"serverUrl":"https://actual.example.test","token":"saved-token","deviceId":"device-1","principalId":"principal-1","budgetIds":["$BUDGET"]}"""

    private companion object {
        const val DATABASE_NAME = "sign-out-cache-clear-failure.db"
        const val CACHE_OWNER_KEY = AppPreferencesStore.ACTIVE_SERVER_KEY
        const val CACHE_OWNER_JSON = """{"serverUrl":"https://actual.example.test","principalId":"principal-1"}"""
        const val NOW = 1_000L
        const val TRANSACTION_JSON = """{"id":"transaction-1","amount":1000}"""
        const val OPTIMISTIC_TRANSACTION_JSON = """{"id":"transaction-1","amount":1200}"""
    }
}
