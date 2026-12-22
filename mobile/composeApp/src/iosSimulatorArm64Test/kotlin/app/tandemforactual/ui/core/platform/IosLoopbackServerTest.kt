@file:OptIn(ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.posix.AF_INET
import platform.posix.AF_INET6
import platform.posix.SOCK_STREAM
import platform.posix.close
import platform.posix.connect
import platform.posix.getsockname
import platform.posix.memset
import platform.posix.recv
import platform.posix.send
import platform.posix.sockaddr_in
import platform.posix.sockaddr_in6
import platform.posix.socket
import platform.posix.socklen_tVar

class IosLoopbackServerTest {
    @Test
    fun answersOnBothAddressesAlsoAfterComingBackAndClosesAfterTheLastReply() =
        runBlocking {
            val server = assertNotNull(openLoopbackServer())
            val serving =
                launch(Dispatchers.Default) {
                    server.serve { request -> LoopbackReply("answer", last = request.startsWith("last")) }
                }

            assertEquals("answer", ask(AF_INET, server.port, "hello"))
            assertEquals("answer", ask(AF_INET6, server.port, "hello"))
            NSNotificationCenter.defaultCenter.postNotificationName(UIApplicationWillEnterForegroundNotification, null)
            delay(1_000)
            assertEquals("answer", ask(AF_INET6, server.port, "hello"))

            assertEquals("answer", ask(AF_INET, server.port, "last"))

            withTimeout(LOOPBACK_REQUEST_MILLIS) { serving.join() }
            assertEquals(emptyList(), socketsOn(server.port))
        }

    @Test
    fun closesThePortBeforeCloseReturns() =
        runBlocking {
            repeat(20) {
                val server = assertNotNull(openLoopbackServer())
                val serving = launch(Dispatchers.Default) { server.serve { LoopbackReply("answer", last = false) } }
                assertEquals("answer", ask(AF_INET, server.port, "hello"))

                server.close()

                assertEquals(emptyList(), socketsOn(server.port))
                serving.join()
            }
        }

    /** This process's own sockets on [port], which says it's closed whatever another process does with it. */
    private fun socketsOn(port: Int): List<Int> =
        (0 until 256).filter { descriptor ->
            memScoped {
                val address = alloc<sockaddr_in6>()
                val size = alloc<socklen_tVar>()
                size.value = sizeOf<sockaddr_in6>().convert()
                val found = getsockname(descriptor, address.ptr.reinterpret(), size.ptr) == 0
                val family = address.sin6_family.toInt()
                val bytes = address.ptr.reinterpret<UByteVar>()
                found && (family == AF_INET || family == AF_INET6) && ((bytes[2].toInt() shl 8) or bytes[3].toInt()) == port
            }
        }

    /** What the server answers, or null when nothing listens. */
    private fun ask(
        family: Int,
        port: Int,
        request: String,
    ): String? {
        val descriptor = socket(family, SOCK_STREAM, 0)
        if (connectTo(descriptor, family, port) != 0) {
            close(descriptor)
            return null
        }
        val bytes = (request + LOOPBACK_REQUEST_END).encodeToByteArray()
        bytes.usePinned { send(descriptor, it.addressOf(0), bytes.size.convert(), 0) }
        val answer = ByteArray(16)
        val count = answer.usePinned { recv(descriptor, it.addressOf(0), answer.size.convert(), 0) }.toInt()
        close(descriptor)
        return answer.decodeToString(0, count.coerceAtLeast(0))
    }

    private fun connectTo(
        descriptor: Int,
        family: Int,
        port: Int,
    ): Int =
        memScoped {
            val networkPort = (((port and 0xFF) shl 8) or (port shr 8)).toUShort()
            if (family == AF_INET6) {
                val address = alloc<sockaddr_in6>()
                memset(address.ptr, 0, sizeOf<sockaddr_in6>().convert())
                address.sin6_len = sizeOf<sockaddr_in6>().convert()
                address.sin6_family = AF_INET6.convert()
                address.sin6_port = networkPort
                address.sin6_addr.ptr
                    .reinterpret<ByteVar>()[15] = 1
                connect(descriptor, address.ptr.reinterpret(), sizeOf<sockaddr_in6>().convert())
            } else {
                val address = alloc<sockaddr_in>()
                memset(address.ptr, 0, sizeOf<sockaddr_in>().convert())
                address.sin_len = sizeOf<sockaddr_in>().convert()
                address.sin_family = AF_INET.convert()
                address.sin_port = networkPort
                val bytes = address.sin_addr.ptr.reinterpret<ByteVar>()
                bytes[0] = 127
                bytes[3] = 1
                connect(descriptor, address.ptr.reinterpret(), sizeOf<sockaddr_in>().convert())
            }
        }
}
