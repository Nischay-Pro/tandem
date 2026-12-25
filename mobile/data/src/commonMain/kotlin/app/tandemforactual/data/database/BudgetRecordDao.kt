package app.tandemforactual.data.database

import androidx.room3.Dao

@Dao
interface BudgetRecordDao :
    BudgetRecordWrites,
    BudgetVisibleRecordQueries,
    BudgetTransactionQueries,
    BudgetActivityWindowQueries,
    BudgetActivitySumQueries,
    BudgetActivityPayeeQueries,
    BudgetSearchTextQueries,
    BudgetUncategorizedQueries,
    BudgetRecordLookups,
    BudgetRecordRepairs,
    BudgetRecordReports,
    RecordTransactionRenames
