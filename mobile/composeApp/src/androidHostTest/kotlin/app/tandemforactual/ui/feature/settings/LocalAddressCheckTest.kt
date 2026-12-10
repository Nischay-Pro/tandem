package app.tandemforactual.ui.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalAddressCheckTest {
    @Test
    fun aSecondSaveWhileCheckingIsIgnored() {
        val check = LocalAddressCheck()
        assertEquals(1, check.begin())
        assertTrue(check.checking)
        assertNull(check.begin())
        check.finish()
        assertFalse(check.checking)
        assertEquals(2, check.begin())
    }

    @Test
    fun aCheckThatEndsAfterRemoveIsStale() {
        val check = LocalAddressCheck()
        val run = assertNotNull(check.begin())
        assertTrue(check.isCurrent(run))
        check.discard()
        assertFalse(check.isCurrent(run))
    }
}
