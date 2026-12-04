package app.tandemforactual.ui.core.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditingLockTest {
    @Test
    fun eitherTheUsersLockOrAnUnsupportedActualServerLocksEditing() {
        assertTrue(editingLocked(mapOf("readOnlyMode" to "true")))
        assertTrue(editingLocked(mapOf("actualUnsupported" to "true")))
        assertFalse(editingLocked(mapOf("readOnlyMode" to "false", "actualUnsupported" to "false")))
        assertFalse(editingLocked(emptyMap()))
    }

    @Test
    fun theUsersLockAndTheServersAreSeparate() {
        val state = AppState()
        state.actualUnsupported = true
        assertTrue(state.readOnlyMode)
        assertFalse(state.lockEditing)
        state.actualUnsupported = false
        assertFalse(state.readOnlyMode)
    }
}
