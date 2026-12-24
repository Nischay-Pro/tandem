package app.tandemforactual.data.store

import app.tandemforactual.data.flow.AgeOfMoney
import app.tandemforactual.data.flow.AgeOfMoneyReader

/** Age of Money from the records on this device through [todayIso], with the value at each of the last [months] month ends. */
suspend fun LocalBudgetRepository.readAgeOfMoney(
    budgetId: String,
    todayIso: String,
    months: Int,
): AgeOfMoney {
    val reader =
        AgeOfMoneyReader(
            accounts = findRecords(budgetId, "account").mapNotNull { it.body() },
            payees = findRecords(budgetId, "payee").mapNotNull { it.body() },
            today = todayIso,
        )
    forEachVisibleRecord(budgetId, "transaction") { record -> bodyOf(record.localJson, record.remoteJson)?.let(reader::add) }
    return reader.finish(months)
}
