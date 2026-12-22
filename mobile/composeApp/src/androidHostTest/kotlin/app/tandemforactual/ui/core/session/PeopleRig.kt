package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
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

/** An Actual server with several people. The token `token-ana` signs in Ana, and `saved-token` whoever [savedTokenOf] is. */
internal class PeopleServer {
    var people = setOf(ANA, BEN)
    var admins = emptySet<String>()
    var openId = true
    var answers = true
    var savedTokenOf = ANA
    var access = mapOf("budget-1" to setOf(ANA))
    val paths: MutableList<String> = CopyOnWriteArrayList()

    val http =
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                paths += path
                val token = request.headers["x-actual-token"].orEmpty()
                val body = if (answers) answer(path, token) else null
                when {
                    !answers -> respond("", HttpStatusCode.ServiceUnavailable)
                    body == null -> respond("", HttpStatusCode.NotFound)
                    else -> respond(body)
                }
            },
        )

    private fun answer(
        path: String,
        token: String,
    ): String? {
        val person = if (token == "saved-token") savedTokenOf else token.removePrefix("token-").substringBefore('-')
        val method =
            when {
                token.startsWith("actual_") -> "api-key"
                openId -> "openid"
                else -> "password"
            }
        return when (path) {
            "/account/login-methods" -> """{"status":"ok","methods":[{"method":"${if (openId) "openid" else "password"}"}]}"""
            "/account/login" -> """{"status":"ok","data":{"token":"token-shared"}}"""
            "/account/validate" -> """{"status":"ok","data":{"validated":true,"userId":"$person","loginMethod":"$method"}}"""
            "/sync/list-user-files" -> """{"status":"ok","data":[${filesFor(person, seesAll = !openId || method == "api-key")}]}"""
            "/admin/users/" -> people.joinToString(",", "[", "]") { """{"id":"$it"}""" }
            else -> null
        }
    }

    private fun filesFor(
        person: String,
        seesAll: Boolean,
    ): String =
        access.filterValues { seesAll || person in admins || person in it }.entries.joinToString(",") { (budgetId, users) ->
            val named = users.joinToString(",") { """{"userId":"$it"}""" }
            """{"fileId":"f-$budgetId","groupId":"$budgetId","name":"Home","usersWithAccess":[$named]}"""
        }
}

/** A device signed out of [server] that can sign people in to it; [savedSession] is the sign-in kept from before. */
internal class PeopleRig(
    val database: TandemDatabase = newDatabase(),
    val server: PeopleServer = PeopleServer(),
    savedSession: String? = null,
) {
    val credentials = memoryCredentialStore(savedSession)
    val preferences = AppPreferencesStore(database)
    val repository = LocalBudgetRepository(database) { 1_000L }
    val session = TandemMobileSession(TandemApiClient(http = server.http), database, { 1_000L }, credentials)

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

    suspend fun savedOwner(): String? = session.budgetServerMap()["budget-1"]

    fun shownBudgets(): List<String> = session.cachedBudgets.map { it.budgetId }
}
