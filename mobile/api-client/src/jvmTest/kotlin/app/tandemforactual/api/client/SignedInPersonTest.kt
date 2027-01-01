package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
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

    private val savedBefore = """{"serverUrl":"$url","token":"t","deviceId":"d","principalId":"$shared","budgetIds":["mine"]}"""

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
    fun aSignInSavedWithoutThePersonIsNamedOnlyIfItIsStillTheOneInUse(): Unit =
        runBlocking {
            val restored = client.restoreStoredSession(savedBefore)
            assertFalse(restored.personConfirmed)

            val person = client.readSignedInPerson(restored)
            assertEquals(restored.copy(principalId = "$shared#u1", personConfirmed = true), person)
            assertFalse("#u1" in checkNotNull(client.exportStoredSession()))

            assertTrue(client.usePerson(restored, person))
            assertTrue(client.isSignedInAs(person))
            assertEquals(person, client.restoreStoredSession(checkNotNull(client.exportStoredSession())))

            assertFalse(client.usePerson(restored, person.copy(deviceId = "late")))
            assertTrue(client.isSignedInAs(person))
        }

    @Test
    fun anExpiredSignInCanStillAskWhetherPeopleAreKeptApart(): Unit =
        runBlocking {
            assertEquals("sign_in_required", assertFailsWith<TandemApiException> { client.keepsPeopleApart() }.errorCode)
            client.restoreStoredSession(savedBefore)
            account = null

            assertTrue(client.keepsPeopleApart())
            openId = false
            assertFalse(client.keepsPeopleApart())
        }

    @Test
    fun backgroundWorkGoesOnAfterAnUpdateUnlessTheServerNamesAPerson(): Unit =
        runBlocking {
            assertNull(client.restoreBackgroundSession(savedBefore))

            openId = false
            account = null
            assertEquals(listOf("mine"), client.restoreBackgroundSession(savedBefore)?.budgetIds)

            methodsStatus = HttpStatusCode.ServiceUnavailable
            val named = savedBefore.replace("\"$shared\"", "\"$shared#u1\"")
            assertEquals("$shared#u1", client.restoreBackgroundSession(named)?.principalId)
        }

    @Test
    fun backgroundWorkFindsABudgetTheServerGotAfterTheSignIn(): Unit =
        runBlocking {
            assertNull(client.backgroundBudget(savedBefore, "both"))

            openId = false
            account = null
            assertEquals("Both", client.backgroundBudget(savedBefore, "both")?.name)
            assertNull(client.backgroundBudget(savedBefore, "gone"))
            assertNull(client.backgroundBudget(savedBefore, "never"))
        }

    @Test
    fun accessSaysWhatIsTheirsWhatIsSharedAndWhatNobodyOwns(): Unit =
        runBlocking {
            client.signInWithToken(url, "token")

            val access = client.budgetAccess("u1")
            assertEquals(setOf("mine", "both", "theirs", "old", "left", "nobody"), access.listed)
            assertEquals(setOf("mine", "both", "old"), access.granted)
            assertEquals(setOf("both"), access.shared)
            assertEquals(setOf("old", "left", "nobody"), access.unowned)
            assertEquals(setOf("u1", "u2"), access.people)

            val passwordAccount = client.budgetAccess("u0")
            assertEquals(setOf("old"), passwordAccount.granted)
            assertFalse("old" in passwordAccount.unowned)
            assertNull(client.budgetAccess(null).people)
            assertEquals(emptySet(), client.budgetAccess(null).granted)
        }

    @Test
    fun anUnreadableUserDirectoryStillLeavesOutThePasswordAccount(): Unit =
        runBlocking {
            client.signInWithToken(url, "token")
            for (unreadable in listOf("{}", "not json")) {
                users = unreadable
                assertNull(client.budgetAccess("u1").people)
            }
            usersStatus = HttpStatusCode.Forbidden

            val access = client.budgetAccess("u1")

            assertNull(access.people)
            assertEquals(setOf("old", "nobody"), access.unowned)
        }

    private companion object {
        const val FILES =
            """{"status":"ok","data":[
              {"fileId":"1","groupId":"mine","name":"Mine","usersWithAccess":[
                {"userId":"u1","userName":"ana","owner":true},{"userId":"u1","userName":"ana","owner":true}]},
              {"fileId":"2","groupId":"both","name":"Both","usersWithAccess":[
                {"userId":"u1","userName":"ana"},{"userId":"u2","userName":"ben","owner":true}]},
              {"fileId":"3","groupId":"theirs","name":"Theirs","usersWithAccess":[{"userId":"u2","userName":"ben","owner":true}]},
              {"fileId":"4","groupId":"old","name":"From before OpenID","usersWithAccess":[
                {"userId":"u0","userName":"","owner":true},{"userId":"u1","userName":"ana"}]},
              {"fileId":"5","groupId":"left","name":"Someone who left","usersWithAccess":[{"userId":"u9","userName":"cal","owner":true}]},
              {"fileId":"6","groupId":"nobody","name":"Nobody"},
              {"fileId":"7","groupId":"gone","deleted":1,"name":"Gone"},
              {"fileId":"8","name":"Local"}]}"""
    }
}
