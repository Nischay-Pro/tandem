package app.tandemforactual.api.client

import app.tandemforactual.data.store.AppPreferencesStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SignedInPersonTest {
    private val url = "https://budget.example"
    private val shared = "actual:budget.example"

    private var openId = true
    private var saysMethods = true
    private var methodsStatus = HttpStatusCode.OK
    private var account: String? = """"data":{"validated":true,"userId":"u1","userName":"ana","loginMethod":"openid"}"""
    private var users = """[{"id":"u1","userName":"ana"},{"id":"u2","userName":"ben"},{"userName":"no id"},3]"""
    private var usersStatus = HttpStatusCode.OK

    private val client =
        TandemApiClient(
            http =
                HttpClient(
                    MockEngine { request ->
                        when (request.url.encodedPath) {
                            "/account/login-methods" -> {
                                val methods = if (openId) """3,{"method":"password"},{"method":"openid"}""" else """{"method":"password"}"""
                                val answer = if (saysMethods) ""","methods":[$methods]""" else ""
                                respond("""{"status":"ok"$answer}""", methodsStatus)
                            }

                            "/account/login" -> {
                                respond("""{"status":"ok","data":{"token":"session"}}""")
                            }

                            "/account/validate" -> {
                                account?.let { respond("""{"status":"ok",$it}""") }
                                    ?: respond("""{"status":"error","reason":"unauthorized"}""", HttpStatusCode.Unauthorized)
                            }

                            "/sync/list-user-files" -> {
                                respond(FILES)
                            }

                            "/admin/users/" -> {
                                respond(users, usersStatus)
                            }

                            else -> {
                                respond("", HttpStatusCode.NotFound)
                            }
                        }
                    },
                ),
        )

    @Test
    fun anOpenIdSignInIsNamedByTheServersIdForThePersonEveryTime(): Unit =
        runBlocking {
            val first = client.signInWithToken(url, "token-1")
            val again = client.signInWithToken(url, "token-2")

            assertEquals("$shared#u1", first.principalId)
            assertEquals(first.principalId, again.principalId)
            assertFalse("ana" in first.principalId)
            val stored = checkNotNull(client.exportStoredSession())
            assertEquals(again, client.restoreStoredSession(stored))
        }

    @Test
    fun aPasswordSignInNamesAPersonOnlyWhileOpenIdIsSetUp(): Unit =
        runBlocking {
            assertEquals("$shared#u1", client.signInWithPassword(url, "secret", "Phone").principalId)

            openId = false
            account = """"data":{"validated":true,"userId":"u1","loginMethod":"password"}"""
            assertEquals(shared, client.signInWithPassword(url, "secret", "Phone").principalId)
            assertEquals(shared, client.signInWithToken(url, "token").principalId)
        }

    @Test
    fun aSignInFailsWhenTheServerDoesntSayWhoItIs(): Unit =
        runBlocking {
            account = """"data":{"validated":true,"loginMethod":"openid"}"""
            assertEquals("invalid_response", assertFailsWith<TandemApiException> { client.signInWithToken(url, "token") }.errorCode)
            account = """"other":1"""
            assertEquals("invalid_response", assertFailsWith<TandemApiException> { client.signInWithToken(url, "token") }.errorCode)
            account = null
            assertEquals(
                "sign_in_expired",
                assertFailsWith<TandemApiException> { client.signInWithPassword(url, "secret", "Phone") }.errorCode,
            )
            saysMethods = false
            assertEquals(
                "invalid_response",
                assertFailsWith<TandemApiException> { client.signInWithPassword(url, "secret", "Phone") }.errorCode,
            )
            methodsStatus = HttpStatusCode.ServiceUnavailable
            assertFailsWith<TandemApiException> { client.signInWithPassword(url, "secret", "Phone") }
        }

    @Test
    fun anApiKeyIsToldApartWithoutKeepingTheKeyInItsName(): Unit =
        runBlocking {
            account = """"data":{"validated":true,"loginMethod":"api-key"}"""
            val first = client.signInWithToken(url, "${API_KEY_PREFIX}one").principalId
            val second = client.signInWithToken(url, "${API_KEY_PREFIX}two").principalId

            assertTrue(first.startsWith("$shared#key:"))
            assertFalse("${API_KEY_PREFIX}one" in first)
            assertNotEquals(first, second)
            assertEquals(first, client.signInWithToken(url, "${API_KEY_PREFIX}one").principalId)
        }

    @Test
    fun aSignInSavedWithoutThePersonWaitsUntilTheServerSaysWhoItIs(): Unit =
        runBlocking {
            val saved = """{"serverUrl":"$url","token":"t","deviceId":"d","principalId":"$shared","budgetIds":["mine"]}"""
            val restored = client.restoreStoredSession(saved)
            assertFalse(restored.personConfirmed)
            assertFalse(storedSessionIsActive(saved, emptyMap()))

            val person = client.readSignedInPerson(restored)
            assertEquals(restored.copy(principalId = "$shared#u1", personConfirmed = true), person)
            assertFalse("#u1" in checkNotNull(client.exportStoredSession()))

            client.usePerson(person)
            val updated = checkNotNull(client.exportStoredSession())
            assertEquals(person, client.restoreStoredSession(updated))
            val active = mapOf(AppPreferencesStore.ACTIVE_SERVER_KEY to checkNotNull(storedSessionServer(updated)))
            assertTrue(storedSessionIsActive(updated, active))

            openId = false
            account = """"data":{"validated":true}"""
            client.usePerson(client.readSignedInPerson(restored))
            assertTrue(client.restoreStoredSession(checkNotNull(client.exportStoredSession())).personConfirmed)
        }

    @Test
    fun accessSaysWhatIsTheirsWhatIsSharedAndWhetherAnyoneElseSignsIn(): Unit =
        runBlocking {
            client.signInWithToken(url, "token")

            val access = client.budgetAccess("u1")
            assertEquals(setOf("mine", "both", "theirs", "nobody"), access.listed)
            assertEquals(setOf("mine", "both"), access.granted)
            assertEquals(setOf("both"), access.shared)
            assertFalse(access.onlyPerson)

            users = """[{"id":"u1"}]"""
            assertTrue(client.budgetAccess("u1").onlyPerson)
            assertFalse(client.budgetAccess(null).onlyPerson)
            assertEquals(emptySet(), client.budgetAccess(null).granted)
            for (unreadable in listOf("{}", "not json")) {
                users = unreadable
                assertFalse(client.budgetAccess("u1").onlyPerson)
            }
            users = """[{"id":"u1"}]"""
            usersStatus = HttpStatusCode.Forbidden
            assertFalse(client.budgetAccess("u1").onlyPerson)
        }

    private companion object {
        const val FILES =
            """{"status":"ok","data":[
              {"fileId":"1","groupId":"mine","name":"Mine","usersWithAccess":[{"userId":"u1"},{"userId":"u1"}]},
              {"fileId":"2","groupId":"both","name":"Both","usersWithAccess":[{"userId":"u1"},{"userId":"u2"}]},
              {"fileId":"3","groupId":"theirs","name":"Theirs","usersWithAccess":[{"userId":"u2"}]},
              {"fileId":"4","groupId":"nobody","name":"Nobody"},
              {"fileId":"5","groupId":"gone","deleted":1,"name":"Gone"},
              {"fileId":"6","name":"Local"}]}"""
    }
}
