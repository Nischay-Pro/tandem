package app.tandemforactual.ui

import app.tandemforactual.ui.feature.banking.BankDataLoadState
import app.tandemforactual.ui.feature.banking.linkedAccountsSectionDescription
import kotlin.test.Test
import kotlin.test.assertEquals

class BankConnectionsLoadStateTest {
    @Test
    fun anEmptyListIsOnlyDescribedAsUnlinkedAfterALoadSucceeds() {
        assertEquals("Loading linked accounts…", linkedAccountsSectionDescription(0, BankDataLoadState.LOADING))
        assertEquals("Couldn’t load linked accounts", linkedAccountsSectionDescription(0, BankDataLoadState.FAILED))
        assertEquals("No accounts are linked yet", linkedAccountsSectionDescription(0, BankDataLoadState.LOADED))
    }

    @Test
    fun aFailedRefreshDoesNotHidePreviouslyLoadedAccounts() {
        assertEquals("Couldn’t refresh linked accounts", linkedAccountsSectionDescription(2, BankDataLoadState.FAILED))
        assertEquals("2 syncing with a bank", linkedAccountsSectionDescription(2, BankDataLoadState.LOADED))
    }
}
