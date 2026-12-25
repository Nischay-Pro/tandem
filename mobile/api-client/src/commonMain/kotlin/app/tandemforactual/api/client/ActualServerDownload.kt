package app.tandemforactual.api.client

import app.tandemforactual.data.actual.BrokenDownloadException
import app.tandemforactual.data.actual.NotEnoughMemoryException
import app.tandemforactual.data.actual.ZipArchive
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/** Streams the budget file to the file at [path], holding a buffer of it at a time and refusing more than [limit] bytes. */
suspend fun ActualServerClient.download(
    fileId: String,
    path: String,
    limit: Long = ZipArchive.MAX_FILE_UNPACKED_BYTES,
) {
    http
        .prepareGet("$base/sync/download-user-file") {
            auth()
            header("x-actual-file-id", fileId)
        }.execute { response ->
            if (!response.status.isSuccess()) throw failure(response)
            response.saveTo(path, limit, "budget-too-large")
        }
}

/** Writes the body to the file at [path] a chunk at a time, failing with [overLimit] once it passes [limit] bytes. */
internal suspend fun HttpResponse.saveTo(
    path: String,
    limit: Long,
    overLimit: String,
) {
    val sink = storage { SystemFileSystem.sink(Path(path)).buffered() }
    sink.use {
        val channel = bodyAsChannel()
        val chunk = ByteArray(DOWNLOAD_CHUNK_BYTES)
        var received = 0L
        while (true) {
            val read = channel.readAvailable(chunk, 0, chunk.size)
            if (read < 0) break
            received += read
            if (received > limit) throw ActualServerException(overLimit)
            storage { sink.write(chunk, 0, read) }
        }
        storage { sink.flush() }
    }
}

private const val DOWNLOAD_CHUNK_BYTES = 1 shl 16

/** Runs a read or write of the device's own storage, so its failures aren't taken for the network's. */
internal inline fun <T> storage(block: () -> T): T =
    try {
        block()
    } catch (error: NotEnoughMemoryException) {
        throw ActualServerException("not-enough-memory", cause = error)
    } catch (error: BrokenDownloadException) {
        throw ActualServerException("invalid-budget-archive", cause = error)
    } catch (error: IOException) {
        throw ActualServerException(STORAGE_FAILED, cause = error)
    }

/** Deletes every file in [paths], each on its own; one that can't go is left for the cleanup at the next start. */
internal fun deleteAll(vararg paths: String) {
    for (path in paths) {
        try {
            SystemFileSystem.delete(Path(path), mustExist = false)
        } catch (_: IOException) {
            continue
        }
    }
}

internal const val STORAGE_FAILED = "storage-failed"
