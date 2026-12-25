package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FreeMemoryTest {
    @Test
    fun aBudgetFileMayUseTheHeapMaximumLessTheRunningAppsReserve() {
        assertEquals(176L shl 20, memoryForBudgetFiles(maxHeap = 256L shl 20))
        assertEquals(memoryForBudgetFiles(), memoryForBudgetFiles())
        assertEquals(Runtime.getRuntime().maxMemory(), maxHeapBytes())
        assertTrue(maxHeapBytes() > 0)
    }
}
