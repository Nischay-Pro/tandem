package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SignInKindTest : BudgetSyncCoordinatorFixtures() {
    private val shared = sharedPrincipal("a.example")
    private val anyone = serverIdentity(URL, shared)
    private val ana = serverIdentity(URL, personPrincipal(shared, "ana"))
    private val ben = serverIdentity(URL, personPrincipal(shared, "ben"))
    private val elsewhere = serverIdentity("https://b.example", personPrincipal("actual:b.example", "ana"))

    @Test
    fun aPrincipalSaysWhetherItNamesAPerson() {
        assertEquals("actual:a.example", shared)
        assertEquals(SignInKind.SHARED, signInKind(shared))
        assertEquals(SignInKind.PERSON, signInKind(personPrincipal(shared, "ana")))
        assertEquals(SignInKind.API_KEY, signInKind(apiKeyPrincipal(shared, "abc")))
        assertEquals(SignInKind.PERSON, signInKind("p"))
        assertEquals("ana", personId(personPrincipal(shared, "ana")))
        assertNull(personId(shared))
        assertNull(personId(apiKeyPrincipal(shared, "abc")))
        assertEquals(SignInKind.SHARED, ownerKind(anyone))
        assertEquals(SignInKind.PERSON, ownerKind(ana))
    }

    @Test
    fun afterSigningOutTheDeviceBelongsToNobodyOnThatServer() {
        val nobody = signedOutOwner(ana)

        assertEquals(nobody, signedOutOwner(serverIdentity(URL, apiKeyPrincipal(shared, "abc"))))
        assertTrue(sameActualServer(ana, nobody))
        assertFalse(nobody in setOf(ana, ben, anyone))
        assertEquals("", ownerPerson(nobody))
        assertEquals("ana", ownerPerson(ana))
        assertNull(ownerPerson(anyone))
        val preferences = mapOf(ACTIVE to nobody, SERVERS to JsonObject(mapOf("mine" to JsonPrimitive(ana))).toString())
        assertNull(sharedBudgetId(preferences + ("selectedBudgetId" to "mine")))
        assertEquals("", ownerPerson(signedOutOwner("not an owner")))
    }

    @Test
    fun ownersMatchByServerWhateverThePerson() {
        assertTrue(sameActualServer(ana, ben))
        assertTrue(sameActualServer("one", "one"))
        assertFalse(sameActualServer(ana, elsewhere))
        assertFalse(sameActualServer("one", "two"))
        assertFalse(sameActualServer(ana, "[]"))
        assertFalse(sameActualServer("{", ana))
        assertEquals(URL, ownerServerUrl(ana))
        assertNull(ownerServerUrl("one"))
    }

    @Test
    fun otherPeoplesBudgetsAreTheOnesOnTheSameServerOnly() {
        val owners = mapOf("mine" to ana, "theirs" to ben, "unnamed" to anyone, "away" to elsewhere)
        val preferences = mapOf(ACTIVE to ana, SERVERS to JsonObject(owners.mapValues { JsonPrimitive(it.value) }).toString())

        assertEquals(mapOf("theirs" to ben, "unnamed" to anyone), budgetsOfOtherPeople(preferences))
        assertEquals(emptyMap(), budgetsOfOtherPeople(preferences - ACTIVE))
        assertEquals("mine", sharedBudgetId(preferences + ("selectedBudgetId" to "mine")))
        assertNull(sharedBudgetId(preferences + ("selectedBudgetId" to "theirs")))
    }

    @Test
    fun signingInGivesThePersonTheirBudgetsAndLeavesTheRest(): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val store = AppPreferencesStore(database)
                store.signInAs(anyone, emptyList())
                assertEquals(mapOf(ACTIVE to anyone), store.read())
                store.claimBudgets(anyone, listOf("a", "b"))

                store.signInAs(ana, listOf("a"))

                assertEquals(ana, store.read()[ACTIVE])
                assertEquals(mapOf("a" to ana, "b" to anyone), budgetServers(store.read()))
            } finally {
                database.close()
            }
        }

    private companion object {
        const val URL = "https://a.example"
        const val SERVERS = AppPreferencesStore.BUDGET_SERVERS_KEY
        const val ACTIVE = AppPreferencesStore.ACTIVE_SERVER_KEY
    }
}
