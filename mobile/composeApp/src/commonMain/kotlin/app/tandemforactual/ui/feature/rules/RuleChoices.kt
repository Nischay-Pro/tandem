package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.ACCOUNT_GROUP_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.recordName

internal data class RuleChoices(
    val byField: Map<String, List<Pair<String, String>>>,
) {
    fun options(field: String): List<Pair<String, String>> = byField[field].orEmpty()

    fun name(
        field: String,
        id: String,
    ): String? = options(field).firstOrNull { it.first == id }?.second
}

@Composable
internal fun rememberRuleChoices(mobileSession: TandemMobileSession): RuleChoices {
    val payees = mobileSession.payeeRecords
    val accounts = mobileSession.accountRecords
    val categories = mobileSession.categoryRecords
    val accountGroups = mobileSession.accountGroupRecords
    return remember(payees, accounts, categories, accountGroups) {
        fun List<BudgetRecordEntity>.named() =
            mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.sortedBy { it.second.lowercase() }
        RuleChoices(
            mapOf(
                PAYEE_FIELD to payees.named(),
                ACCOUNT_FIELD to accounts.named(),
                CATEGORY_FIELD to categories.named(),
                ACCOUNT_GROUP_FIELD to accountGroups.named(),
            ),
        )
    }
}
