package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_group_credit_card
import app.tandemforactual.ui.generated.resources.accounts_group_mortgage
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountKindNamesTest {
    @Test
    fun everyKindHasItsOwnGroupName() {
        assertEquals(
            AccountKind.entries.size,
            AccountKind.entries
                .map { it.groupNameResource }
                .toSet()
                .size,
        )
        assertEquals(Res.string.accounts_group_credit_card, AccountKind.CREDIT_CARD.groupNameResource)
        assertEquals(Res.string.accounts_group_mortgage, AccountKind.MORTGAGE.groupNameResource)
    }
}
