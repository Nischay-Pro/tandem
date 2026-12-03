package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.ui.core.session.BackupProblem
import app.tandemforactual.ui.core.session.BackupProblemException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackupFailureTest {
    private val fallback = "Couldn’t back up. Open the budget and try again."

    @Test
    fun eachKnownCauseSaysWhatToFix() {
        assertTrue(backupFailure(BackupProblemException(BackupProblem.NEEDS_PASSPHRASE), fallback).contains("Set a backup passphrase"))
        assertTrue(backupFailure(TandemApiException("budget_password_required"), fallback).contains("budget encryption password"))
        assertTrue(backupFailure(TandemApiException("budget_password_incorrect"), fallback).contains("budget encryption password"))
        assertTrue(backupFailure(TandemApiException("network-error"), fallback).contains("Check the connection"))
        assertTrue(backupFailure(TandemApiException("address_unreachable"), fallback).contains("Check the connection"))
        assertTrue(backupFailure(TandemApiException("sign_in_expired"), fallback).contains("Sign in"))
    }

    @Test
    fun anUnknownCauseKeepsTheCallersMessage() {
        assertEquals(fallback, backupFailure(IllegalStateException("disk full"), fallback))
        assertEquals(fallback, backupFailure(TandemApiException("not_supported"), fallback))
        assertEquals(fallback, backupFailure(BackupProblemException(BackupProblem.FOLDER), fallback))
    }
}
