package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.BudgetKeyWork
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetsErasedException
import app.tandemforactual.data.store.noteBudgetErasure
import app.tandemforactual.data.store.readSyncState
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetKeyUnlockTest {
    private val deriving = CompletableDeferred<Unit>()
    private val release = CountDownLatch(1)
    private val held =
        BudgetKeyWork { unlock ->
            deriving.complete(Unit)
            release.await()
            unlock()
        }

    @Test
    fun aWrongPasswordForAKeyWithSavedSettingsIsStillReportedAsWrong() =
        unlocking(iterations = 220_000) { session, vault ->
            assertEquals(EncryptedBudgetUnlockResult.WRONG_PASSWORD, session.unlockEncryptedBudget(vault, "budget-1", "wrong"))
            assertEquals(BUDGET_PASSWORD_INCORRECT_ERROR_CODE, session.budgetPasswordRejection)
            assertEquals(1, vault.discarded)
        }

    @Test
    fun aWrongPasswordForABudgetNoLongerOpenLeavesTheOpenOneAlone() =
        unlocking(iterations = 220_000) { session, _ ->
            session.observedBudgetId = "budget-2"
            assertNull(session.synchronize("budget-1", "wrong"))
            assertNull(session.budgetPasswordRejection)
            assertNull(session.syncError)

            session.observedBudgetId = "budget-1"
            assertNull(session.synchronize("budget-1", "wrong"))
            assertEquals(BUDGET_PASSWORD_INCORRECT_ERROR_CODE, session.budgetPasswordRejection)
        }

    @Test
    fun aKeyTandemCantReadAsksForAnUpdateAndSavesNothing() =
        unlocking(iterations = 2_000_000_000) { session, vault ->
            assertEquals(EncryptedBudgetUnlockResult.NEEDS_TANDEM_UPDATE, session.unlockEncryptedBudget(vault, "budget-1", "budget-secret"))
            assertEquals(BUDGET_KEY_UNSUPPORTED_ERROR, session.budgetPasswordRejection)
            assertEquals(uiText(Res.string.session_api_budget_key_unsupported), session.syncError)
            assertEquals(1, vault.discarded)
            assertNull(session.boundEncryptedBudgetId)
        }

    @Test
    fun aSlowKeyHoldsNoSyncLockAndLeavingItDropsTheNewVault() =
        unlocking(iterations = 220_000, keyWork = held) { session, vault ->
            coroutineScope {
                val unlocking = launch(Dispatchers.Default) { session.unlockEncryptedBudget(vault, "budget-1", "budget-secret") }
                deriving.await()
                withTimeout(WAIT_MILLIS) { session.withSynchronizationLock { } }
                assertEquals("budget-1", session.boundEncryptedBudgetId)

                withTimeout(WAIT_MILLIS) { unlocking.cancelAndJoin() }
                release.countDown()

                assertEquals(1, vault.discarded)
                assertFalse(session.isSyncing)
                assertNull(session.boundEncryptedBudgetId)
                assertNull(session.scheduleActionEncryptionPasswords["budget-1"])
                assertNull(session.budgetPasswordRejection)
            }
        }

    @Test
    fun openingAnotherBudgetEndsTheWaitQuietly() =
        unlocking(iterations = 220_000, keyWork = held) { session, vault ->
            val other = newDatabase()
            coroutineScope {
                session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "budget-secret").database)
                val syncing = async(Dispatchers.Default) { session.synchronize("budget-1", "budget-secret") }
                deriving.await()
                assertTrue(session.isSyncing, "opening the budget is part of the sync")

                session.bindEncryptedBudgetDatabase("budget-2", other)

                assertNull(withTimeout(WAIT_MILLIS) { syncing.await() })
                release.countDown()
                assertFalse(session.isSyncing)
                assertNull(session.syncError)
                assertEquals("budget-2", session.boundEncryptedBudgetId)
            }
            other.close()
        }

    @Test
    fun anEraseWhileTheKeyIsDerivedStopsTheSyncBeforeItStarts() =
        unlocking(iterations = 220_000, keyWork = held) { session, vault ->
            coroutineScope {
                session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "budget-secret").database)
                var synced = false
                val syncing =
                    async(Dispatchers.Default) {
                        session.openThenSynchronize("budget-1", "budget-secret", background = false) {
                            synced = true
                            null
                        }
                    }
                deriving.await()
                noteBudgetErasure()
                release.countDown()

                assertFailsWith<BudgetsErasedException> { withTimeout(WAIT_MILLIS) { syncing.await() } }
                assertFalse(synced)
            }
        }

    @Test
    fun aSlowKeyNeverHoldsUpSigningOut() =
        unlocking(iterations = 220_000, keyWork = held) { session, vault ->
            coroutineScope {
                session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "budget-secret").database)
                val syncing = async(Dispatchers.Default) { session.synchronize("budget-1", "budget-secret") }
                deriving.await()
                assertTrue(session.isSyncing)

                assertFalse(session.isBusyForSignOut)
                withTimeout(WAIT_MILLIS) { session.forgetDeviceLocally() }
                release.countDown()

                assertNull(withTimeout(WAIT_MILLIS) { syncing.await() })
                assertFalse(session.isSyncing)
                assertNull(session.syncError)
                assertFalse(session.isAuthenticated)
            }
        }

    @Test
    fun aFirstDownloadNeverHoldsUpSigningOutOrSwitchingServer() {
        val leaving =
            listOf<suspend TandemMobileSession.() -> Unit>(
                { assertTrue(signOutAndClearLocalData(), signOutError.toString()) },
                { forgetDevice() },
                { forgetDeviceLocally() },
                {
                    val owner = serverIdentity(SECOND_SERVER, FIRST_PRINCIPAL)
                    saveSavedServers(listOf(SavedServer(SECOND_SERVER, storedSession(SECOND_SERVER, FIRST_PRINCIPAL), owner, emptyList())))
                    assertTrue(switchToSavedServer(savedServers.single()), serverSwitchError.toString())
                },
            )
        for (leave in leaving) {
            val downloading = CompletableDeferred<Unit>()
            val stuck: suspend () -> Unit = {
                downloading.complete(Unit)
                awaitCancellation()
            }
            unlocking(iterations = 220_000, download = stuck) { session, vault ->
                coroutineScope {
                    session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "budget-secret").database)
                    val syncing = async(Dispatchers.Default) { session.synchronize("budget-1", "budget-secret") }
                    withTimeout(WAIT_MILLIS) { downloading.await() }

                    withTimeout(WAIT_MILLIS) { session.leave() }

                    assertNull(withTimeout(WAIT_MILLIS) { syncing.await() })
                    assertFalse(session.isSyncing)
                    assertNull(session.syncError)
                    assertTrue(session.apiClient.currentServerUrl != FIRST_SERVER)
                }
            }
        }
    }

    @Test
    fun aFirstDownloadStoppedForARefusedSignOutOrSwitchStartsAgain() {
        val refused =
            listOf<suspend TandemMobileSession.() -> Boolean>(
                { signOutAndClearLocalData() },
                {
                    saveSavedServers(listOf(SavedServer(SECOND_SERVER, "unreadable", SECOND_SERVER, emptyList())))
                    switchToSavedServer(savedServers.single())
                },
            )
        for (leave in refused) {
            val downloads = Channel<Unit>(Channel.UNLIMITED)
            val stuck: suspend () -> Unit = {
                downloads.send(Unit)
                awaitCancellation()
            }
            val saved = memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL))
            var readable = true
            val credentials =
                object : DeviceCredentialStore by saved {
                    override fun read() = saved.read().also { check(readable) { "locked keychain" } }
                }
            unlocking(iterations = 220_000, download = stuck, credentials = credentials) { session, vault ->
                coroutineScope {
                    session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "budget-secret").database)
                    val syncing = async(Dispatchers.Default) { session.synchronize("budget-1", "budget-secret") }
                    withTimeout(WAIT_MILLIS) { downloads.receive() }
                    readable = false

                    assertFalse(withTimeout(WAIT_MILLIS) { session.leave() })

                    withTimeout(WAIT_MILLIS) { downloads.receive() }
                    assertTrue(session.isSyncing)
                    assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)
                    syncing.cancelAndJoin()
                }
            }
        }
    }

    @Test
    fun aSyncThatCantOpenItsBudgetIsRecordedWithTheBudget() =
        unlocking(iterations = 220_000) { session, vault ->
            session.bindEncryptedBudgetDatabase("budget-1", vault.create("budget-1", "wrong").database)

            assertNull(session.synchronize("budget-1", "wrong", background = true))

            assertEquals(BUDGET_PASSWORD_INCORRECT_ERROR_CODE, session.repository?.readSyncState("budget-1")?.lastErrorCode)
        }

    @Test
    fun cancellingWhileRecordsReloadLeavesNothingOpen() =
        unlocking(iterations = 220_000) { session, vault ->
            for (saved in listOf(null, newDatabase())) {
                vault.saved = saved
                coroutineScope {
                    session.localRecordsMutex.lock()
                    val unlocking = launch(Dispatchers.Default) { session.unlockEncryptedBudget(vault, "budget-1", "budget-secret") }
                    withTimeout(WAIT_MILLIS) { while (session.boundEncryptedBudgetId == null) delay(5) }

                    unlocking.cancel()
                    session.localRecordsMutex.unlock()
                    withTimeout(WAIT_MILLIS) { unlocking.join() }

                    assertNull(session.boundEncryptedBudgetId)
                    assertNull(session.scheduleActionEncryptionPasswords["budget-1"])
                }
                assertEquals(1, vault.discarded, "only the new vault had anything to discard")
            }
        }

    private fun unlocking(
        iterations: Int,
        keyWork: BudgetKeyWork = BudgetKeyWork(),
        download: suspend () -> Unit = {},
        credentials: DeviceCredentialStore = memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
        check: suspend (TandemMobileSession, DiscardingVault) -> Unit,
    ) = runBlocking {
        val main = newDatabase()
        val fresh = newDatabase()
        try {
            AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = encryptedServer(iterations, download), budgetFiles = NothingDownloaded, keyWork = keyWork),
                    main,
                    { 1_000L },
                    credentials,
                    savedServerStore = memoryCredentialStore(),
                )
            session.restoreStoredSession()
            check(session, DiscardingVault(fresh))
            session.stopWork()
        } finally {
            main.close()
            fresh.close()
        }
    }

    /** Lists one encrypted budget whose key was made with Node's crypto from the password "budget-secret". */
    private fun encryptedServer(
        iterations: Int,
        download: suspend () -> Unit,
    ) = HttpClient(
        MockEngine { request ->
            val path = request.url.encodedPath
            if (path.endsWith("/sync/download-user-file")) download()
            val data =
                when {
                    path.endsWith("/account/validate") -> {
                        """{"validated":true}"""
                    }

                    path.endsWith("/sync/list-user-files") -> {
                        """[{"fileId":"file-1","groupId":"budget-1","name":"Home","encryptKeyId":"key-1"}]"""
                    }

                    path.endsWith("/sync/get-user-file-info") -> {
                        """{"fileId":"file-1","groupId":"budget-1","name":"Home","encryptMeta":{"keyId":"key-1"}}"""
                    }

                    path.endsWith("/sync/user-get-key") -> {
                        key(iterations)
                    }

                    else -> {
                        "{}"
                    }
                }
            val body = """{"status":"ok","methods":[{"method":"password"}],"data":$data}"""
            respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
        },
    )

    private fun key(iterations: Int): String {
        val test =
            buildJsonObject {
                put("value", "5Tp38Eu9GljZynPaMw47mCgSQg==")
                putJsonObject("meta") {
                    put("keyId", "key-1")
                    put("algorithm", "aes-256-gcm")
                    put("iv", "AAECAwQFBgcICQoL")
                    put("authTag", "zMnsFUFIIVrVq4zl5bBlBQ==")
                }
                putJsonObject("kdf") {
                    put("algorithm", "pbkdf2-sha512")
                    put("iterations", iterations)
                }
            }
        return buildJsonObject {
            put("id", "key-1")
            put("salt", "c2FsdC1mb3ItdGFuZGVt")
            put("test", test.toString())
        }.toString()
    }

    private class DiscardingVault(
        private val fresh: TandemDatabase,
    ) : EncryptedBudgetVault {
        var discarded = 0
        var saved: TandemDatabase? = null

        override fun hasStore(budgetId: String) = false

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = saved

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget =
            object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit(): Unit = error("The budget never opened")

                override suspend fun discard() {
                    discarded += 1
                }
            }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }

    private object NothingDownloaded : ActualBudgetFiles {
        override fun open(budgetId: String): ActualDatabase? = null

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("The budget never opened")

        override fun remove(budgetId: String) = Unit

        override fun snapshot(
            budgetId: String,
            write: (path: String) -> Unit,
        ): ByteArray = ByteArray(0)

        override fun retire(
            budgetId: String,
            label: String,
        ) = Unit
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
