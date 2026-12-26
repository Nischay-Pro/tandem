package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.AccountCurrency
import app.tandemforactual.data.planning.AccountIconChoice
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.AccountKindChoice
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.data.planning.DeviceName
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.accountCurrencies
import app.tandemforactual.data.planning.accountIcons
import app.tandemforactual.data.planning.accountKinds
import app.tandemforactual.data.planning.cryptoHoldings
import app.tandemforactual.data.planning.deleteAccountIcon
import app.tandemforactual.data.planning.deleteAccountKind
import app.tandemforactual.data.planning.deleteExchangeRate
import app.tandemforactual.data.planning.deviceNames
import app.tandemforactual.data.planning.exchangeRates
import app.tandemforactual.data.planning.foreignTransactionFees
import app.tandemforactual.data.planning.recentCurrencies
import app.tandemforactual.data.planning.save
import app.tandemforactual.ui.core.MAX_DEVICE_NAME_LENGTH
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal interface AccountPlanning {
    val accountCurrencies: Map<String, String>
    val accountKinds: Map<String, AccountKind>
    val accountCardNetworks: Map<String, CardNetwork>

    /** The symbol picked for each account, by account id. */
    val accountIcons: Map<String, String>
    val exchangeRates: List<ExchangeRate>
    val deviceNames: Map<String, String>

    /** What each card charges for purchases in another currency, by account id. */
    val foreignTransactionFees: Map<String, ForeignTransactionFee>

    /** The currencies amounts were last typed in, newest first. */
    val recentCurrencies: List<String>

    /** The accounts that hold coins in the crypto list. */
    val cryptoAccountIds: Set<String>

    /** True when the budget has any crypto holdings, linked to an account or not. */
    val hasCryptoHoldings: Boolean

    suspend fun saveAccountCurrency(
        budgetId: String,
        accountId: String,
        currency: String,
    ): Boolean

    suspend fun saveAccountKind(
        budgetId: String,
        accountId: String,
        kind: AccountKind,
    )

    /** Sets a credit card's network; choosing one also confirms the account is a credit card. */
    suspend fun saveCardNetwork(
        budgetId: String,
        accountId: String,
        network: CardNetwork?,
    )

    /** Shows [icon] for the account, or its usual icon again when null. */
    suspend fun saveAccountIcon(
        budgetId: String,
        accountId: String,
        icon: String?,
    )

    /** Keeps a kind chosen for an account added offline once Actual gives it a real id. */
    suspend fun moveAccountKind(
        budgetId: String,
        fromAccountId: String,
        toAccountId: String,
    )

    suspend fun saveExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean

    suspend fun deleteExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean

    /** Names this device's Actual node, so change history on every device can say which device made an edit. */
    suspend fun nameDevice(
        budgetId: String,
        node: String,
        name: String,
    )
}

internal class AccountPlanningState(
    private val stores: PlanningStoreAccess,
) : AccountPlanning {
    override var accountCurrencies by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    override var accountKinds by mutableStateOf<Map<String, AccountKind>>(emptyMap())
        private set
    override var accountCardNetworks by mutableStateOf<Map<String, CardNetwork>>(emptyMap())
        private set
    override var accountIcons by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    override var exchangeRates by mutableStateOf<List<ExchangeRate>>(emptyList())
        private set
    override var deviceNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    override var foreignTransactionFees by mutableStateOf<Map<String, ForeignTransactionFee>>(emptyMap())
        private set
    override var recentCurrencies by mutableStateOf<List<String>>(emptyList())
        private set
    override var cryptoAccountIds by mutableStateOf<Set<String>>(emptySet())
        private set
    override var hasCryptoHoldings by mutableStateOf(false)
        private set

    override suspend fun saveAccountCurrency(
        budgetId: String,
        accountId: String,
        currency: String,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(AccountCurrency(accountId, currency))
        return true
    }

    override suspend fun saveAccountKind(
        budgetId: String,
        accountId: String,
        kind: AccountKind,
    ) {
        val network = accountCardNetworks[accountId]?.takeIf { kind == AccountKind.CREDIT_CARD }
        stores.writableStore(budgetId)?.save(AccountKindChoice(accountId, kind, network))
    }

    override suspend fun saveCardNetwork(
        budgetId: String,
        accountId: String,
        network: CardNetwork?,
    ) {
        stores.writableStore(budgetId)?.save(AccountKindChoice(accountId, AccountKind.CREDIT_CARD, network))
    }

    override suspend fun saveAccountIcon(
        budgetId: String,
        accountId: String,
        icon: String?,
    ) {
        val store = stores.writableStore(budgetId) ?: return
        if (icon == null) store.deleteAccountIcon(accountId) else store.save(AccountIconChoice(accountId, icon))
    }

    override suspend fun moveAccountKind(
        budgetId: String,
        fromAccountId: String,
        toAccountId: String,
    ) {
        val store = stores.writableStore(budgetId) ?: return
        val choice =
            store
                .accountKinds()
                .first()
                .firstOrNull { it.accountId == fromAccountId } ?: return
        store.save(choice.copy(accountId = toAccountId))
        store.deleteAccountKind(fromAccountId)
    }

    override suspend fun saveExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(rate)
        return true
    }

    override suspend fun deleteExchangeRate(
        budgetId: String,
        rate: ExchangeRate,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.deleteExchangeRate(rate)
        return true
    }

    override suspend fun nameDevice(
        budgetId: String,
        node: String,
        name: String,
    ) {
        if (node.isBlank() || name.isBlank()) return
        stores.writableStore(budgetId)?.save(DeviceName(node, name.trim().take(MAX_DEVICE_NAME_LENGTH)))
    }

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        scope.launch { store.accountCurrencies().collect { list -> accountCurrencies = list.associate { it.accountId to it.currency } } }
        scope.launch {
            store.accountKinds().collect { list ->
                accountKinds = list.associate { it.accountId to it.kind }
                accountCardNetworks = list.mapNotNull { choice -> choice.network?.let { choice.accountId to it } }.toMap()
            }
        }
        scope.launch { store.exchangeRates().collect { exchangeRates = it } }
        scope.launch { store.foreignTransactionFees().collect { list -> foreignTransactionFees = list.associateBy { it.accountId } } }
        scope.launch { store.recentCurrencies().collect { recentCurrencies = it } }
        scope.launch { store.deviceNames().collect { list -> deviceNames = list.associate { it.node to it.name } } }
        scope.launch { store.accountIcons().collect { list -> accountIcons = list.associate { it.accountId to it.icon } } }
        scope.launch {
            store.cryptoHoldings().collect { list ->
                hasCryptoHoldings = list.isNotEmpty()
                cryptoAccountIds = list.mapNotNullTo(HashSet()) { it.accountId }
            }
        }
    }
}
