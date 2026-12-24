package app.tandemforactual.data.memory

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReportMemoryTest {
    @Test
    fun everyReportCountsFiftyOneThousandTransactionsInASmallHeap() = runsInSmallHeap("rows")

    @Test
    fun theDashboardCardsReadFiftyOneThousandTransactionsInASmallHeap() = runsInSmallHeap("formula")

    private fun runsInSmallHeap(mode: String) {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val classpath = System.getProperty("java.class.path")
        val process =
            ProcessBuilder(java, "-Xmx${HEAP_MB}m", "-cp", classpath, "app.tandemforactual.data.memory.ReportMemoryProbeKt", mode)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS), output)
        assertEquals(0, process.exitValue(), output)
        assertTrue("done ${HEAP_MB}MB" in output, output)
    }

    private companion object {
        const val HEAP_MB = 96
        const val TIMEOUT_SECONDS = 120L
    }
}
