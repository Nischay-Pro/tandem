package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN

/** Each category's group from its record, with queued moves to other groups applied. */
internal fun categoryGroupIds(
    categoryRecords: List<BudgetRecordEntity>,
    groupIdOverrides: Map<String, String>,
): Map<String, String> =
    categoryRecords
        .mapNotNull { record ->
            val body = record.recordBody()
            val groupId =
                groupIdOverrides[record.recordId] ?: body?.stringValue(GROUP_FIELD) ?: body?.stringValue(CAT_GROUP_COLUMN)
                    ?: body?.stringValue(GROUP_ID_COLUMN)
            groupId?.let { record.recordId to it }
        }.toMap()
