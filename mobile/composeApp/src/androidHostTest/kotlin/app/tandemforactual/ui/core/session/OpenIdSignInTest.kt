package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.OPEN_ID_PROOF_TTL_MILLIS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.listeningSockets
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_openid_no_owner
import app.tandemforactual.ui.generated.resources.session_openid_provider_failed
import app.tandemforactual.ui.generated.resources.session_openid_return_refused
import app.tandemforactual.ui.generated.resources.session_sign_in_expired
import app.tandemforactual.ui.generated.resources.session_sign_in_not_finished
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenIdSignInTest {
    private val session = SavedServerRig().session

    @AfterTest
    fun stopWaiting() = OpenIdReturns.stop()

    @Test
    fun theBrowserBringsTheAnswerOnceAndIsSentOnWithoutTheToken() =
        runBlocking {
            val returnUrl = assertNotNull(OpenIdReturns.listen(STATE))
            val listeners = listenersOf(returnUrl)
            assertTrue(Regex("http://localhost:\\d+/$STATE").matches(returnUrl))

            val sentOn = visit("$returnUrl/openid-cb?token=$TOKEN")

            assertEquals(HttpURLConnection.HTTP_MOVED_TEMP to "app.tandemforactual://signin/complete", sentOn)
            val answer = withTimeout(WAIT_MILLIS) { OpenIdReturns.answer.filterNotNull().first() }
            assertEquals(TOKEN to STATE, answer.token to answer.state)
            withTimeout(WAIT_MILLIS) { OpenIdReturns.awaitIdle() }
            assertStopped(returnUrl, listeners)
            OpenIdReturns.take(answer)
            assertNull(OpenIdReturns.answer.value)
        }

    @Test
    fun anythingButTheExactAnswerIsTurnedAwayAndTheWaitGoesOn() =
        runBlocking {
            val returnUrl = assertNotNull(OpenIdReturns.listen(STATE))
            val port = URI(returnUrl).port

            listOf("/", "/$STATE", "/${"X".repeat(STATE.length)}/openid-cb?token=$TOKEN", "/$STATE/openid-cb?token=x").forEach {
                assertEquals(HttpURLConnection.HTTP_NOT_FOUND to null, visit("http://localhost:$port$it"), it)
            }

            assertNull(OpenIdReturns.answer.value)
            assertTrue(OpenIdReturns.knows(STATE))
        }

    @Test
    fun readsOnlyTheRequestActualSendsTheBrowserToMake() {
        fun request(
            line: String,
            host: String = "localhost:49152",
        ) = openIdToken(listOf(line, "Accept: */*", "Host: $host", "", "").joinToString("\r\n"), 49152, STATE)
        val path = "/$STATE/openid-cb?token=$TOKEN"

        assertEquals(TOKEN, request("GET $path HTTP/1.1"))
        assertNull(request("POST $path HTTP/1.1"))
        assertNull(request("GET $path&token=$TOKEN HTTP/1.1"))
        assertNull(request("GET http://localhost:49152$path HTTP/1.1"))
        assertNull(request("GET $path HTTP/1.1", host = "localhost:49153"))
        assertNull(request("GET $path HTTP/1.1", host = "evil.example:49152"))
        assertNull(openIdToken("GET $path HTTP/1.1\r\n\r\n", 49152, STATE))
    }

    @Test
    fun aNewSignInClosesTheAddressOfTheOneBefore() =
        runBlocking {
            val first = assertNotNull(OpenIdReturns.listen(STATE))
            val listeners = listenersOf(first)

            val second = assertNotNull(OpenIdReturns.listen("Z".repeat(STATE.length)))

            assertStopped(first, listeners)
            assertEquals(HttpURLConnection.HTTP_MOVED_TEMP, visit("$second/openid-cb?token=$TOKEN").first)
        }

    @Test
    fun stoppingClosesThePortAtOnce() {
        repeat(TRIES) {
            val returnUrl = runBlocking { assertNotNull(OpenIdReturns.listen(STATE)) }
            val listeners = listenersOf(returnUrl)

            OpenIdReturns.stop()

            assertStopped(returnUrl, listeners)
        }
    }

    @Test
    fun onlyTheFirstOfTwoOpenConnectionsGetsTheAnswer() {
        val port = runBlocking { URI(assertNotNull(OpenIdReturns.listen(STATE))).port }
        val connections = List(2) { Socket("127.0.0.1", port).apply { soTimeout = WAIT_MILLIS.toInt() } }
        Thread.sleep(ACCEPT_MILLIS)
        val request = listOf("GET /$STATE/openid-cb?token=$TOKEN HTTP/1.1", "Host: localhost:$port", "", "").joinToString("\r\n")

        val statuses =
            connections.map { connection ->
                connection.use {
                    it.getOutputStream().write(request.encodeToByteArray())
                    it.getInputStream().bufferedReader().readLine()
                }
            }

        assertEquals(listOf("HTTP/1.1 302 Found", "HTTP/1.1 404 Not Found"), statuses)
    }

    @Test
    fun theAnswerToASignInThatWasStoppedIsRefused() =
        runBlocking {
            session.beginAddingServer()
            assertNotNull(session.startActualOpenIdSignIn(SECOND_SERVER, "Phone"))
            val state = assertNotNull(session.openIdLoginProofState.waitingState)

            session.stopActualOpenIdSignIn(Res.string.session_sign_in_not_finished)

            assertEquals(uiText(Res.string.session_sign_in_not_finished), session.signInError)
            assertFalse(OpenIdReturns.knows(state))
            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(SECOND_SERVER, TOKEN, state))
            assertEquals(uiText(Res.string.session_sign_in_expired), session.signInError)
        }

    @Test
    fun aPageLeftWithoutAnAnswerEndsLikeAClosedOneAndOnlyALateAnswerIsExpired() =
        runBlocking {
            var now = 1_000L
            val rig = SavedServerRig(proof = OpenIdLoginProofState { now })
            assertNotNull(rig.session.startActualOpenIdSignIn(FIRST_SERVER, "Phone"))
            val state = assertNotNull(rig.session.openIdLoginProofState.waitingState)

            rig.session.endUnansweredOpenIdSignIn()
            assertNull(rig.session.signInError)

            now += OPEN_ID_PROOF_TTL_MILLIS
            rig.session.endUnansweredOpenIdSignIn()
            assertEquals(uiText(Res.string.session_sign_in_not_finished), rig.session.signInError)

            assertEquals(OpenIdReturn.FAILED, rig.session.completeOpenIdReturn(FIRST_SERVER, TOKEN, state))
            assertEquals(uiText(Res.string.session_sign_in_expired), rig.session.signInError)
        }

    @Test
    fun anAnswerThisDeviceDidntAskForLeavesTheWaitingSignInAlone() =
        runBlocking {
            session.beginAddingServer()
            assertNotNull(session.startActualOpenIdSignIn(SECOND_SERVER, "Phone"))
            val state = assertNotNull(session.openIdLoginProofState.waitingState)

            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(FIRST_SERVER, "someone-elses", "X".repeat(43)))
            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)

            assertEquals(OpenIdReturn.ADDED_SERVER, session.completeOpenIdReturn(FIRST_SERVER, "new-token", state))
            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(FIRST_SERVER, "new-token", state))
        }

    @Test
    fun closingThePageEndsTheSignInUnlessItsAnswerCame() =
        runBlocking {
            assertNotNull(session.startActualOpenIdSignIn(FIRST_SERVER, "Phone"))
            val state = assertNotNull(session.openIdLoginProofState.waitingState)
            assertFalse(OpenIdReturns.answersWithin(state, 1))

            session.openIdPageClosed()
            withTimeout(WAIT_MILLIS) { OpenIdReturns.awaitIdle() }
            assertNull(session.openIdLoginProofState.waitingState)

            val returnUrl = assertNotNull(OpenIdReturns.listen(STATE))
            visit("$returnUrl/openid-cb?token=$TOKEN")
            assertTrue(OpenIdReturns.answersWithin(STATE, WAIT_MILLIS))
        }

    @Test
    fun aSignInTheSystemCutShortIsNoticedAfterTheRestart() =
        runBlocking {
            assertFalse(session.lostOpenIdSignIn())
            assertNotNull(session.startActualOpenIdSignIn(FIRST_SERVER, "Phone"))
            assertFalse(session.lostOpenIdSignIn())

            OpenIdReturns.stop()

            assertTrue(session.lostOpenIdSignIn())
        }

    @Test
    fun aServerThatCantStartOpenIdSaysWhatToDo() =
        runBlocking {
            assertEquals(uiText(Res.string.session_openid_no_owner), failureFor("invalid-password"))
            assertEquals(uiText(Res.string.session_openid_provider_failed), failureFor("openid-setup-failed"))
            assertEquals(uiText(Res.string.session_openid_provider_failed), failureFor("openid-provider-unreachable"))
            assertEquals(uiText(Res.string.session_openid_return_refused), failureFor("invalid-return-url"))
            assertEquals(uiText(Res.string.session_openid_return_refused), failureFor("Invalid redirect URL"))
        }

    private suspend fun failureFor(reason: String): UiText? {
        val http = HttpClient(MockEngine { respond("""{"status":"error","reason":"$reason"}""", HttpStatusCode.BadRequest) })
        val refused = TandemMobileSession(TandemApiClient(http = http), null, { 1_000L })
        assertNull(refused.startActualOpenIdSignIn(FIRST_SERVER, "Phone"))
        withTimeout(WAIT_MILLIS) { OpenIdReturns.awaitIdle() }
        return refused.signInError
    }

    private fun listenersOf(returnUrl: String): Set<String> =
        listeningSockets(URI(returnUrl).port).also { assertTrue(it.isNotEmpty(), "Nothing listens at $returnUrl") }

    private fun assertStopped(
        returnUrl: String,
        listeners: Set<String>,
    ) = assertEquals(emptySet(), listeningSockets(URI(returnUrl).port) intersect listeners)

    /** Asks as a browser would, without following where it is sent. */
    private fun visit(url: String): Pair<Int, String?> {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        return try {
            connection.responseCode to connection.getHeaderField("Location")
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        val STATE = "S".repeat(43)
        const val TOKEN = "4f0c6a1e-2b1d-4c51-9d4e-1a2b3c4d5e6f"
        const val WAIT_MILLIS = 10_000L

        /** A port that closes late does so only by chance, so one try proves little. */
        const val TRIES = 100

        /** Long enough for the listener to take the connections already made. */
        const val ACCEPT_MILLIS = 600L
    }
}
