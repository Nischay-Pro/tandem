package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class ServerVersionsTest {
    private fun server(
        info: String,
        capabilities: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = HttpClient(
        MockEngine { request ->
            when (request.url.encodedPath) {
                "/actual/info" -> respond(info, status)
                else -> respond(capabilities, status)
            }
        },
    )

    @Test
    fun readsBothVersionsFromTheServer(): Unit =
        runBlocking {
            assertEquals(
                ServerVersions("26.11.0", "2026.12.4", "2026-12-06"),
                fetchServerVersions(
                    server("""{"build":{"version":"26.11.0"}}""", """{"apiVersion":1,"version":"2026.12.4","buildDate":"2026-12-06"}"""),
                    "https://budget.example/actual/",
                ),
            )
        }

    @Test
    fun anAnswerWithoutAVersionMeansNoGateway(): Unit =
        runBlocking {
            val absent = ServerVersions(null, null, gatewayAbsent = true)
            assertEquals(absent, fetchServerVersions(server("""{"build":{}}""", """{"apiVersion":1}"""), "https://b/actual"))
            assertEquals(
                absent,
                fetchServerVersions(server("""{"build":"x"}""", """{"version":4,"buildDate":null}"""), "https://b/actual"),
            )
            assertEquals(absent, fetchServerVersions(server("not json", "[]"), "https://b/actual"))
            assertEquals(absent, fetchServerVersions(server("{}", "<html></html>"), "https://b/actual"))
            assertEquals(absent, fetchServerVersions(server("{}", "{}", HttpStatusCode.NotFound), "https://b/actual"))
        }

    @Test
    fun aFailedAnswerLeavesTheGatewayUnknown(): Unit =
        runBlocking {
            val unknown = ServerVersions(null, null)
            for (status in listOf(HttpStatusCode.BadGateway, HttpStatusCode.TooManyRequests, HttpStatusCode.ServiceUnavailable)) {
                assertEquals(unknown, fetchServerVersions(server("{}", "{}", status), "https://b/actual"), status.toString())
            }
            assertEquals(
                unknown,
                fetchServerVersions(HttpClient(MockEngine { throw kotlinx.io.IOException("offline") }), "https://b/actual"),
            )
        }

    @Test
    fun cancellationIsNotSwallowed(): Unit =
        runBlocking {
            assertFailsWith<CancellationException> {
                fetchServerVersions(HttpClient(MockEngine { throw CancellationException("stop") }), "https://b")
            }
        }

    @Test
    fun theClientAsksOnlyTheSignedInServer(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())
            assertNull(client.readServerVersions())
            client.signInWithPassword("https://budget.example", "test", "Phone")
            assertEquals(ServerVersions("26.11.0", null, gatewayAbsent = true), client.readServerVersions())
            server.extension = true
            assertEquals(ServerVersions("26.11.0", "2026.12.4", "2026-12-06"), client.readServerVersions())
        }

    @Test
    fun updatingActualSwitchesTheTemplateRulesWithoutSigningInAgain(): Unit =
        runBlocking {
            val (oldest, newest) = ActualRelease.entries.first() to ActualRelease.newest
            val server = FakeActualServer().apply { actualVersion = oldest.firstVersion }
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles())
            client.signInWithPassword("https://budget.example", "test", "Phone")
            assertEquals(newest, client.requireServer().knownRelease)
            assertEquals(oldest, client.requireServer().actualRelease())
            assertEquals(oldest, client.requireServer().knownRelease)
            server.actualVersion = newest.firstVersion
            assertEquals(oldest, client.requireServer().actualRelease())
            client.readServerVersions()
            assertEquals(newest, client.requireServer().actualRelease())
        }
}
