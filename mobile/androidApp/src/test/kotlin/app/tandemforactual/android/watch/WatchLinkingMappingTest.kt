package app.tandemforactual.android.watch

import app.tandemforactual.ui.core.platform.WatchAttemptFailure
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.WatchWindowStatus
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchLinkingMappingTest {
    @Test
    fun everyPairingStatusAndMethodHasItsSettingsTwin() {
        assertEquals(PairingStatus.entries.map { it.name }, PairingStatus.entries.map { it.forSettings().name })
        assertEquals(listOf(WatchProofKind.QR_CODE, WatchProofKind.CODE), PairingMethod.entries.map { it.kind() })
        assertEquals(WatchWindowStatus.entries.size, PairingStatus.entries.size)
    }

    @Test
    fun eachFailureSaysWhatToDoNext() {
        val expected =
            mapOf(
                LinkFailure.AUTHENTICATION to WatchAttemptFailure.WRONG_CODE,
                LinkFailure.UPDATE_PHONE to WatchAttemptFailure.UPDATE,
                LinkFailure.UPDATE_WATCH to WatchAttemptFailure.UPDATE,
                LinkFailure.PHONE_FAILED to WatchAttemptFailure.NOT_SAVED,
                LinkFailure.REJECTED to WatchAttemptFailure.CANCELLED,
            )

        LinkFailure.entries.forEach { assertEquals(it.name, expected[it] ?: WatchAttemptFailure.LOST, it.forSettings(asked = true)) }
    }

    @Test
    fun aCheckThatFailsBeforeAskingIsNotAWrongCode() {
        val failures = listOf(LinkFailure.AUTHENTICATION, LinkFailure.AUTHENTICATION, LinkFailure.CLOSED)

        assertEquals(
            listOf(WatchAttemptFailure.NOT_GENUINE, WatchAttemptFailure.WRONG_CODE, WatchAttemptFailure.LOST),
            failures.forSettings(asked = setOf(1)),
        )
    }
}
