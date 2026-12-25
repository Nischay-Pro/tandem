package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A first download opens in a small heap: 51,000 + 51,000 transactions in 128 MB, 1,000 + 85,000 (a 61 MB sync reply) in 160 MB. */
class WholeChainTest {
    @Test
    fun aFirstDownloadOfABigBudgetFitsTheHeap() {
        val directory = wholeChainDirectory()
        try {
            for ((file, logged, heaps) in SCENARIOS) {
                val (zip, reply) = wholeChainFiles(file, logged, directory)
                for (heap in heaps) {
                    val (code, output) = runWholeChain(zip, reply, heap, directory)
                    println("WHOLE CHAIN $file in the file, $logged in the log, at ${heap}m, exit $code:\n$output")
                    assertEquals(0, code, output)
                    assertTrue(output.contains("transactions=${file + logged + file / SPLIT_EVERY * SPLIT_PARTS + SAMPLES}"), output)
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private companion object {
        /** Generated splits have two parts, and the sample budget brings its own rows. */
        const val SPLIT_PARTS = 2
        const val SAMPLES = 31
        val SCENARIOS = listOf(Triple(51_000, 51_000, listOf(128)), Triple(1_000, 85_000, listOf(160)))
    }
}
