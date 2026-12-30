package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.SERVER_SWITCH_WAIT_MILLIS
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.net.URI
import java.util.Collections
import kotlinx.coroutines.runBlocking

internal const val FIRST_SERVER = "https://first.example.test"
internal const val SECOND_SERVER = "https://second.example.test"
internal const val THIRD_SERVER = "https://third.example.test"
internal const val FIRST_PRINCIPAL = "actual:first.example.test"

internal val firstOwner = serverIdentity(FIRST_SERVER, FIRST_PRINCIPAL)

/** A session signed in to [FIRST_SERVER] whose added servers each list [addedBudgets] and record their requests. */
internal class SavedServerRig(
    val database: TandemDatabase? = null,
    val savedStore: DeviceCredentialStore = memoryCredentialStore(),
    val credentials: DeviceCredentialStore = memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
    var addedBudgets: List<String> = listOf("trip"),
    proof: OpenIdLoginProofState = OpenIdLoginProofState { 1_000L },
    serverSwitchWaitMillis: Long = SERVER_SWITCH_WAIT_MILLIS,
    budgetFiles: ActualBudgetFiles? = null,
    var gone: Boolean = false,
) {
    val requests: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())
    val session: TandemMobileSession

    init {
        val apiClient = TandemApiClient(http = fakeServer(emptyList(), requests), budgetFiles = budgetFiles)
        val device = runBlocking { apiClient.restoreStoredSession(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)) }
        session =
            TandemMobileSession(
                apiClient,
                database,
                { 1_000L },
                credentialStore = credentials,
                savedServerStore = savedStore,
                openIdLoginProofState = proof,
                serverSwitchWaitMillis = serverSwitchWaitMillis,
                newServerClient = { TandemApiClient(http = if (gone) unreachableServer() else fakeServer(addedBudgets, requests)) },
            ).also { it.authenticatedDevice = device }
        if (database != null) runBlocking { AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner) }
    }

    fun preferences(): AppPreferencesStore = AppPreferencesStore(checkNotNull(database))
}

internal fun unreachableServer() = HttpClient(MockEngine { respond("", HttpStatusCode.BadGateway) })

internal fun fakeServer(
    budgetIds: List<String>,
    requests: MutableList<HttpRequestData> = mutableListOf(),
    before: suspend () -> Unit = {},
    listed: String? = null,
) = HttpClient(
    MockEngine { request ->
        requests += request
        before()
        if (request.asksForARefusedReturn()) {
            return@MockEngine respond("""{"status":"error","reason":"Invalid redirect URL"}""", HttpStatusCode.BadRequest)
        }
        val path = request.url.encodedPath
        val files =
            listed ?: budgetIds.joinToString(",") { """{"fileId":"f-$it","groupId":"$it","name":"Trip","encryptKeyId":null}""" }
        val body =
            when {
                path.endsWith(
                    "/account/login",
                ) -> """{"status":"ok","data":{"token":"new-token","returnUrl":"https://idp.example.test/authorize"}}"""

                path.endsWith("/account/validate") -> """{"status":"ok","data":{"validated":true}}"""

                path.endsWith("/account/login-methods") -> """{"status":"ok","methods":[{"method":"password","active":1}]}"""

                path.endsWith("/sync/list-user-files") -> """{"status":"ok","data":[$files]}"""

                else -> """{"status":"ok","data":{}}"""
            }
        respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
    },
)

/** Actual sends a browser sign-in back only to its own address or to `localhost` over plain HTTP. */
private suspend fun HttpRequestData.asksForARefusedReturn(): Boolean {
    val asked = Regex(""""returnUrl":"([^"]+)"""").find(body.toByteArray().decodeToString())?.groupValues?.get(1) ?: return false
    val address = URI(asked)
    return address.host != url.host && !(address.host == "localhost" && address.scheme == "http")
}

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

/** A store that can't be read, as a keychain is before the device is first unlocked. */
internal class UnreadableStore : DeviceCredentialStore {
    var written: String? = null

    override fun read(): String? = error("Keychain locked")

    override fun write(value: String) {
        written = value
    }

    override fun clear() {
        written = null
    }
}
