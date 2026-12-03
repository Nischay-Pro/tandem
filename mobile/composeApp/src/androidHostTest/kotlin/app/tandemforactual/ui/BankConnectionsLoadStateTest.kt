package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.feature.banking.BankDataLoadState
import app.tandemforactual.ui.feature.banking.linkedAccountsSectionDescription
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_linked_load_failed
import app.tandemforactual.ui.generated.resources.bank_linked_loading
import app.tandemforactual.ui.generated.resources.bank_linked_none
import app.tandemforactual.ui.generated.resources.bank_linked_refresh_failed
import kotlin.test.Test
import kotlin.test.assertEquals

class BankConnectionsLoadStateTest {
    private val none = "".asUiText()

    @Test
    fun anEmptyListIsOnlyDescribedAsUnlinkedAfterALoadSucceeds() {
        assertEquals(uiText(Res.string.bank_linked_loading), linkedAccountsSectionDescription(0, BankDataLoadState.LOADING, none))
        assertEquals(uiText(Res.string.bank_linked_load_failed), linkedAccountsSectionDescription(0, BankDataLoadState.FAILED, none))
        assertEquals(uiText(Res.string.bank_linked_none), linkedAccountsSectionDescription(0, BankDataLoadState.LOADED, none))
    }

    @Test
    fun aFailedRefreshDoesNotHidePreviouslyLoadedAccounts() {
        val status = "2 accounts linked to banks".asUiText()
        assertEquals(uiText(Res.string.bank_linked_refresh_failed), linkedAccountsSectionDescription(2, BankDataLoadState.FAILED, status))
        assertEquals(status, linkedAccountsSectionDescription(2, BankDataLoadState.LOADED, status))
    }

    @Test
    fun aSingleLinkedAccountUsesSingularStatusCopy() {
        val status = "1 account linked to a bank".asUiText()
        assertEquals(status, linkedAccountsSectionDescription(1, BankDataLoadState.LOADED, status))
    }
}
