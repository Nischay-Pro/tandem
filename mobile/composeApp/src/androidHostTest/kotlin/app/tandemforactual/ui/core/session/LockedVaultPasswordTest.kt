package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetKeyWork
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.hasCachedSnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

            val asks = EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD_FOR_PLANS
            assertEquals(asks, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertEquals(0, vault.created)
            val without = session.unlockEncryptedBudget(vault, "budget-1", RIGHT, setVaultAside = true)
            assertEquals(EncryptedBudgetUnlockResult.FAILED, without, "a new vault is kept only once the budget has synced")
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

    @Test
    fun aReplacedVaultWithUnsentEditsAsksForItsOwnPasswordOnlyOnceTheRightOneIsProven() =
        withVault(vaultPassword = "other") { session, vault, _ ->
            session.markVaultUnsentEdits("budget-1", unsent = true)
            val kept = EncryptedBudgetUnlockResult.VAULT_KEPT_FOR_UNSENT_EDITS
            assertEquals(kept, session.unlockEncryptedBudget(vault, "budget-1", "other"))
            assertEquals(kept, session.reopenReplacedVault(vault, "budget-1", "other", UnlockSecret("other")))
            assertEquals(0, vault.tries)

            assertEquals(EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertNull(session.boundEncryptedBudgetId)
            assertEquals(0, vault.created)
        }

    @Test
    fun aVaultHoldingOnlySavedTransactionsIsKeptLikeOneWithUnsentEdits() =
        withVault(vaultPassword = "other") { session, vault, _ ->
            vault.waiting = listOf("e c2F2ZWQ=")
            assertEquals(EncryptedBudgetUnlockResult.NEEDS_VAULT_PASSWORD, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
            assertEquals(0, vault.created)
        }

    @Test
    fun theOldPasswordGivesTheVaultTheRightOneAndKeepsEverythingInIt() =
        withVault(vaultPassword = "other", withPendingWrite = true) { session, vault, saved ->
            session.markVaultUnsentEdits("budget-1", unsent = true)
            val before = LocalBudgetRepository(saved) { 1_000L }.budgetWrites("budget-1")
            val wrong = session.reopenReplacedVault(vault, "budget-1", RIGHT, UnlockSecret("nope"))
            assertEquals(EncryptedBudgetUnlockResult.VAULT_PASSWORD_WRONG, wrong)

            vault.crashes = true
            val crashed = session.reopenReplacedVault(vault, "budget-1", RIGHT, UnlockSecret("other"))
            assertEquals(EncryptedBudgetUnlockResult.FAILED, crashed)
            assertEquals("other", vault.password)
            vault.crashes = false

            vault.failsAfterChange = true
            assertEquals(crashed, session.reopenReplacedVault(vault, "budget-1", RIGHT, UnlockSecret("other")))
            val opened = session.reopenReplacedVault(vault, "budget-1", RIGHT, UnlockSecret("other"))

            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, opened, "the password was already changed")
            assertEquals(RIGHT, vault.password)
            assertEquals(0, vault.created)
            val after = LocalBudgetRepository(saved) { 1_000L }.budgetWrites("budget-1")
            assertEquals(before.map { it.operationId to it.idempotencyKey }, after.map { it.operationId to it.idempotencyKey })
        }

    @Test
    fun oneTryWithTheOldPasswordDerivesTheBudgetsKeyOnce() {
        val derivations = AtomicInteger()
        val counting =
            BudgetKeyWork { unlock ->
                derivations.incrementAndGet()
                unlock()
            }
        withVault(vaultPassword = "other", keyWork = counting) { session, vault, _ ->
            val opened = session.reopenReplacedVault(vault, "budget-1", RIGHT, UnlockSecret("other"))

            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, opened)
            assertEquals(1, derivations.get())
        }
    }

    @Test
    fun goingOnWithoutTheChangesNeverDropsTheOldVaultBeforeTheBudgetIsBack() =
        withVault(vaultPassword = "other", online = false) { session, vault, _ ->
            session.markVaultUnsentEdits("budget-1", unsent = true)

            val result = session.unlockEncryptedBudget(vault, "budget-1", RIGHT, setVaultAside = true)

            assertEquals(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, result)
            assertEquals(1, vault.discarded)
            assertEquals(setOf("budget-1"), session.vaultsWithUnsentEdits())
        }

    @Test
    fun goingOnWithoutTheOldVaultSetsItAsideOnceTheBudgetIsBack() {
        for (saves in listOf(true, false)) {
            withVault(vaultPassword = "other", files = SealedFilesOnDisk(), http = EncryptedActualServer().http) { session, vault, _ ->
                session.markVaultUnsentEdits("budget-1", unsent = true)
                vault.saves = saves

                val result = session.unlockEncryptedBudget(vault, "budget-1", RIGHT, setVaultAside = true)

                assertEquals(if (saves) EncryptedBudgetUnlockResult.UNLOCKED else EncryptedBudgetUnlockResult.FAILED, result)
                assertEquals(if (saves) listOf("other") else emptyList(), vault.setAside)
                assertEquals(if (saves) 0 else 1, vault.discarded)
                assertEquals(if (saves) RIGHT else "other", vault.password)
                if (saves) {
                    withTimeout(5_000) { while (session.vaultsWithUnsentEdits().isNotEmpty()) delay(5) }
                } else {
                    assertEquals(setOf("budget-1"), session.vaultsWithUnsentEdits())
                    assertNull(session.boundEncryptedBudgetId)
                }
            }
        }
    }

    @Test
    fun aVaultWithNoKeyDetailsOnTheDeviceIsCheckedWithTheServer() {
        val online = mapOf("other" to EncryptedBudgetUnlockResult.WRONG_PASSWORD, RIGHT to EncryptedBudgetUnlockResult.UNLOCKED)
        for (files in listOf(NoCopy, DamagedCopy)) {
            online.forEach { (password, expected) ->
                withVault(vaultPassword = password, files = files, listed = true) { session, vault, _ ->
                    assertEquals(expected, session.unlockEncryptedBudget(vault, "budget-1", password))
                }
            }
            withVault(files = files, online = false) { session, vault, _ ->
                assertEquals(EncryptedBudgetUnlockResult.NEEDS_CONNECTION, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
                assertEquals(0, vault.tries)
            }
        }
        withVault(files = NoCopy, signedOut = true) { session, vault, _ ->
            assertEquals(EncryptedBudgetUnlockResult.NEEDS_SIGN_IN, session.unlockEncryptedBudget(vault, "budget-1", RIGHT))
        }
        withVault(files = NoCopy) { session, vault, _ ->
            val gone = session.unlockEncryptedBudget(vault, "budget-1", RIGHT)
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, gone, "only the vault can check a budget the server no longer has")
        }
    }

    private fun withVault(
        vaultPassword: String = RIGHT,
        online: Boolean = true,
        withPendingWrite: Boolean = false,
        files: ActualBudgetFiles = SealedCopy,
        listed: Boolean = false,
        signedOut: Boolean = false,
        http: HttpClient = server(online, listed),
        keyWork: BudgetKeyWork = BudgetKeyWork(),
        check: suspend (TandemMobileSession, PasswordVault, TandemDatabase) -> Unit,
    ) = runBlocking {
        val main = newDatabase()
        val saved = newDatabase()
        val fresh = newDatabase()
        try {
            seedCachedBudget(LocalBudgetRepository(saved) { 1_000L }, AppPreferencesStore(saved), withPendingWrite = withPendingWrite)
            AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = http, budgetFiles = files, keyWork = keyWork),
                    main,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            if (!signedOut) session.restoreStoredSession()
            check(session, PasswordVault(vaultPassword, saved, fresh), saved)
            session.stopWork()
        } finally {
            main.close()
            saved.close()
            fresh.close()
        }
    }

    private fun server(
        online: Boolean,
        listed: Boolean,
    ) = HttpClient(
        MockEngine { request ->
            if (!online) throw IOException("offline")
            val data =
                when {
                    request.url.encodedPath.endsWith("/sync/user-get-key") -> SealedCopy.sealedKeyInfo("budget-1")
                    listed -> """[{"fileId":"file-1","groupId":"budget-1","name":"Home","encryptKeyId":"key-1"}]"""
                    else -> "[]"
                }
            respond("""{"status":"ok","methods":[{"method":"password"}],"data":$data}""", HttpStatusCode.OK)
        },
    )

    private object NoCopy : ActualBudgetFiles by SealedCopy {
        override fun sealedKeyInfo(budgetId: String): String? = null
    }

    private object DamagedCopy : ActualBudgetFiles by SealedCopy {
        override fun sealedKeyInfo(budgetId: String) = """{"id":"key-1","salt":"salt","test":"broken"}"""
    }

    private class PasswordVault(
        var password: String,
        private val saved: TandemDatabase,
        private val fresh: TandemDatabase,
    ) : EncryptedBudgetVault {
        var tries = 0
        var created = 0
        var discarded = 0
        var unreadable = false
        var crashes = false
        var failsAfterChange = false
        var saves = true
        val setAside = mutableListOf<String>()
        var waiting = emptyList<String>()
        private var failsNextOpen = false

        override fun inboxFile(budgetId: String): InboxFile =
            object : InboxFile {
                override suspend fun append(line: String) = Unit

                override suspend fun lines() = waiting

                override suspend fun remove(handled: Set<String>) = Unit
            }

        override fun hasStore(budgetId: String) = true

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? {
            check(!unreadable) { "The file is busy" }
            tries += 1
            if (failsNextOpen) {
                failsNextOpen = false
                error("The file can't be read just now")
            }
            return saved.takeIf { password == this.password }
        }

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            created += 1
            val vault = this
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commitSettingAside() {
                    check(saves) { "The device is full" }
                    setAside += vault.password
                    vault.password = password
                }

                override suspend fun commit(): Unit = error("The saved vault would be replaced")

                override suspend fun discard() {
                    discarded += 1
                }
            }
        }

        override suspend fun changePassword(
            budgetId: String,
            oldPassword: String,
            oldKey: ByteArray?,
            newPassword: String,
        ): Boolean {
            if (oldPassword != password) return false
            check(!crashes) { "Stopped before the new password was saved" }
            password = newPassword
            failsNextOpen = failsAfterChange
            failsAfterChange = false
            return true
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }

    private companion object {
        const val RIGHT = SEALED_COPY_PASSWORD
    }
}
