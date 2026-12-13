package app.tandemforactual.data.planning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun PlanningStore.accountCurrencies(): Flow<List<AccountCurrency>> =
    observe(AccountCurrency.TYPE).map { list -> list.map { (_, body) -> AccountCurrency.fromJson(body) } }

/** A blank currency clears it, so the account goes back to the budget's own currency. */
suspend fun PlanningStore.save(currency: AccountCurrency) =
    if (currency.currency.isBlank()) {
        delete(currency.id, AccountCurrency.TYPE)
    } else {
        put(currency.id, AccountCurrency.TYPE, currency.toJson())
    }

fun PlanningStore.accountKinds(): Flow<List<AccountKindChoice>> =
    observe(AccountKindChoice.TYPE).map { list -> list.mapNotNull { (_, body) -> AccountKindChoice.fromJson(body) } }

suspend fun PlanningStore.save(choice: AccountKindChoice) = put(choice.id, AccountKindChoice.TYPE, choice.toJson())

suspend fun PlanningStore.deleteAccountKind(accountId: String) = delete(AccountKindChoice.id(accountId), AccountKindChoice.TYPE)

fun PlanningStore.accountIcons(): Flow<List<AccountIconChoice>> =
    observe(AccountIconChoice.TYPE).map { list -> list.mapNotNull { (_, body) -> AccountIconChoice.fromJson(body) } }

suspend fun PlanningStore.save(choice: AccountIconChoice) = put(choice.id, AccountIconChoice.TYPE, choice.toJson())

suspend fun PlanningStore.deleteAccountIcon(accountId: String) = delete(AccountIconChoice.id(accountId), AccountIconChoice.TYPE)

/** The accounts whose bank sync reverses each amount. */
fun PlanningStore.bankSyncSignFlips(): Flow<Set<String>> =
    observe(BankSyncSignFlip.TYPE).map { list -> list.mapNotNull { (_, body) -> BankSyncSignFlip.fromJson(body)?.accountId }.toSet() }

suspend fun PlanningStore.setBankSyncSignFlip(
    accountId: String,
    flip: Boolean,
) {
    val flipped = BankSyncSignFlip(accountId)
    if (flip) put(flipped.id, BankSyncSignFlip.TYPE, flipped.toJson()) else delete(flipped.id, BankSyncSignFlip.TYPE)
}
