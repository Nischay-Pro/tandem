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
            assertTrue(dav.seen.any { it.startsWith("PUT /dav/backups/tandem-planning-a.key.") && ".partial" in it })
            assertTrue(dav.seen.any { it.startsWith("MOVE /dav/backups/tandem-planning-a.key.") && ".partial" in it })
            assertNull(folder.read("missing"))
            dav.rejectSignIn = true
            assertEquals(WebDavProblem.SIGN_IN_REJECTED, assertFailsWith<WebDavException> { folder.read("tandem-planning-a.key") }.problem)
        }

    @Test
    fun fallsBackToDirectPutWhenMoveIsRejected(): Unit =
        runBlocking {
            val files = linkedMapOf<String, ByteArray>()
            val methods = mutableListOf<String>()
            val http =
                HttpClient(
                    MockEngine { request ->
                        val name = request.url.encodedPath.substringAfterLast('/')
                        methods += "${request.method.value} $name"
                        when (request.method.value) {
                            "PUT" -> {
                                files[name] = (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
                                respond("", HttpStatusCode.Created)
                            }

                            "MOVE" -> {
                                respond("", HttpStatusCode.MethodNotAllowed)
                            }

                            "DELETE" -> {
                                files.remove(name)
                                respond("", HttpStatusCode.NoContent)
                            }

                            else -> {
                                respond("", HttpStatusCode.MethodNotAllowed)
                            }
                        }
                    },
                )
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "sam", "secret")
            client.write("tandem-planning-a.batch", byteArrayOf(9, 10))
            assertContentEquals(byteArrayOf(9, 10), files["tandem-planning-a.batch"])
            assertEquals(setOf("tandem-planning-a.batch"), files.keys)
            assertTrue(methods.any { it.startsWith("PUT tandem-planning-a.batch.") && it.endsWith(".partial") })
            assertTrue(methods.any { it.startsWith("MOVE tandem-planning-a.batch.") && it.endsWith(".partial") })
            assertTrue(methods.any { it == "PUT tandem-planning-a.batch" })
        }

    @Test
    fun failedAtomicWriteCleansUpThePartialFile(): Unit =
        runBlocking {
            val files = linkedMapOf<String, ByteArray>()
            val http =
                HttpClient(
                    MockEngine { request ->
                        when (request.method.value) {
                            "PUT" -> {
                                files[request.url.encodedPath.substringAfterLast('/')] = byteArrayOf(1)
                                respond("", HttpStatusCode.Created)
                            }

                            "MOVE" -> {
                                respond("", HttpStatusCode.InternalServerError)
                            }

                            "DELETE" -> {
                                files.remove(request.url.encodedPath.substringAfterLast('/'))
                                respond("", HttpStatusCode.NoContent)
                            }

                            else -> {
                                respond("", HttpStatusCode.MethodNotAllowed)
                            }
                        }
                    },
                )
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "sam", "secret")
            assertFailsWith<WebDavException> { client.write("tandem-planning-a.batch", byteArrayOf(1, 2)) }
            assertTrue(files.isEmpty())
        }

    @Test
    fun rejectsPlainOkResponsesForPropfind(): Unit =
        runBlocking {
            val http = HttpClient(MockEngine { respond("<html>login</html>", HttpStatusCode.OK) })
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "sam", "secret")
            assertEquals(WebDavProblem.OPEN_FOLDER, assertFailsWith<WebDavException> { client.check() }.problem)
            assertEquals(WebDavProblem.LIST_FOLDER, assertFailsWith<WebDavException> { client.list() }.problem)
        }

    @Test
    fun doesNotFallBackToDirectPutOn502(): Unit =
        runBlocking {
            val methods = mutableListOf<String>()
            val http =
                HttpClient(
                    MockEngine { request ->
                        val name = request.url.encodedPath.substringAfterLast('/')
                        methods += "${request.method.value} $name"
                        when (request.method.value) {
                            "PUT" -> respond("", HttpStatusCode.Created)
                            "MOVE" -> respond("", HttpStatusCode.BadGateway)
                            "DELETE" -> respond("", HttpStatusCode.NoContent)
                            else -> respond("", HttpStatusCode.MethodNotAllowed)
                        }
                    },
                )
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "sam", "secret")
            val error = assertFailsWith<WebDavException> { client.write("tandem-planning-a.key", byteArrayOf(1, 2)) }
            assertEquals(502, error.status)
            assertTrue(methods.none { it == "PUT tandem-planning-a.key" })
        }

    @Test
    fun checksRejectsNonCreatedMkcolAndAcceptsConcurrent405(): Unit =
        runBlocking {
            val bad =
                WebDavClient(
                    HttpClient(
                        MockEngine { request ->
                            if (request.method.value == "PROPFIND") {
                                respond("", HttpStatusCode.NotFound)
                            } else {
                                respond("ok", HttpStatusCode.OK)
                            }
                        },
                    ),
                    "https://cloud.example/dav/backups",
                    "sam",
                    "secret",
                )
            assertEquals(WebDavProblem.CREATE_FOLDER, assertFailsWith<WebDavException> { bad.check() }.problem)

            var propfindCount = 0
            val raced =
                WebDavClient(
                    HttpClient(
                        MockEngine { request ->
                            when (request.method.value) {
                                "PROPFIND" -> {
                                    propfindCount++
                                    respond("", if (propfindCount == 1) HttpStatusCode.NotFound else HttpStatusCode.MultiStatus)
                                }

                                "MKCOL" -> {
                                    respond("", HttpStatusCode.MethodNotAllowed)
                                }

                                else -> {
                                    respond("", HttpStatusCode.MethodNotAllowed)
                                }
                            }
                        },
                    ),
                    "https://cloud.example/dav/backups",
                    "sam",
                    "secret",
                )
            raced.check()
            assertEquals(2, propfindCount)

            val readOnly =
                WebDavClient(
                    HttpClient(
                        MockEngine { request ->
                            when (request.method.value) {
                                "PROPFIND" -> respond("", HttpStatusCode.NotFound)
                                "MKCOL" -> respond("", HttpStatusCode.MethodNotAllowed)
                                else -> respond("", HttpStatusCode.MethodNotAllowed)
                            }
                        },
                    ),
                    "https://cloud.example/dav/backups",
                    "sam",
                    "secret",
                )
            assertEquals(405, assertFailsWith<WebDavException> { readOnly.check() }.status)
        }

    @Test
    fun cleansUpPartialOnServerUploadErrorAndSkipsCleanupOn401(): Unit =
        runBlocking {
            val methods = mutableListOf<String>()
            var failStatus = HttpStatusCode.InternalServerError
            val http =
                HttpClient(
                    MockEngine { request ->
                        methods += request.method.value
                        if (request.method.value == "PUT") respond("", failStatus) else respond("", HttpStatusCode.InternalServerError)
                    },
                )
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "sam", "secret")
            assertFailsWith<WebDavException> { client.write("a.batch", byteArrayOf(1)) }
            assertEquals(listOf("PUT", "DELETE"), methods)

            methods.clear()
            failStatus = HttpStatusCode.Unauthorized
            assertFailsWith<WebDavException> { client.write("a.batch", byteArrayOf(1)) }
            assertEquals(listOf("PUT"), methods)
        }

    @Test
    fun listsOnlyTheFilesInsideTheFolder(): Unit =
        runBlocking {
            val body =
                "<d:multistatus><d:href>https://cloud.example/dav/My%20Backups/</d:href>" +
                    "<d:href>https://other.example/dav/My%20Backups/evil.zip</d:href>" +
                    "<d:href>//other.example/dav/My%20Backups/proto.zip</d:href>" +
                    "<d:href>/dav/My%20Backups/My%20Backups</d:href>" +
                    "<d_1:href xmlns:d_1=\"DAV:\">/dav/My%20Backups/a%20b&amp;c.zip</d_1:href>" +
                    "<d:href>/dav/My%20Backups/slash%2Fname.zip</d:href>" +
                    "<d:href>././rel.zip</d:href>" +
                    "<d:href>/dav/My%20Backups/sub/nested.zip</d:href></d:multistatus>"
            val http = HttpClient(MockEngine { respond(body, HttpStatusCode.MultiStatus) })
            val client = WebDavClient(http, "https://cloud.example/dav/My%20Backups", "a", "b")
            assertEquals(listOf("My Backups", "a b&c.zip", "slash/name.zip", "rel.zip"), client.list())
        }

    @Test
    fun unescapesXmlEntitiesInSinglePassWithoutCrashing(): Unit =
        runBlocking {
            val body =
                "<d:multistatus>" +
                    "<d:href>/dav/backups/&#38;lt;literal&#38;gt;.zip</d:href>" +
                    "<d:href>/dav/backups/a&lt;b&gt;&quot;c&quot;&apos;d&apos;.zip</d:href>" +
                    "<d:href>/dav/backups/&#x1F4C1;.zip</d:href>" +
                    "<d:href>/dav/backups/&#xD800;.zip</d:href>" +
                    // Oversized numeric entity is kept verbatim without throwing; the unencoded '#' starts a URL fragment.
                    "<d:href>/dav/backups/&#999999999999;.zip</d:href>" +
                    "</d:multistatus>"
            val http = HttpClient(MockEngine { respond(body, HttpStatusCode.MultiStatus) })
            val client = WebDavClient(http, "https://cloud.example/dav/backups", "a", "b")
            assertEquals(listOf("&lt;literal&gt;.zip", "a<b>\"c\"'d'.zip", "\uD83D\uDCC1.zip", "&"), client.list())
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
