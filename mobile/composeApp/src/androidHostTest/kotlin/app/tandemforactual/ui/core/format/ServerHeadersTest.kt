package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.headers_duplicate
import app.tandemforactual.ui.generated.resources.headers_invalid_characters
import app.tandemforactual.ui.generated.resources.headers_invalid_line
import app.tandemforactual.ui.generated.resources.headers_missing_value
import app.tandemforactual.ui.generated.resources.headers_reserved
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ServerHeadersTest {
    @Test
    fun headersAreReadOnePerLine() {
        val text = listOf("CF-Access-Client-Id: abc.access", "", "  X-Token :  s3cr:et  ", "").joinToString("\n")
        assertEquals(mapOf("CF-Access-Client-Id" to "abc.access", "X-Token" to "s3cr:et"), parseServerHeaders(text).getOrThrow())
        assertEquals(emptyMap(), parseServerHeaders("  \n").getOrThrow())
    }

    @Test
    fun aLineWithoutAValidNameIsRejected() {
        assertEquals(
            uiText(Res.string.headers_invalid_line, "no colon here"),
            parseServerHeaders("Good: 1\nno colon here").headersProblem(),
        )
        assertEquals(uiText(Res.string.headers_reserved, "Host"), parseServerHeaders("Host: x").headersProblem())
        assertEquals(uiText(Res.string.headers_duplicate, "x-a"), parseServerHeaders("X-A: 1\nx-a: 2").headersProblem())
        assertEquals(uiText(Res.string.headers_missing_value, "X-A"), parseServerHeaders("X-A:").headersProblem())
        assertEquals(uiText(Res.string.headers_invalid_characters, "X-A"), parseServerHeaders("X-A: café").headersProblem())
        assertEquals(null, parseServerHeaders("X-A: 1").headersProblem())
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
