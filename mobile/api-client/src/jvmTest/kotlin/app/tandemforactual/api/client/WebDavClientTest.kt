package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class WebDavClientTest {
    private class FakeDav {
        val files = linkedMapOf<String, ByteArray>()
        var folderExists = false
        var rejectSignIn = false
        val seen = mutableListOf<String>()
        val http =
            HttpClient(
                MockEngine { request ->
                    val path = request.url.encodedPath
                    seen += "${request.method.value} $path ${request.headers["Authorization"]} ${request.headers["Depth"]}"
                    if (rejectSignIn) return@MockEngine respond("", HttpStatusCode.Unauthorized)
                    when (request.method.value) {
                        "PROPFIND" -> {
                            if (!folderExists) {
                                respond("", HttpStatusCode.NotFound)
                            } else {
                                val items = files.keys.joinToString("") { "<d:response><d:href>/dav/backups/$it</d:href></d:response>" }
                                respond(
                                    "<d:multistatus><d:response><D:href>/dav/backups/</D:href></d:response>$items</d:multistatus>",
                                    HttpStatusCode.MultiStatus,
                                )
                            }
                        }

                        "MKCOL" -> {
                            respond("", HttpStatusCode.Created).also { folderExists = true }
                        }

                        "PUT" -> {
                            files[path.substringAfterLast('/')] =
                                (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
                            respond("", HttpStatusCode.Created)
                        }

                        "GET" -> {
                            files[path.substringAfterLast('/')]?.let { respond(it, HttpStatusCode.OK) }
                                ?: respond("", HttpStatusCode.NotFound)
                        }

                        "MOVE" -> {
                            val to = request.headers["Destination"].orEmpty().substringAfterLast('/')
                            val moved = files.remove(path.substringAfterLast('/'))
                            if (moved != null) files[to] = moved
                            respond("", if (moved != null) HttpStatusCode.Created else HttpStatusCode.NotFound)
                        }

                        "DELETE" -> {
                            respond(
                                "",
                                if (files.remove(path.substringAfterLast('/')) !=
                                    null
                                ) {
                                    HttpStatusCode.NoContent
                                } else {
                                    HttpStatusCode.NotFound
                                },
                            )
                        }

                        else -> {
                            respond("", HttpStatusCode.MethodNotAllowed)
                        }
                    }
                },
            )
    }

    @Test
    fun createsTheFolderUploadsListsAndDeletes(): Unit =
        runBlocking {
            val dav = FakeDav()
            val client = WebDavClient(dav.http, "https://cloud.example/dav/backups", "sam", "secret")
            client.check()
            client.check()
            client.upload("tandem-backup-home-2026-11-24-0930.zip", byteArrayOf(1, 2, 3))
            client.upload("tandem-backup-home-2026-11-25-0930.zip", byteArrayOf(4))
            assertContentEquals(byteArrayOf(1, 2, 3), dav.files["tandem-backup-home-2026-11-24-0930.zip"])
            assertEquals(listOf("tandem-backup-home-2026-11-24-0930.zip", "tandem-backup-home-2026-11-25-0930.zip"), client.list())
            client.upload("x.zip.partial", byteArrayOf(5))
            client.move("x.zip.partial", "x.zip")
            assertContentEquals(byteArrayOf(5), dav.files["x.zip"])
            assertEquals(listOf("tandem-backup-home-2026-11-24-0930.zip", "tandem-backup-home-2026-11-25-0930.zip", "x.zip"), client.list())
            assertTrue(dav.seen.any { it.startsWith("MOVE /dav/backups/x.zip.partial") })
            assertFailsWith<WebDavException> { client.move("missing.partial", "missing") }
            client.delete("x.zip")
            client.delete("tandem-backup-home-2026-11-24-0930.zip")
            client.delete("missing.zip")
            assertEquals(listOf("tandem-backup-home-2026-11-25-0930.zip"), client.list())
            assertEquals("PROPFIND /dav/backups/ Basic c2FtOnNlY3JldA== 0", dav.seen.first())
            assertEquals("MKCOL /dav/backups/ Basic c2FtOnNlY3JldA== null", dav.seen[1])
        }

    @Test
    fun keepsPlanningSyncFiles(): Unit =
        runBlocking {
            val dav = FakeDav().apply { folderExists = true }
            val folder = WebDavClient(dav.http, "https://cloud.example/dav/backups", "sam", "secret")
            folder.write("tandem-planning-a.key", byteArrayOf(7, 8))
            assertContentEquals(byteArrayOf(7, 8), folder.read("tandem-planning-a.key"))
            assertNull(folder.read("missing"))
            dav.rejectSignIn = true
            assertEquals(WebDavProblem.SIGN_IN_REJECTED, assertFailsWith<WebDavException> { folder.read("tandem-planning-a.key") }.problem)
        }

    @Test
    fun listsOnlyTheFilesInsideTheFolder(): Unit =
        runBlocking {
            val body =
                "<d:multistatus><d:href>https://cloud.example/dav/My%20Backups/</d:href>" +
                    "<d:href>/dav/My%20Backups/My%20Backups</d:href><d:href>/dav/My%20Backups/a%20b.zip</d:href></d:multistatus>"
            val http = HttpClient(MockEngine { respond(body, HttpStatusCode.MultiStatus) })
            val client = WebDavClient(http, "https://cloud.example/dav/My%20Backups", "a", "b")
            assertEquals(listOf("My Backups", "a b.zip"), client.list())
        }

    @Test
    fun explainsWhatWentWrong(): Unit =
        runBlocking {
            val insecure =
                assertFailsWith<WebDavException> {
                    WebDavClient(
                        HttpClient(MockEngine { respond("") }),
                        "http://cloud.example/dav",
                        "a",
                        "b",
                    )
                }
            assertEquals(WebDavProblem.INSECURE_ADDRESS, insecure.problem)
            WebDavClient(HttpClient(MockEngine { respond("") }), "http://192.168.1.20/dav", "a", "b")
            WebDavClient.connect("https://cloud.example/dav", "a", "b")
            val dav = FakeDav().apply { rejectSignIn = true }
            val client = WebDavClient(dav.http, "https://cloud.example/dav/backups/", "sam", "wrong")
            val rejected = assertFailsWith<WebDavException> { client.check() }
            assertEquals(WebDavProblem.SIGN_IN_REJECTED, rejected.problem)
            assertEquals("WebDAV sign_in_rejected failed with HTTP 401", rejected.message)
            assertEquals(401, assertFailsWith<WebDavException> { client.upload("a", byteArrayOf()) }.status)
            assertFailsWith<WebDavException> { client.list() }
            assertFailsWith<WebDavException> { client.delete("a") }
            val offline =
                WebDavClient(HttpClient(MockEngine { throw kotlinx.io.IOException("down") }), "https://cloud.example/dav", "a", "b")
            val unreachable = assertFailsWith<WebDavException> { offline.check() }
            assertEquals(WebDavProblem.UNREACHABLE, unreachable.problem)
            assertEquals("WebDAV unreachable failed", unreachable.message)
            val broken =
                WebDavClient(
                    HttpClient(
                        MockEngine { request ->
                            respond(
                                "",
                                if (request.method.value ==
                                    "PROPFIND"
                                ) {
                                    HttpStatusCode.NotFound
                                } else {
                                    HttpStatusCode.Forbidden
                                },
                            )
                        },
                    ),
                    "https://cloud.example/dav",
                    "a",
                    "b",
                )
            assertEquals(WebDavProblem.CREATE_FOLDER, assertFailsWith<WebDavException> { broken.check() }.problem)
            val locked =
                WebDavClient(HttpClient(MockEngine { respond("", HttpStatusCode.Forbidden) }), "https://cloud.example/dav", "a", "b")
            assertEquals(WebDavProblem.OPEN_FOLDER, assertFailsWith<WebDavException> { locked.check() }.problem)
        }
}
