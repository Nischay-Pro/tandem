package app.tandemforactual.ui.core

import app.tandemforactual.ui.core.importing.StatementImportFuzzer
import app.tandemforactual.ui.core.session.RecoveryKeyQrFuzzer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Runs each fuzz target over its seed corpus, so the seeds and every saved crash stay fixed. */
class FuzzSeedsTest {
    @Test
    fun statementImportSeeds() = replay("statement_import", StatementImportFuzzer::fuzzerTestOneInput)

    @Test
    fun recoveryKeyQrSeeds() = replay("recovery_key_qr", RecoveryKeyQrFuzzer::fuzzerTestOneInput)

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
