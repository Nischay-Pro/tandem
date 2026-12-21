package app.tandemforactual.ui.app.shell

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.buildLiveTransactionItems

/** Everything besides the records themselves that a transaction row is built from. */
internal data class LiveTransactionInputs(
    val accountRecords: List<BudgetRecordEntity>,
    val payeeRecords: List<BudgetRecordEntity>,
    val categoryRecords: List<BudgetRecordEntity>,
    val displaySettings: BudgetDisplaySettings?,
    val merchantIconMatcher: MerchantIconMatcherPack?,
    val todayIso: String,
    val dateLabels: TransactionDateLabels,
    val missing: MissingNames,
    val categoryTransfers: Map<String, String> = emptyMap(),
)

/** Builds transaction rows, reusing the rows of records unchanged since the last build with the same inputs. */
internal class LiveTransactionItemCache {
    private var last: Pair<LiveTransactionInputs, Map<BudgetRecordEntity, TransactionItem?>>? = null

    fun build(
        records: List<BudgetRecordEntity>,
        inputs: LiveTransactionInputs,
    ): List<TransactionItem> {
        val known = last?.takeIf { it.first == inputs }?.second.orEmpty()
        val built =
            buildLiveTransactionItems(
                records.filterNot(known::containsKey),
                inputs.accountRecords,
                inputs.payeeRecords,
                inputs.categoryRecords,
                inputs.displaySettings,
                inputs.merchantIconMatcher,
                inputs.todayIso,
                inputs.dateLabels,
                inputs.missing,
                inputs.categoryTransfers,
            ).associateBy(TransactionItem::recordId)
        val items = HashMap<BudgetRecordEntity, TransactionItem?>(records.size)
        records.forEach { items[it] = if (known.containsKey(it)) known[it] else built[it.recordId] }
        last = inputs to items
        return records.mapNotNull(items::get)
    }
}
