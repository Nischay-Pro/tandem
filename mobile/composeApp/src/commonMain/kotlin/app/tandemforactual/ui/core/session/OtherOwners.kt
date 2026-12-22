package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.BudgetAccess
import app.tandemforactual.data.store.ownerPerson
import app.tandemforactual.data.store.personId
import app.tandemforactual.data.store.signInKind

/** The budgets kept here under [others], owners other than [person] on the same server, and what the server says about them. */
internal class OtherOwners(
    val others: Map<String, String>,
    val person: AuthenticatedDevice,
    val access: BudgetAccess?,
) {
    val signIn = signInKind(person.principalId)

    /** The server's user directory names nobody else. */
    val onlyPerson = access?.people?.all { it == personId(person.principalId) } == true

    /** Signed in with Actual's own password account, which its user directory leaves out, while OpenID is set up. */
    val passwordAccount = personId(person.principalId)?.let { access?.people?.contains(it) } == false

    /** Nobody was recorded for [budgetId], or the person who was is no longer on the server, as after OpenID is set up again. */
    fun ownerUnknown(budgetId: String): Boolean {
        val owner = ownerPerson(others.getValue(budgetId))
        return owner.isNullOrEmpty() || access?.people?.contains(owner) == false
    }
}
