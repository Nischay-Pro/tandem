package app.tandemforactual.api.client

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Runs each fuzz target over its seed corpus, so the seeds and every saved crash stay fixed. */
class FuzzSeedsTest {
    @Test
    fun serverUrlSeeds() = replay("server_url", ServerUrlFuzzer::fuzzerTestOneInput)

    private fun replay(
        target: String,
        fuzz: (ByteArray) -> Unit,
    ) {
        val directory = File(checkNotNull(javaClass.getResource("/fuzz/$target")) { "No seeds for $target" }.toURI())
        val seeds = directory.listFiles().orEmpty().sortedBy { it.name }
        assertTrue(seeds.isNotEmpty(), "No seeds for $target")
        seeds.forEach { fuzz(it.readBytes()) }
    }
}
