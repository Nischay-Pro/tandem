package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.BUDGET_CACHE_OWNER_KEY
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.Collections
import kotlinx.coroutines.runBlocking

internal const val FIRST_SERVER = "https://first.example.test"
internal const val SECOND_SERVER = "https://second.example.test"
internal const val THIRD_SERVER = "https://third.example.test"
internal const val FIRST_PRINCIPAL = "actual:first.example.test"

internal val firstOwner = budgetCacheOwner(FIRST_SERVER, FIRST_PRINCIPAL)

/** A session signed in to [FIRST_SERVER] whose added servers each list [addedBudgets] and record their requests. */
internal class SavedServerRig(
    val database: TandemDatabase? = null,
    val savedStore: DeviceCredentialStore = memoryCredentialStore(),
    val credentials: DeviceCredentialStore = memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
    var addedBudgets: List<String> = listOf("trip"),
) {
    val requests: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())
    val session: TandemMobileSession

    init {
        val apiClient = TandemApiClient(http = fakeServer(emptyList(), requests))
        val device = runBlocking { apiClient.restoreStoredSession(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)) }
        session =
            TandemMobileSession(
                apiClient,
                database,
                { 1_000L },
                credentialStore = credentials,
                savedServerStore = savedStore,
                newServerClient = { TandemApiClient(http = fakeServer(addedBudgets, requests)) },
            ).also { it.authenticatedDevice = device }
        if (database != null) runBlocking { AppPreferencesStore(database).putValue(BUDGET_CACHE_OWNER_KEY, firstOwner) }
    }

    fun preferences(): AppPreferencesStore = AppPreferencesStore(checkNotNull(database))
}

internal fun fakeServer(
    budgetIds: List<String>,
    requests: MutableList<HttpRequestData> = mutableListOf(),
) = HttpClient(
    MockEngine { request ->
        requests += request
        val path = request.url.encodedPath
        val files = budgetIds.joinToString(",") { """{"fileId":"f-$it","groupId":"$it","name":"Trip","encryptKeyId":null}""" }
        val body =
            when {
                path.endsWith("/account/login") -> """{"status":"ok","data":{"token":"new-token"}}"""
                path.endsWith("/account/validate") -> """{"status":"ok","data":{"validated":true}}"""
                path.endsWith("/sync/list-user-files") -> """{"status":"ok","data":[$files]}"""
                else -> """{"status":"ok","data":{}}"""
            }
        respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
    },
)

/** A store that fails every write once [failing] is set, as a full or locked keychain does. */
internal class FlakyStore(
    initial: String? = null,
) : DeviceCredentialStore {
    var failing = false
    private var value: String? = initial

    override fun read(): String? = value

    override fun write(value: String) {
        check(!failing) { "Keychain write failed" }
        this.value = value
    }

    override fun clear() {
        check(!failing) { "Keychain write failed" }
        value = null
    }
}
