package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.clearAllLocalData
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.hasCachedSnapshot
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.updateSplit
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_credential_access_failed
import app.tandemforactual.ui.generated.resources.session_credential_expired
import app.tandemforactual.ui.generated.resources.session_edit_transaction_wrong_account
import app.tandemforactual.ui.generated.resources.session_pending_device_change_notice
import app.tandemforactual.ui.generated.resources.session_sign_in_pending_other_account
import app.tandemforactual.ui.generated.resources.session_sign_out_still_linked
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionIdentityTest {
    @Test
    fun retryKeepsSyncAttentionVisibleUntilSuccess() {
        val previousFailure = SyncPresentationState().failed("Could not sync this budget.".asUiText())

        val retrying = previousFailure.begin("budget-1")

        assertTrue(retrying.isSyncing)
        assertEquals("Could not sync this budget.".asUiText(), retrying.error)
        assertEquals(SyncPresentationState(), retrying.succeeded())
    }

    @Test
    fun stoppingACancelledRetryKeepsThePreviousSyncAttention() {
        val previousFailure = SyncPresentationState().failed("Could not sync this budget.".asUiText())

        val stopped = previousFailure.begin("budget-1").stopped()

        assertFalse(stopped.isSyncing)
        assertEquals(previousFailure.error, stopped.error)
    }

    @Test
    fun restoringStoredDeviceSessionDoesNotWaitForTheRemoteBudgetCatalog() =
        runBlocking {
            val savedSession =
                """{"serverUrl":"https://budget.example.test","token":"saved-token","deviceId":"device-1","principalId":"person-1","budgetIds":["budget-1"]}"""
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String = savedSession

                    override fun write(value: String) = Unit

                    override fun clear() = Unit
                }
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            assertEquals("https://budget.example.test", session.restoreStoredSession())
            assertTrue(session.isAuthenticated)
            assertTrue(session.budgets.isEmpty())
            assertFalse(session.budgetCatalogLoaded)
        }

    @Test
    fun transientCredentialReadFailureKeepsStoredCredentialAndCanBeRetried() =
        runBlocking {
            var readAttempts = 0
            var clearCalls = 0
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String? {
                        readAttempts += 1
                        if (readAttempts == 1) error("Keychain is temporarily unavailable")
                        return null
                    }

                    override fun write(value: String) = Unit

                    override fun clear() {
                        clearCalls += 1
                    }
                }
            val session =
                TandemMobileSession(
                    apiClient = TandemApiClient(),
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            assertNull(session.restoreStoredSession())
            assertEquals(0, clearCalls)
            assertFalse(session.isCredentialStored)
            assertEquals(uiText(Res.string.session_credential_access_failed), session.credentialStorageError)

            assertNull(session.restoreStoredSession())
            assertEquals(2, readAttempts)
            assertEquals(0, clearCalls)
            assertNull(session.credentialStorageError)
        }

    @Test
    fun forgettingThisDeviceLocallyClearsTheSessionAndSavedCredential() =
        runBlocking {
            val savedSession =
                """{"serverUrl":"https://budget.example.test","token":"saved-token","deviceId":"device-1","principalId":"person-1","budgetIds":["budget-1"]}"""
            var clearCalls = 0
            val credentialStore =
                object : DeviceCredentialStore {
                    override fun read(): String = savedSession

                    override fun write(value: String) = Unit

                    override fun clear() {
                        clearCalls += 1
                    }
                }
            val apiClient = TandemApiClient()
            val session =
                TandemMobileSession(
                    apiClient = apiClient,
                    database = null,
                    nowEpochMillis = { 0L },
                    credentialStore = credentialStore,
                )

            session.restoreStoredSession()
            assertTrue(session.authenticatedDevice != null)
            assertTrue(apiClient.isAuthenticated)
            assertTrue(session.isCredentialStored)

            session.forgetDeviceLocally()

            assertNull(session.authenticatedDevice)
            assertFalse(apiClient.isAuthenticated)
            assertNull(apiClient.currentServerUrl)
            assertFalse(session.isCredentialStored)
            assertNull(session.deviceRevocationError)
            assertEquals(1, clearCalls)
        }

    @Test
    fun changingAccountWithUnresolvedWritesRestoresThePreviousIdentity() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val credentialStore = memoryCredentialStore(oldSession)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, credentialStore, newServerClient = ::oldServerClient)

                session.restoreStoredSession()
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://old.example.test", apiClient.currentServerUrl)
                assertEquals("principal-old", session.authenticatedDevice?.principalId)
                assertEquals(listOf("budget-1"), session.loadCachedBudgets().map { it.budgetId })
                assertTrue(repository.hasUnresolvedWrites())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(uiText(Res.string.session_sign_in_pending_other_account), session.signInError)
            } finally {
                database.close()
            }
        }

    @Test
    fun changingIdentityChecksTheMainStorageWhileAnEncryptedBudgetIsOpen() =
        runBlocking {
            val database = newDatabase()
            val vault = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, newServerClient = ::oldServerClient)
                session.restoreStoredSession()
                session.bindEncryptedBudgetDatabase("budget-2", vault)
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))
                assertTrue(repository.hasUnresolvedWrites())

                repository.clearAllLocalData()
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))
                assertTrue(session.acceptAuthenticatedIdentity(newDevice, oldSession))
                assertTrue(repository.findCachedBudgetIds().isEmpty())
            } finally {
                database.close()
                vault.close()
            }
        }

    @Test
    fun changingServerWithTheSamePrincipalIsRejectedWhileWritesRemain() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val oldSession = storedSession("https://old.example.test", "principal-old")
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, newServerClient = ::oldServerClient)
                session.restoreStoredSession()
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-old"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://old.example.test", apiClient.currentServerUrl)
                assertEquals("principal-old", session.authenticatedDevice?.principalId)
                assertTrue(repository.hasUnresolvedWrites())
            } finally {
                database.close()
            }
        }

    @Test
    fun signingInAgainClearsTheEarlierSignInFailureButNotOtherSyncErrors() =
        runBlocking {
            val database = newDatabase()
            try {
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val device = apiClient.restoreStoredSession(storedSession("https://budget.example.test", "principal-1"))
                session.syncPresentation = SyncPresentationState().failed("Sign in again.".asUiText(), "sign_in_expired", 401)
                session.credentialStorageError = uiText(Res.string.session_credential_expired)

                assertTrue(session.acceptAuthenticatedIdentity(device, null))

                assertNull(session.syncError)
                assertEquals(SyncRecovery.RETRY, session.syncRecovery)
                assertNull(session.credentialStorageError)
                session.syncPresentation = SyncPresentationState().failed("Actual is unreachable.".asUiText(), "network-error")
                session.clearSignInFailures()
                assertEquals("Actual is unreachable.".asUiText(), session.syncError)
            } finally {
                database.close()
            }
        }

    @Test
    fun changingIdentityWithoutUnresolvedWritesClearsThePreviousCacheBeforeAdopting() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val oldSession = storedSession("https://old.example.test", "principal-old")
                apiClient.restoreStoredSession(oldSession)
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertTrue(session.acceptAuthenticatedIdentity(newDevice, oldSession))

                assertEquals("https://new.example.test", apiClient.currentServerUrl)
                assertEquals("principal-new", session.authenticatedDevice?.principalId)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(emptyList(), session.loadCachedBudgets())
                assertEquals(
                    """{"serverUrl":"https://new.example.test","principalId":"principal-new"}""",
                    preferences.read()["internal:budget-cache-owner-v1"],
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun interactiveSignInCannotClaimUnknownCacheWhileWritesRemain() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true, saveOwner = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val newDevice = apiClient.restoreStoredSession(storedSession("https://new.example.test", "principal-new"))

                assertFalse(session.acceptAuthenticatedIdentity(newDevice, previousSession = null))

                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.hasUnresolvedWrites())
                assertNull(preferences.read()["internal:budget-cache-owner-v1"])
            } finally {
                database.close()
            }
        }

    @Test
    fun cachedBudgetReadsAreHiddenWhenAuthenticatedIdentityDoesNotOwnTheCache() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val restoredDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-old"))
                session.acceptAuthenticatedIdentity(restoredDevice, null)
                preferences.putValue(
                    "internal:budget-cache-owner-v1",
                    cacheOwner("https://new.example.test", "principal-new"),
                )

                assertTrue(session.loadCachedBudgets().isEmpty())
                session.loadLocalRecords("budget-1")

                assertFalse(session.hasCachedSnapshot)
                assertTrue(session.transactionRecords.isEmpty())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                Unit
            } finally {
                database.close()
            }
        }

    @Test
    fun splitEditsAreBlockedWhenAuthenticatedIdentityDoesNotOwnTheCache() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(
                    repository,
                    preferences,
                    withPendingWrite = false,
                    transactionBodyJson =
                        """{"id":"txn-1","amount":-1000,"account":"checking","isParent":true,"subtransactions":[{"id":"child-1","amount":-500,"category":"food"},{"id":"child-2","amount":-500,"category":"home"}]}""",
                )
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L })
                val restoredDevice = apiClient.restoreStoredSession(storedSession("https://old.example.test", "principal-old"))
                session.acceptAuthenticatedIdentity(restoredDevice, null)
                preferences.putValue(
                    "internal:budget-cache-owner-v1",
                    cacheOwner("https://new.example.test", "principal-new"),
                )

                assertFalse(
                    session.transactions.updateSplit(
                        "budget-1",
                        SplitEdit(
                            parentId = "txn-1",
                            lines =
                                listOf(
                                    SplitEditLine("child-1", -500L, "food"),
                                    SplitEditLine("child-2", -500L, "home"),
                                ),
                            amountMinor = -1_000L,
                            notes = "",
                            payeeId = null,
                        ),
                    ),
                )
                assertEquals(
                    uiText(Res.string.session_edit_transaction_wrong_account),
                    session.transactionWriteMessage,
                )
                assertTrue(repository.readPendingWrites("budget-1").isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun forgettingLocallyKeepsUnresolvedRowsAndExplainsTheyStayOnDevice() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = true)
                val credentialStore = memoryCredentialStore(storedSession("https://old.example.test", "principal-old"))
                val apiClient = TandemApiClient()
                val session = TandemMobileSession(apiClient, database, { 1_000L }, credentialStore)
                session.restoreStoredSession()

                session.forgetDeviceLocally()

                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.hasUnresolvedWrites())
                assertNotNull(repository.findRecord("budget-1", "transaction", "txn-1"))
                assertEquals(uiText(Res.string.session_pending_device_change_notice), pendingDeviceChangeNotice())
            } finally {
                database.close()
            }
        }

    @Test
    fun signingOutRevokesTheServerDeviceBeforeClearingLocalData() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                var savedCredential: String? = storedSession("https://old.example.test", "principal-old")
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
                var revokeCalls = 0
                val apiClient = TandemApiClient()
                val session =
                    TandemMobileSession(
                        apiClient,
                        database,
                        { 1_000L },
                        credentialStore,
                        revokeCurrentDeviceForSignOut = {
                            revokeCalls += 1
                            assertNotNull(savedCredential)
                            assertTrue(repository.findCachedBudgetIds().isNotEmpty())
                        },
                    )
                session.restoreStoredSession()

                assertTrue(session.signOutAndClearLocalData())

                assertEquals(1, revokeCalls)
                assertNull(savedCredential)
                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertEquals("", preferences.read()["internal:budget-cache-owner-v1"])
                assertNull(session.signOutNotice)
            } finally {
                database.close()
            }
        }

    @Test
    fun signingOutOfflineClearsLocalDataAndExplainsHowToRevokeTheServerDevice() =
        runBlocking {
            val database = newDatabase()
            try {
                val preferences = AppPreferencesStore(database)
                val repository = LocalBudgetRepository(database) { 1_000L }
                seedCachedBudget(repository, preferences, withPendingWrite = false)
                var savedCredential: String? = storedSession("https://old.example.test", "principal-old")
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
                val apiClient = TandemApiClient()
                val session =
                    TandemMobileSession(
                        apiClient,
                        database,
                        { 1_000L },
                        credentialStore,
                        revokeCurrentDeviceForSignOut = { throw TandemApiException("network-error") },
                    )
                session.restoreStoredSession()

                assertTrue(session.signOutAndClearLocalData())

                assertNull(savedCredential)
                assertFalse(apiClient.isAuthenticated)
                assertTrue(repository.findCachedBudgetIds().isEmpty())
                assertTrue(session.cachedBudgets.isEmpty())
                assertEquals(uiText(Res.string.session_sign_out_still_linked), session.signOutNotice)
            } finally {
                database.close()
            }
        }

    /** Reaches the server being left, which still answers and has the budget. */
    private fun oldServerClient() = TandemApiClient(http = fakeServer(listOf("budget-1")))
}
