package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.BUDGET_PASSWORD_INCORRECT_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetKeyUnlockTest {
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

    private fun unlocking(
        iterations: Int,
        check: suspend (TandemMobileSession, DiscardingVault) -> Unit,
    ) = runBlocking {
        val main = newDatabase()
        val fresh = newDatabase()
        try {
            AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = encryptedServer(iterations), budgetFiles = NothingDownloaded),
                    main,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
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
    private fun encryptedServer(iterations: Int) =
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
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

        override fun hasStore(budgetId: String) = false

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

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
}
