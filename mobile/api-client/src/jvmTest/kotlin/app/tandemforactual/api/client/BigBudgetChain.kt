package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.utils.io.ByteReadChannel
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/** The first-download chain on a budget file too big for the heap this process is given: `main <zip file>`. */
object BigBudgetChain {
    @JvmStatic
    fun main(args: Array<String>) {
        val zip = args.single()
        val files = TempBudgetFiles()
        val http =
            HttpClient(
                MockEngine { request ->
                    if (request.url.encodedPath == "/sync/get-user-file-info") {
                        respond("""{"status":"ok","data":{"fileId":"file","groupId":"group","name":"Big"}}""")
                    } else {
                        respond(ByteReadChannel(SystemFileSystem.source(Path(zip)).buffered()))
                    }
                },
            )
        val server = ActualServerClient(http, "https://budget.example").apply { token = "session" }
        runBlocking {
            ActualDirectBudget
                .download(
                    server,
                    "file",
                    { 0L },
                    { "id" },
                    expectedGroupId = null,
                    unlock = { error("Not encrypted") },
                    scratchDirectory = files.scratchDirectory,
                ) { path, sealed -> files.installFile("group", path, sealed) }
                .closeNow()
        }
        val installed = files.directory.resolve("group.sqlite")
        val leftovers =
            files.scratch
                .list()
                .orEmpty()
                .size
        println("installed=${installed.length()} leftovers=$leftovers maxHeap=${Runtime.getRuntime().maxMemory()}")
        exitProcess(if (installed.length() > 0 && leftovers == 0) 0 else 1)
    }
}
