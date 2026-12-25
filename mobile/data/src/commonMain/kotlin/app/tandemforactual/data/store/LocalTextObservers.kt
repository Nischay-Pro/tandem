package app.tandemforactual.data.store

import app.tandemforactual.data.database.ImportedTextCount
import kotlinx.coroutines.flow.Flow

/** Each payee and bank text pair of the visible transactions with how many carry it, ignoring blank texts. */
fun LocalBudgetRepository.observeImportedTexts(budgetId: String): Flow<List<ImportedTextCount>> =
    database.budgetRecordDao().observeImportedTexts(budgetId).stabilized()

fun LocalBudgetRepository.observeNotesWithHash(budgetId: String): Flow<List<String>> =
    database.budgetRecordDao().observeNotesWithHash(budgetId).stabilized()
