package app.tandemforactual.watch

import app.tandemforactual.watch.link.LinkEnvelopeFuzzer
import app.tandemforactual.watch.link.LinkFrameFuzzer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Runs each fuzz target over its seed corpus, so the seeds and every saved crash stay fixed. */
class FuzzSeedsTest {
    @Test
    fun linkFrameSeeds() = replay("link_frame", LinkFrameFuzzer::fuzzerTestOneInput)

    @Test
    fun linkEnvelopeSeeds() = replay("link_envelope", LinkEnvelopeFuzzer::fuzzerTestOneInput)

    @Test
    fun watchCodecSeeds() = replay("watch_codec", WatchCodecFuzzer::fuzzerTestOneInput)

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
