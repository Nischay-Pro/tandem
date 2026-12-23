package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.personPrincipal
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.data.store.sharedPrincipal
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.util.concurrent.CopyOnWriteArrayList

internal const val PEOPLE_SERVER = "https://people.example.test"
internal const val ANA = "ana"
internal const val BEN = "ben"
internal val anyonePrincipal = sharedPrincipal("people.example.test")
internal val anyone = serverIdentity(PEOPLE_SERVER, anyonePrincipal)

internal fun ownerOf(person: String): String = serverIdentity(PEOPLE_SERVER, personPrincipal(anyonePrincipal, person))

/** Actual's own account from before OpenID, which its user directory leaves out. */
internal const val PASSWORD_ACCOUNT = "shared"

/**
 * An Actual server with several people, each budget owned by the first in its [access]. The token `token-ana` signs in Ana,
 * and `saved-token` whoever [savedTokenOf] is.
 */
internal class PeopleServer {
    var people = setOf(ANA, BEN)
    var admins = emptySet<String>()
    var openId = true
    var answers = true
    var signInsWork = true
    var savedTokenOf = ANA
    var access = mapOf("budget-1" to setOf(ANA))
    var directoryReadable = true
    var onRequest: (path: String) -> Unit = {}
    val paths: MutableList<String> = CopyOnWriteArrayList()

    /** Addresses where nothing answers any more. */
    val goneHosts = mutableSetOf<String>()

    /** Addresses that answer with a web page, as a login proxy does. */
    val pageHosts = mutableSetOf<String>()

    /** The value of the `X-Gate` header each address was sent. */
    val gateHeaders: MutableList<Pair<String, String?>> = CopyOnWriteArrayList()

    private val engine =
        MockEngine { request ->
            val path = request.url.encodedPath
            paths += path
            gateHeaders += request.url.host to request.headers["X-Gate"]
            onRequest(path)
            val token = request.headers["x-actual-token"].orEmpty()
            val body = if (answers) answer(path, token) else null
            when {
                !answers || request.url.host in goneHosts -> respond("", HttpStatusCode.ServiceUnavailable)
                request.url.host in pageHosts -> respond("<html></html>")
                !signInsWork && token.isNotEmpty() -> respond(EXPIRED, HttpStatusCode.Unauthorized)
                body == null -> respond("", HttpStatusCode.NotFound)
                else -> respond(body)
            }
        }

    val http = HttpClient(engine)

    /** A client that can be closed without ending [http]. */
    fun newClient() = TandemApiClient(http = HttpClient(engine))

    private fun answer(
        path: String,
        token: String,
    ): String? {
        val person = if (token == "saved-token") savedTokenOf else token.removePrefix("token-").substringBefore('-')
        val method =
            when {
                token.startsWith("actual_") -> "api-key"
                openId && person != PASSWORD_ACCOUNT -> "openid"
                else -> "password"
            }
        return when (path) {
            "/account/login-methods" -> """{"status":"ok","methods":[{"method":"${if (openId) "openid" else "password"}"}]}"""
            "/account/login" -> """{"status":"ok","data":{"token":"token-$PASSWORD_ACCOUNT"}}"""
            "/account/validate" -> """{"status":"ok","data":{"validated":true,"userId":"$person","loginMethod":"$method"}}"""
            "/sync/list-user-files" -> """{"status":"ok","data":[${filesFor(person, seesAll = !openId || method == "api-key")}]}"""
            "/admin/users/" -> people.joinToString(",", "[", "]") { """{"id":"$it"}""" }.takeIf { directoryReadable }
            else -> NO_SIGN_IN_NEEDED[path]
        }
    }

    private fun filesFor(
        person: String,
        seesAll: Boolean,
    ): String =
        access.filterValues { seesAll || person in admins || person in it }.entries.joinToString(",") { (budgetId, users) ->
            val named =
                users.joinToString(",") {
                    val name = if (it == PASSWORD_ACCOUNT) "" else it
                    """{"userId":"$it","userName":"$name","owner":${it == users.first()}}"""
                }
            """{"fileId":"f-$budgetId","groupId":"$budgetId","name":"Home","usersWithAccess":[$named]}"""
        }
}

private val NO_SIGN_IN_NEEDED = mapOf("/account/needs-bootstrap" to """{"status":"ok","data":{"bootstrapped":true}}""")

/** A device signed out of [server] that can sign people in to it; [savedSession] is the sign-in kept from before. */
internal class PeopleRig(
    val database: TandemDatabase = newDatabase(),
    val server: PeopleServer = PeopleServer(),
    savedSession: String? = null,
    vault: EncryptedBudgetVault? = null,
    budgetFiles: ActualBudgetFiles? = null,
    erasure: DeviceErasure? = null,
) {
    val credentials = memoryCredentialStore(savedSession)
    val preferences = AppPreferencesStore(database)
    val repository = LocalBudgetRepository(database) { 1_000L }
    val session =
        TandemMobileSession(
            TandemApiClient(http = server.http, budgetFiles = budgetFiles),
            database,
            { 1_000L },
            credentials,
            newServerClient = server::newClient,
            budgetVault = vault,
            erasure = erasure,
        )

    suspend fun signIn(
        person: String,
        token: String = "token-$person",
    ): Boolean = session.signInWithApiKey(PEOPLE_SERVER, token)

    /** Saves `budget-1` on this device under [owner], optionally with an edit waiting. */
    suspend fun saveBudget(
        owner: String,
        withPendingWrite: Boolean,
    ) {
        seedCachedBudget(repository, preferences, withPendingWrite, saveOwner = false)
        preferences.claimBudgets(owner, listOf("budget-1"))
    }

    /** Opens the app after an update, with the budget and sign-in an older version saved. */
    suspend fun updateFromOlderVersion(withPendingWrite: Boolean) {
        preferences.putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, anyone)
        saveBudget(anyone, withPendingWrite)
        session.restoreStoredSession()
    }

    suspend fun activeOwner(): String? = preferences.read()[AppPreferencesStore.ACTIVE_SERVER_KEY]

    suspend fun savedOwner(): String? = session.budgetServerMap()["budget-1"]

    fun onlyHeldBudget(): HeldBudget = session.heldBudgets.single()

    fun shownBudgets(): List<String> = session.cachedBudgets.map { it.budgetId }
}

/** Budget copies that can't be opened: [onOpen] says why. */
internal class ClosedBudgetFiles(
    private val onOpen: () -> TandemApiException,
) : ActualBudgetFiles {
    override fun open(budgetId: String): ActualDatabase? = throw onOpen()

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

/** A vault that only knows it holds a locked copy of `budget-1`. */
internal object LockedVault : EncryptedBudgetVault {
    override fun hasStore(budgetId: String): Boolean = budgetId == "budget-1"

    override suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase? = null

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget = error("The locked vault is never replaced")

    override fun delete(budgetId: String) = Unit

    override fun deleteAll() = Unit
}

/** Holds only an old vault set aside for budget-1. */
internal object SetAsideVault : EncryptedBudgetVault by LockedVault {
    override val setAsideBudgetIds = setOf("budget-1")

    override fun hasStore(budgetId: String) = false
}

private const val EXPIRED = """{"status":"error","reason":"token-expired"}"""
