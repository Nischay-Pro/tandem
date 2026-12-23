package app.tandemforactual.ui.core.platform

import android.content.Intent
import android.content.IntentFilter
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PickableMimeTypesTest {
    @Test
    fun aBackupCanBePickedWhateverTypeAFileAppGivesIt() {
        listOf("application/zip", "application/x-zip-compressed", "application/octet-stream").forEach { type ->
            assertTrue(offers(binary = true, type), type)
        }
    }

    @Test
    fun aStatementPickOffersStatementsOnly() {
        listOf("text/csv", "application/json", "application/x-ofx").forEach { type ->
            assertTrue(offers(binary = false, type), type)
        }
        assertFalse(offers(binary = false, "application/zip"))
    }

    private fun offers(
        binary: Boolean,
        type: String,
    ): Boolean {
        val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT)
        pickableMimeTypes(binary).forEach(filter::addDataType)
        return filter.hasDataType(type)
    }
}
