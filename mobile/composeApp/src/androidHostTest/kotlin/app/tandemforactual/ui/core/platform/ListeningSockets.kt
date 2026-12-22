package app.tandemforactual.ui.core.platform

import java.io.File

private const val LISTENING = "0A"
private const val ADDRESS_FIELD = 1
private const val STATE_FIELD = 3
private const val INODE_FIELD = 9
private const val HEX = 16

/**
 * The kernel's ids of the sockets listening on [port]. A socket keeps its id until it's gone, so these say whether the
 * same sockets still listen, whatever takes the port after them.
 */
internal fun listeningSockets(port: Int): Set<String> =
    listOf("/proc/net/tcp", "/proc/net/tcp6")
        .flatMap { File(it).readLines().drop(1) }
        .map { it.trim().split(Regex("\\s+")) }
        .filter { it[STATE_FIELD] == LISTENING && it[ADDRESS_FIELD].substringAfter(':').toInt(HEX) == port }
        .map { it[INODE_FIELD] }
        .toSet()
