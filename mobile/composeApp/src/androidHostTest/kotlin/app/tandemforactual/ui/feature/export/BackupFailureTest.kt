package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BackupProblem
import app.tandemforactual.ui.core.session.BackupProblemException
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_budget_locked
import app.tandemforactual.ui.generated.resources.backup_failed
import app.tandemforactual.ui.generated.resources.backup_needs_passphrase
import app.tandemforactual.ui.generated.resources.backup_server_unreachable
import app.tandemforactual.ui.generated.resources.backup_signed_out
import app.tandemforactual.ui.generated.resources.session_api_budget_key_unsupported
import kotlin.test.Test
import kotlin.test.assertEquals

class BackupFailureTest {
    private val fallback = uiText(Res.string.backup_failed)

    @Test
    fun eachKnownCauseSaysWhatToFix() {
        val needsPassphrase = BackupProblemException(BackupProblem.NEEDS_PASSPHRASE)
        assertEquals(uiText(Res.string.backup_needs_passphrase), backupFailure(needsPassphrase, fallback))
        assertEquals(uiText(Res.string.backup_budget_locked), backupFailure(TandemApiException("budget_password_required"), fallback))
        assertEquals(uiText(Res.string.backup_budget_locked), backupFailure(TandemApiException("budget_password_incorrect"), fallback))
        assertEquals(
            uiText(Res.string.session_api_budget_key_unsupported),
            backupFailure(TandemApiException(BUDGET_KEY_UNSUPPORTED_ERROR), fallback),
        )
        assertEquals(uiText(Res.string.backup_server_unreachable), backupFailure(TandemApiException("network-error"), fallback))
        assertEquals(uiText(Res.string.backup_server_unreachable), backupFailure(TandemApiException("address_unreachable"), fallback))
        assertEquals(uiText(Res.string.backup_signed_out), backupFailure(TandemApiException("sign_in_expired"), fallback))
    }

    @Test
    fun anUnknownCauseKeepsTheCallersMessage() {
        assertEquals(fallback, backupFailure(IllegalStateException("disk full"), fallback))
        assertEquals(fallback, backupFailure(TandemApiException("not_supported"), fallback))
        assertEquals(fallback, backupFailure(BackupProblemException(BackupProblem.FOLDER), fallback))
    }
}
