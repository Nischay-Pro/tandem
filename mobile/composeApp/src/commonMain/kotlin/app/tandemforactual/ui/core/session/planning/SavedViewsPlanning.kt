package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.data.planning.customReports
import app.tandemforactual.data.planning.deleteCustomReport
import app.tandemforactual.data.planning.deletePaymentFormat
import app.tandemforactual.data.planning.deleteSavedSearch
import app.tandemforactual.data.planning.deleteTransactionTemplate
import app.tandemforactual.data.planning.paymentFormats
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savedSearches
import app.tandemforactual.data.planning.transactionTemplates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the person set up to work faster: custom reports, saved searches, transaction templates and payment formats. */
internal interface SavedViewsPlanning {
    val customReports: List<CustomReport>
    val savedSearches: List<SavedSearch>

    /** One-tap entries for new transactions, by payee. */
    val transactionTemplates: List<TransactionTemplate>

    /** Payment message formats the user wrote, tried before the built-in ones. */
    val paymentFormats: List<CustomPaymentFormat>

    suspend fun saveCustomReport(
        budgetId: String,
        report: CustomReport,
    ): Boolean

    suspend fun deleteCustomReport(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun saveSearch(
        budgetId: String,
        search: SavedSearch,
    ): Boolean

    suspend fun deleteSavedSearch(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun saveTransactionTemplate(
        budgetId: String,
        template: TransactionTemplate,
    ): Boolean

    suspend fun deleteTransactionTemplate(
        budgetId: String,
        id: String,
    ): Boolean

    suspend fun savePaymentFormat(
        budgetId: String,
        format: CustomPaymentFormat,
    ): Boolean

    suspend fun deletePaymentFormat(
        budgetId: String,
        id: String,
    ): Boolean
}

internal class SavedViewsPlanningState(
    private val stores: PlanningStoreAccess,
) : SavedViewsPlanning {
    override var customReports by mutableStateOf<List<CustomReport>>(emptyList())
        private set
    override var savedSearches by mutableStateOf<List<SavedSearch>>(emptyList())
        private set
    override var transactionTemplates by mutableStateOf<List<TransactionTemplate>>(emptyList())
        private set
    override var paymentFormats by mutableStateOf<List<CustomPaymentFormat>>(emptyList())
        private set

    override suspend fun saveCustomReport(
        budgetId: String,
        report: CustomReport,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.save(report)
        return true
    }

    override suspend fun deleteCustomReport(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.deleteCustomReport(id)
        return true
    }

    override suspend fun saveSearch(
        budgetId: String,
        search: SavedSearch,
    ): Boolean = stores.writableStore(budgetId)?.save(search) != null

    override suspend fun deleteSavedSearch(
        budgetId: String,
        id: String,
    ): Boolean {
        val store = stores.writableStore(budgetId) ?: return false
        store.deleteSavedSearch(id)
        return true
    }

    override suspend fun saveTransactionTemplate(
        budgetId: String,
        template: TransactionTemplate,
    ): Boolean = stores.writableStore(budgetId)?.save(template) != null

    override suspend fun deleteTransactionTemplate(
        budgetId: String,
        id: String,
    ): Boolean = stores.writableStore(budgetId)?.deleteTransactionTemplate(id) != null

    override suspend fun savePaymentFormat(
        budgetId: String,
        format: CustomPaymentFormat,
    ): Boolean = stores.writableStore(budgetId)?.save(format) != null

    override suspend fun deletePaymentFormat(
        budgetId: String,
        id: String,
    ): Boolean = stores.writableStore(budgetId)?.deletePaymentFormat(id) != null

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        scope.launch { store.customReports().collect { customReports = it } }
        scope.launch { store.savedSearches().collect { savedSearches = it } }
        scope.launch { store.transactionTemplates().collect { transactionTemplates = it } }
        scope.launch { store.paymentFormats().collect { paymentFormats = it } }
    }
}
