package app.tandemforactual.api.client

import kotlinx.coroutines.sync.withLock

/** Someone the Actual server lets open a budget, by the name Actual shows for them. */
data class BudgetPerson(
    val userId: String,
    val name: String,
    val owner: Boolean,
)

/**
 * The people Actual lets open [budgetId], owner first. Only a server that signs people in with OpenID keeps a user
 * directory; a password-only server has one unnamed user, so the list is empty there.
 */
suspend fun TandemApiClient.budgetPeople(budgetId: String): List<BudgetPerson> =
    sessionMutex.withLock {
        val client = requireServer()
        call { client.listFiles() }
            .firstOrNull { !it.deleted && it.groupId == budgetId }
            ?.users
            .orEmpty()
            .mapNotNull { user ->
                val name = user.displayName?.takeIf { it.isNotBlank() } ?: user.userName?.takeIf { it.isNotBlank() }
                name?.let { BudgetPerson(user.userId, it, user.owner) }
            }.distinctBy { it.userId }
            .sortedWith(compareByDescending<BudgetPerson> { it.owner }.thenBy { it.name.lowercase() })
    }
