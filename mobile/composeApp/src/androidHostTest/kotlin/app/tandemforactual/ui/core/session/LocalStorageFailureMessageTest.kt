package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_storage_full
import app.tandemforactual.ui.generated.resources.session_transaction_edit_save_failed
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalStorageFailureMessageTest {
    @Test
    fun reportsStorageFullWithARecoveryStep() {
        assertEquals(
            uiText(Res.string.session_storage_full),
            localStorageFailureMessage(
                IllegalStateException("SQLITE_FULL: database or disk is full"),
                "Couldn’t save this change.".asUiText(),
            ),
        )
    }

    @Test
    fun recognizesNoSpaceInWrappedStorageErrors() {
        val error = IllegalStateException("Local database write failed", java.io.IOException("No space left on device"))

        assertEquals(
            uiText(Res.string.session_storage_full),
            localStorageFailureMessage(error, "Couldn’t save this change.".asUiText()),
        )
    }

    @Test
    fun leavesOtherWriteErrorsSpecificToTheirOperation() {
        assertEquals(
            uiText(Res.string.session_transaction_edit_save_failed),
            localStorageFailureMessage(
                IllegalStateException("disk I/O error"),
                uiText(Res.string.session_transaction_edit_save_failed),
            ),
        )
    }
}
