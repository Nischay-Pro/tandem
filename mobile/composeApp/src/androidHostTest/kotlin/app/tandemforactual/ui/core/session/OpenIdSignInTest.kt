package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.OPEN_ID_RETURN
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_openid_no_owner
import app.tandemforactual.ui.generated.resources.session_openid_provider_failed
import app.tandemforactual.ui.generated.resources.session_sign_in_expired
import app.tandemforactual.ui.generated.resources.session_sign_in_not_finished
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenIdSignInTest {
    @Test
    fun theAnswerToASignInThatWasStoppedIsRefused() =
        runBlocking {
            val session = SavedServerRig().session
            session.beginAddingServer()
            assertNotNull(session.startActualOpenIdSignIn(SECOND_SERVER, "Phone"))
            val callback = answerTo(session)

            session.stopActualOpenIdSignIn(Res.string.session_sign_in_not_finished)
            assertEquals(uiText(Res.string.session_sign_in_not_finished), session.signInError)

            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(SECOND_SERVER, callback.code, callback.state))
            assertEquals(uiText(Res.string.session_sign_in_expired), session.signInError)
        }

    @Test
    fun anAnswerThisDeviceDidntAskForLeavesTheWaitingSignInAlone() =
        runBlocking {
            val session = SavedServerRig().session
            session.beginAddingServer()
            assertNotNull(session.startActualOpenIdSignIn(SECOND_SERVER, "Phone"))
            val callback = answerTo(session)

            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(FIRST_SERVER, "someone-elses", "X".repeat(43)))
            assertEquals(FIRST_SERVER, session.apiClient.currentServerUrl)

            assertEquals(OpenIdReturn.ADDED_SERVER, session.completeOpenIdReturn(FIRST_SERVER, callback.code, callback.state))
            assertEquals(OpenIdReturn.FAILED, session.completeOpenIdReturn(FIRST_SERVER, callback.code, callback.state))
        }

    @Test
    fun aServerThatCantStartOpenIdSaysWhatToDo() =
        runBlocking {
            assertEquals(uiText(Res.string.session_openid_no_owner), failureFor("invalid-password"))
            assertEquals(uiText(Res.string.session_openid_provider_failed), failureFor("openid-setup-failed"))
        }

    private fun answerTo(session: TandemMobileSession): ActualOpenIdReturn {
        val state = session.openIdLoginProofState.saveTransientSnapshot()[2]
        return assertNotNull(actualOpenIdReturn("$OPEN_ID_RETURN/$state/openid-cb?token=new-token"))
    }

    private suspend fun failureFor(reason: String): UiText? {
        val http = HttpClient(MockEngine { respond("""{"status":"error","reason":"$reason"}""", HttpStatusCode.BadRequest) })
        val session = TandemMobileSession(TandemApiClient(http = http), null, { 1_000L })
        assertNull(session.startActualOpenIdSignIn(FIRST_SERVER, "Phone"))
        return session.signInError
    }
}
