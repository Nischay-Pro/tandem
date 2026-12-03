package app.tandemforactual.ui.feature.household

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.household_invite
import app.tandemforactual.ui.generated.resources.household_invite_default_budget
import app.tandemforactual.ui.generated.resources.household_invite_default_server
import kotlin.test.Test
import kotlin.test.assertEquals

class HouseholdInviteTest {
    @Test
    fun theInviteNamesTheBudgetAndServerOrSaysWhichOnesItMeans() {
        assertEquals(
            uiText(Res.string.household_invite, "Home".asUiText(), "https://budget.example.com".asUiText()),
            householdInvite("Home", "https://budget.example.com"),
        )
        assertEquals(
            uiText(
                Res.string.household_invite,
                uiText(Res.string.household_invite_default_budget),
                uiText(Res.string.household_invite_default_server),
            ),
            householdInvite(" ", ""),
        )
    }
}
