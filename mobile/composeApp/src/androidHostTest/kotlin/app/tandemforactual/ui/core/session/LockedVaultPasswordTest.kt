package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.hasCachedSnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LockedVaultPasswordTest {
    @Test
    fun afterLockingAWrongPasswordStaysLockedAndTheRightOneStillOpensTheVault() {
        for (online in listOf(true, false)) {
            withVault(online = online) { session, vault, saved ->
                assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
                session.unbindEncryptedBudgetDatabase()

                assertEquals(EncryptedBudgetUnlockResult.WRONG_PASSWORD, session.unlockEncryptedBudget(vault, "budget-1", "wrong"))
                assertNull(session.boundEncryptedBudgetId)
                assertEquals(1, vault.tries, "a wrong password never reaches the vault")
                assertEquals(0, vault.created)
                assertTrue(LocalBudgetRepository(saved) { 1_000L }.hasCachedSnapshot("budget-1"))

                assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
                assertEquals("budget-1", session.boundEncryptedBudgetId)
            }
        }
    }

    @Test
    fun aVaultMadeWithAWrongPasswordNoLongerOpensWithIt() =
        withVault(vaultPassword = "wrong") { session, vault, _ ->
            assertEquals(EncryptedBudgetUnlockResult.WRONG_PASSWORD, session.unlockEncryptedBudget(vault, "budget-1", "wrong"))
            assertEquals(0, vault.tries)

            assertEquals(EncryptedBudgetUnlockResult.FAILED, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertEquals(1, vault.created, "the right password starts a new vault, kept only once the budget has synced")
            assertEquals(1, vault.discarded)
        }

    @Test
    fun anOfflineRightPasswordAsksForAConnectionToReplaceAVaultItDoesntOpen() =
        withVault(vaultPassword = "wrong", online = false) { session, vault, _ ->
            assertEquals(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertEquals(1, vault.discarded)
        }

    @Test
    fun unsentEditsAndAVaultThatCantBeReadAreKept() =
        withVault { session, vault, _ ->
            session.markVaultUnsentEdits("budget-1", unsent = true)
            val kept = EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
            assertEquals(kept, session.unlockEncryptedBudget(vault, "budget-1", "wrong"))
            session.markVaultUnsentEdits("budget-1", unsent = false)

            vault.unreadable = true
            assertEquals(EncryptedBudgetUnlockResult.FAILED, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertEquals(0, vault.created)
        }

    private fun withVault(
        vaultPassword: String = RIGHT,
        online: Boolean = true,
        check: suspend (TandemMobileSession, PasswordVault, TandemDatabase) -> Unit,
    ) = runBlocking {
        val main = newDatabase()
        val saved = newDatabase()
        val fresh = newDatabase()
        try {
            seedCachedBudget(LocalBudgetRepository(saved) { 1_000L }, AppPreferencesStore(saved), withPendingWrite = false)
            AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = server(online), budgetFiles = SealedCopy),
                    main,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            session.restoreStoredSession()
            check(session, PasswordVault(vaultPassword, saved, fresh), saved)
            session.stopWork()
        } finally {
            main.close()
            saved.close()
            fresh.close()
        }
    }

    private fun server(online: Boolean) =
        HttpClient(
            MockEngine {
                if (!online) throw IOException("offline")
                respond("""{"status":"ok","methods":[{"method":"password"}],"data":[]}""", HttpStatusCode.OK)
            },
        )

    private class PasswordVault(
        private val password: String,
        private val saved: TandemDatabase,
        private val fresh: TandemDatabase,
    ) : EncryptedBudgetVault {
        var tries = 0
        var created = 0
        var discarded = 0
        var unreadable = false

        override fun hasStore(budgetId: String) = true

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? {
            check(!unreadable) { "The file is busy" }
            tries += 1
            return saved.takeIf { password == this.password }
        }

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            created += 1
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit(): Unit = error("The saved vault would be replaced")

                override suspend fun discard() {
                    discarded += 1
                }
            }
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }

    /** An encrypted copy whose key was made with Node's crypto from [RIGHT]. */
    private object SealedCopy : ActualBudgetFiles {
        override val canSeal = true

        override fun sealedKeyInfo(budgetId: String): String {
            val test =
                buildJsonObject {
                    put("value", "kqk5F9rPn/XdOTg4p9mtIq2eDg==")
                    putJsonObject("meta") {
                        put("iv", "AAECAwQFBgcICQoL")
                        put("authTag", "enrpLX31X8XrJ/bPJQxKkA==")
                    }
                }
            return buildJsonObject {
                put("id", "key-1")
                put("salt", "c2FsdC1mb3ItdGFuZGVt")
                put("test", test.toString())
            }.toString()
        }

        override fun open(budgetId: String): ActualDatabase? = null

        override fun install(
            budgetId: String,
            bytes: ByteArray,
        ): ActualDatabase = error("Nothing is downloaded")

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
        const val RIGHT = "budget-secret"
    }
}
