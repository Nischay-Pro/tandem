package app.tandemforactual.ui

import app.tandemforactual.ui.core.session.crashReportText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CrashReportTextTest {
    @Test
    fun reportHoldsVersionsDeviceAndTraceOnly() {
        val trace = "boom\n\tat A.b"
        val report = crashReportText("1.4.0", "Android 16 (API 36)", "Google Pixel 9", "main", "2026-11-20T10:00:00Z", trace)
        assertEquals(
            """
            Tandem crash report
            App version: 1.4.0
            Platform: Android 16 (API 36)
            Device: Google Pixel 9
            Thread: main
            Time: 2026-11-20T10:00:00Z

            """.trimIndent() + "\n" + trace,
            report,
        )
        assertTrue(crashReportText("v", "p", "d", "t", "now", "x".repeat(50_000)).length < 20_200)
    }
}
