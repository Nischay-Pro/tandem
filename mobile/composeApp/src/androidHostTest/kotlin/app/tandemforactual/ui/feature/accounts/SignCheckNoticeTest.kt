package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.SignFlipReason
import app.tandemforactual.data.actual.SignVerdict
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sign_check_card
import app.tandemforactual.ui.generated.resources.sign_check_history
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SignCheckNoticeTest {
    private fun finding(reason: SignFlipReason) = SignCheckFinding("card", SignVerdict(reason, 5, 5), listOf("a", "b"), "2026-11-20")

    @Test
    fun theNoticeSaysWhyTheAmountsLookReversed() {
        assertEquals(Res.string.sign_check_card, finding(SignFlipReason.CARD_SPENDING_POSITIVE).messageFor())
        assertEquals(Res.string.sign_check_history, finding(SignFlipReason.OPPOSITE_TO_HISTORY).messageFor())
    }

    @Test
    fun undoTurnsOffOnlyASettingTheFlipTurnedOn() {
        assertEquals(false, SignFlipDone(finding(SignFlipReason.CARD_SPENDING_POSITIVE), autoFlip = true).undoAutoFlip)
        assertNull(SignFlipDone(finding(SignFlipReason.CARD_SPENDING_POSITIVE), autoFlip = false).undoAutoFlip)
    }

    @Test
    fun onlyCsvAndQifFilesKeepAFlipSetting() {
        assertEquals("csv", statementFlipFileType("Date,Payee,Amount\n2026-11-01,Shop,-1.00"))
        assertEquals(
            "qif",
            statementFlipFileType(
                """
                !Type:Bank
                D11/01/2026
                T-1.00
                PShop
                ^
                """.trimIndent(),
            ),
        )
        assertNull(statementFlipFileType("OFXHEADER:100\n<OFX></OFX>"))
        assertNull(statementFlipFileType("%PDF-1.7"))
        assertNull(statementFlipFileType(null))
    }
}
