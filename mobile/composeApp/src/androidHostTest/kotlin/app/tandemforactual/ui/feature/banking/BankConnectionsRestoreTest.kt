package app.tandemforactual.ui.feature.banking

import app.tandemforactual.api.client.BankCredentialSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BankConnectionsRestoreTest {
    @Test
    fun aBankStepKeepsOnlyIdsAndTheSetupScope() {
        val step = RestoredBankStep.decode(listOf("link-1", null, "link-2", true, "SERVER"))

        assertNotNull(step)
        assertEquals("link-1", step.managingId)
        assertEquals("link-2", step.relinkId)
        assertTrue(step.simpleFinOpen)
        assertEquals(BankCredentialSource.SERVER, step.simpleFinCurrent)
    }

    @Test
    fun anUnknownScopeOrMalformedListGivesNothing() {
        assertNull(RestoredBankStep.decode(listOf(null, null, null, true, "EVERYONE")))
        assertNull(RestoredBankStep.decode(listOf("link-1")))
    }
}
