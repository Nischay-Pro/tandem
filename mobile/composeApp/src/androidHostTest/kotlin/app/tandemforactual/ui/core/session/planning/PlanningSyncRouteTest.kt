package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.data.planning.FolderPlanningTransport
import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.ui.URL
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.newPlanningTestDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every path that syncs planning details builds its transport from the device's saved choice, through one route. */
@RunWith(RobolectricTestRunner::class)
class PlanningSyncRouteTest {
    private class EmptyFolder : PlanningFolder {
        override suspend fun list() = emptyList<String>()

        override suspend fun read(name: String): ByteArray? = null

        override suspend fun write(
            name: String,
            bytes: ByteArray,
        ) = Unit

        override suspend fun delete(name: String) = Unit
    }

    private val database = newPlanningTestDatabase()
    private val connected = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val exchanged = mutableListOf<PlanningTransport>()
    private val route =
        PlanningSyncRoute(TandemApiClient(), { database }, { ByteArray(32) }) { url, user, password ->
            connected += "$url|$user|$password"
            WebDavClient(HttpClient(MockEngine { respond("", HttpStatusCode.MultiStatus) }), url, user, password)
        }

    @AfterTest
    fun close() = database.close()

    private fun choose(preferences: Map<String, String>) {
        route.access =
            planningSyncAccess(preferences, { "secret" }) { location ->
                opened += location
                EmptyFolder()
            }
    }

    private fun run() = runBlocking { route.run("budget-1") { exchanged += it } }

    @Test
    fun nothingSyncsBeforeTheChoiceIsKnownOrWhenItIsOff() {
        assertFalse(run())
        choose(mapOf(PlanningSyncBackend.KEY to "OFF", AutomaticBackupSettings.WEBDAV_URL to URL))
        assertFalse(run())

        assertTrue(connected.isEmpty() && opened.isEmpty() && exchanged.isEmpty())
    }

    @Test
    fun theSavedWebDavFolderAndPasswordAreUsed() {
        choose(
            mapOf(
                PlanningSyncBackend.KEY to "WEBDAV",
                AutomaticBackupSettings.WEBDAV_URL to URL,
                AutomaticBackupSettings.WEBDAV_USER to "sam",
            ),
        )

        assertTrue(run())
        assertEquals(listOf("$URL|sam|secret"), connected)
        assertTrue(exchanged.single() is FolderPlanningTransport)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun theSavedDeviceFolderIsUsed() {
        choose(mapOf(PlanningSyncBackend.KEY to "FOLDER", PlanningSyncBackend.FOLDER_KEY to "content://tree/Tandem"))

        assertTrue(run())
        assertEquals(listOf("content://tree/Tandem"), opened)
        assertTrue(exchanged.single() is FolderPlanningTransport)
        assertTrue(connected.isEmpty())
    }

    @Test
    fun withoutASavedChoiceTheExtensionServiceIsTheDefault() {
        assertEquals(PlanningSyncBackend.GATEWAY, planningSyncAccess(emptyMap(), { null }, null).backend)
    }

    @Test
    fun forbiddenWebDavResponseIsReportedAsRejected() {
        assertEquals(
            PlanningSyncStatus.FOLDER_ACCESS_LOST,
            folderFailureStatus(WebDavException(403, WebDavProblem.OPEN_FOLDER)),
        )
        assertEquals(
            PlanningSyncStatus.FOLDER_ACCESS_LOST,
            folderFailureStatus(WebDavException(403, WebDavProblem.UPLOAD)),
        )
        assertEquals(
            PlanningSyncStatus.FOLDER_MISSING,
            folderFailureStatus(WebDavException(404, WebDavProblem.LIST_FOLDER)),
        )
        assertEquals(
            PlanningSyncStatus.WAITING,
            folderFailureStatus(WebDavException(null, WebDavProblem.INSECURE_ADDRESS)),
        )
        assertEquals(
            PlanningSyncStatus.FOLDER_REJECTED,
            folderFailureStatus(WebDavException(401, WebDavProblem.SIGN_IN_REJECTED)),
        )
        assertEquals(
            PlanningSyncStatus.WAITING,
            folderFailureStatus(WebDavException(500, WebDavProblem.UPLOAD)),
        )
        assertEquals(
            PlanningSyncStatus.FOLDER_FULL,
            folderFailureStatus(WebDavException(507, WebDavProblem.UPLOAD)),
        )
    }
}
