package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.guessAccountKind
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.TandemMobileSession

/** Saveable draft state for the add-account sheet. */
internal class AddAccountSheetState(
    visible: MutableState<Boolean>,
    name: MutableState<String>,
    offBudget: MutableState<Boolean>,
    groupId: MutableState<String>,
    kindKey: MutableState<String>,
    balance: MutableState<String>,
) {
    var visible by visible
    var name by name
    var offBudget by offBudget
    var groupId by groupId
    var kindKey by kindKey

    /** The current balance as typed; blank starts the account at zero. */
    var balance by balance

    /** The kind picked, else one guessed from the name so far. */
    val kind: AccountKind? get() = AccountKind.fromKey(kindKey) ?: guessAccountKind(name)

    val hasChanges: Boolean
        get() = offBudget || listOf(name, balance, groupId, kindKey).any(String::isNotBlank)

    fun open(mobileSession: TandemMobileSession) {
        name = ""
        offBudget = false
        groupId = ""
        kindKey = ""
        balance = ""
        mobileSession.feedback.clearBudgetActionMessage()
        visible = true
    }
}

@Composable
internal fun rememberAddAccountSheetState(): AddAccountSheetState {
    val visible = rememberSaveable { mutableStateOf(false) }
    val name = rememberSaveable { mutableStateOf("") }
    val offBudget = rememberSaveable { mutableStateOf(false) }
    val groupId = rememberSaveable { mutableStateOf("") }
    val kindKey = rememberSaveable { mutableStateOf("") }
    val balance = rememberSaveable { mutableStateOf("") }
    return remember { AddAccountSheetState(visible, name, offBudget, groupId, kindKey, balance) }
}

/** The starting balance in minor units: zero when left blank, null when what was typed isn't an amount. */
internal fun startingBalanceMinor(typed: String): Long? = if (typed.isBlank()) 0L else typed.toHundredths()
