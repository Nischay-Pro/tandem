package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BudgetSyncContractsTest {
    @Test
    fun conflictDetailsSupportPlainStructuredAndMalformedValues() {
        assertEquals("plain-error", encodeLocalWriteConflictDetails("plain-error", null, emptyList()))
        assertNull(parseLocalWriteConflictDetails("plain-error"))
        assertNull(parseLocalWriteConflictDetails(null))

        val encoded = encodeLocalWriteConflictDetails("field-conflict", "concurrent-edit", listOf("amount", "date"))
        assertEquals(
            LocalWriteConflictDetails("field-conflict", "concurrent-edit", listOf("amount", "date")),
            parseLocalWriteConflictDetails(encoded),
        )
        assertEquals(
            LocalWriteConflictDetails("field-conflict", null, emptyList()),
            parseLocalWriteConflictDetails("tandem-conflict-v1:{\"errorCode\":\"field-conflict\"}"),
        )
        assertNull(parseLocalWriteConflictDetails("tandem-conflict-v1:{"))
    }
}
