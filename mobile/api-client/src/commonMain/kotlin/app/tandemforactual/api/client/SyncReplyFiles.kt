package app.tandemforactual.api.client

import kotlin.uuid.Uuid
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory

internal const val SYNC_REPLY_PREFIX = "sync-reply-"

private val sweptOnce by lazy { sweepSyncReplies() }

/** A new file for a sync reply; the first one in a process also clears those a killed process left behind. */
internal fun newSyncReplyPath(): String {
    sweptOnce
    return Path(SystemTemporaryDirectory, "$SYNC_REPLY_PREFIX${Uuid.random()}").toString()
}

/** Deletes every stored sync reply, which only a process that no longer runs can still own. */
internal fun sweepSyncReplies() {
    try {
        SystemFileSystem
            .list(SystemTemporaryDirectory)
            .filter { it.name.startsWith(SYNC_REPLY_PREFIX) }
            .forEach { SystemFileSystem.delete(it, mustExist = false) }
    } catch (_: IOException) {
    }
}
