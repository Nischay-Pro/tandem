package app.tandemforactual.api.client

import app.tandemforactual.data.store.apiKeyPrincipal
import app.tandemforactual.data.store.personPrincipal
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Asks who [signedIn], saved before Tandem recorded the person, belongs to. Nothing changes until [usePerson]. */
suspend fun TandemApiClient.readSignedInPerson(signedIn: AuthenticatedDevice): AuthenticatedDevice =
    sessionMutex.withLock {
        val client = requireServer()
        signedIn.copy(principalId = call { client.principal(signedIn.principalId) }, personConfirmed = true)
    }

/** Whether the server keeps people apart. It says so without a working sign-in, so an expired one doesn't matter. */
suspend fun TandemApiClient.keepsPeopleApart(): Boolean =
    sessionMutex.withLock {
        val client = requireServer()
        call { client.offersOpenId() }
    }

/** Names [signedIn] as [person] in the saved sign-in; false when someone else signed in meanwhile. */
suspend fun TandemApiClient.usePerson(
    signedIn: AuthenticatedDevice,
    person: AuthenticatedDevice,
): Boolean =
    sessionMutex.withLock {
        isSignedInAs(signedIn).also { same -> if (same) device = person }
    }

/** Whether this client still holds the sign-in [signedIn]. Inside [withExclusiveSession] the answer can't change. */
fun TandemApiClient.isSignedInAs(signedIn: AuthenticatedDevice?): Boolean = device == signedIn

/**
 * Restores a saved sign-in for background work. Null when the server names a person that sign-in was saved without, as
 * only the app can move the budgets to them.
 */
suspend fun TandemApiClient.restoreBackgroundSession(value: String): AuthenticatedDevice? {
    val saved = restoreStoredSession(value)
    return saved.takeIf { it.personConfirmed || readSignedInPerson(it).principalId == it.principalId }
}

/** [budgetId] as the server lists it for the saved sign-in now, which may be newer than the sign-in itself. */
suspend fun TandemApiClient.backgroundBudget(
    savedSession: String,
    budgetId: String,
): BudgetCatalogItem? = restoreBackgroundSession(savedSession)?.let { listBudgets().firstOrNull { it.budgetId == budgetId } }

/** Reads what [userId] can open; null is an API key, whose person the server doesn't name. */
suspend fun TandemApiClient.budgetAccess(userId: String?): BudgetAccess =
    sessionMutex.withLock {
        val client = requireServer()
        call {
            val people = userId?.let { client.peopleIds() }
            val files = client.listFiles().filter { !it.deleted }.mapNotNull { file -> file.groupId?.let { it to file.users } }

            fun isPerson(user: ActualFileUser) = user.userId == userId || (user.userName != "" && people?.contains(user.userId) != false)

            fun budgets(matching: (List<ActualFileUser>) -> Boolean) =
                files.filter { (_, users) -> matching(users.filter(::isPerson)) }.mapTo(mutableSetOf()) { it.first }
            BudgetAccess(
                listed = budgets { true },
                granted = budgets { users -> users.any { it.userId == userId } },
                shared = budgets { users -> users.distinctBy { it.userId }.size > 1 },
                unowned = budgets { users -> users.none { it.owner } },
                people = people,
            )
        }
    }

/**
 * Who is signed in: [shared] itself on a server without separate people, otherwise the server's own id for the person.
 * [account] is what the server already said about the sign-in, if it was asked.
 */
internal suspend fun ActualServerClient.principal(
    shared: String,
    account: JsonObject? = null,
): String {
    val key = token?.takeIf { it.startsWith(API_KEY_PREFIX) }
    return when {
        account?.serverText("loginMethod") != OPEN_ID_METHOD && !offersOpenId() -> shared
        key != null -> apiKeyPrincipal(shared, sha256(key.encodeToByteArray()).toHexString())
        else -> personPrincipal(shared, userId(account ?: signedInAccount()))
    }
}

private fun userId(account: JsonObject?): String {
    if (account == null) throw ActualServerException("unauthorized", HttpStatusCode.Unauthorized.value)
    return account.serverText("userId") ?: throw ActualServerException("invalid-response")
}

/** Actual keeps separate people only while OpenID is set up, even for someone who signs in with the password. */
private suspend fun ActualServerClient.offersOpenId(): Boolean {
    val methods =
        json(http.get("$base/account/login-methods"))["methods"] as? JsonArray ?: throw ActualServerException("invalid-response")
    return methods.any { (it as? JsonObject)?.serverText("method") == OPEN_ID_METHOD }
}

/** The people in the server's user directory, or null when it can't be read. */
private suspend fun ActualServerClient.peopleIds(): Set<String>? {
    val response = http.get("$base/admin/users/") { auth() }
    if (!response.status.isSuccess()) return null
    val people =
        try {
            Json.parseToJsonElement(response.bodyAsText()) as? JsonArray
        } catch (_: SerializationException) {
            null
        }
    return people?.mapNotNull { (it as? JsonObject)?.serverText("id") }?.toSet()
}

internal const val OPEN_ID_METHOD = "openid"
