package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ServerHeadersTest {
    @Test
    fun headersAreReadOnePerLine() {
        val text = "CF-Access-Client-Id: abc.access\n\n  X-Token :  s3cr:et  \n"
        assertEquals(mapOf("CF-Access-Client-Id" to "abc.access", "X-Token" to "s3cr:et"), parseServerHeaders(text).getOrThrow())
        assertEquals(emptyMap(), parseServerHeaders("  \n").getOrThrow())
    }

    @Test
    fun aLineWithoutAValidNameIsRejected() {
        val problem = parseServerHeaders("Good: 1\nno colon here").exceptionOrNull()?.message.orEmpty()
        assertTrue("no colon here" in problem, problem)
        assertTrue(parseServerHeaders("Bad Name: x").isFailure)
    }

    @Test
    fun emptyControlAndNonAsciiValuesAreRejected() {
        assertTrue(parseServerHeaders("X-Test: ").isFailure)
        assertTrue(parseServerHeaders("X-Test:").isFailure)
        assertTrue(parseServerHeaders("X-Test: a\tb").isFailure)
        assertTrue(parseServerHeaders("X-Test: a\t").isFailure)
        assertTrue(parseServerHeaders("X-Test: a\u0000b").isFailure)
        assertTrue(parseServerHeaders("X-Test: a\u001Fb").isFailure)
        assertTrue(parseServerHeaders("X-Test: a\u007Fb").isFailure)
        assertTrue(parseServerHeaders("X-Test: café").isFailure)
        assertTrue(parseServerHeaders("X-Test: a…b").isFailure)
        assertEquals(mapOf("X-Test" to "a ~!@#\$%^&*()b"), parseServerHeaders("X-Test: a ~!@#\$%^&*()b").getOrThrow())
    }

    @Test
    fun duplicateAndReservedHeadersAreRejectedCaseInsensitively() {
        assertTrue(parseServerHeaders("X-Token: one\nx-token: two").isFailure)
        listOf(
            "Host: evil.example",
            "host: evil.example",
            "Content-Length: 42",
            "Transfer-Encoding: chunked",
            "X-Actual-Token: secret",
            "x-actual-token: secret",
        ).forEach { header ->
            assertTrue(parseServerHeaders(header).isFailure, header)
        }
    }

    @Test
    fun savedHeadersAreWrittenBackSoTheyReadTheSame() {
        val headers = mapOf("CF-Access-Client-Id" to "abc", "X-Token" to "s3cr:et")
        assertEquals("CF-Access-Client-Id: abc\nX-Token: s3cr:et", formatServerHeaders(headers))
        assertEquals(headers, parseServerHeaders(formatServerHeaders(headers)).getOrThrow())
        assertEquals("", formatServerHeaders(emptyMap()))
    }
}
