package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.orders.ITEM_CATEGORIES_TYPE
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.AccountCurrency
import app.tandemforactual.data.planning.AccountIconChoice
import app.tandemforactual.data.planning.AccountKindChoice
import app.tandemforactual.data.planning.BankSyncSignFlip
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.planning.DeviceName
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.IgnoredCheck
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.MaritalStatusRecord
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.PlanningSettings
import app.tandemforactual.data.planning.RecentCurrencies
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.ui.core.ACCOUNT_ID_FIELD
import app.tandemforactual.ui.core.AMOUNT_MINOR_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.MONTH_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.NOTE_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_NAME_FIELD
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_status_married
import app.tandemforactual.ui.generated.resources.retirement_status_single
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_history_field_currency
import app.tandemforactual.ui.generated.resources.sync_history_field_due_day
import app.tandemforactual.ui.generated.resources.sync_history_field_family_share
import app.tandemforactual.ui.generated.resources.sync_history_field_fee_split
import app.tandemforactual.ui.generated.resources.sync_history_field_flat_fee
import app.tandemforactual.ui.generated.resources.sync_history_field_interest_rate
import app.tandemforactual.ui.generated.resources.sync_history_field_minimum_payment
import app.tandemforactual.ui.generated.resources.sync_history_field_month
import app.tandemforactual.ui.generated.resources.sync_history_field_name
import app.tandemforactual.ui.generated.resources.sync_history_field_percent
import app.tandemforactual.ui.generated.resources.sync_history_field_recent_currencies
import app.tandemforactual.ui.generated.resources.sync_history_field_spouse_benefit
import app.tandemforactual.ui.generated.resources.sync_history_field_spouse_birth_year
import app.tandemforactual.ui.generated.resources.sync_history_field_target
import app.tandemforactual.ui.generated.resources.sync_history_field_target_date
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_account_currency
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_account_icon
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_account_kind
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_bank_sync_sign
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_crypto_holding
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_custom_report
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_debt_details
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_deposit_details
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_device_name
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_exchange_rate
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_foreign_fee
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_holding
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_household
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_ignored_check
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_marital_status
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_pay_schedule
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_payment_format
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_pension_estimate
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_planning_settings
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_recent_currencies
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_reimbursement
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_residence_period
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_item_categories
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_order
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_order_format
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retirement_outlook
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retirement_plan
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retirement_targets
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_saved_search
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_savings_goal
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_shared_bill
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_spouse_benefit
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_target_snooze
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_transaction_template
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_uk_pension_relief
import app.tandemforactual.ui.generated.resources.sync_history_noun_item
import app.tandemforactual.ui.generated.resources.sync_history_value_married_separately
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

/** What each kind of Tandem extension record is called in change history and pending changes. */
internal fun extensionNoun(recordType: String): PluralStringResource =
    when (recordType) {
        SavingsGoal.TYPE -> Res.plurals.sync_history_noun_ext_savings_goal
        DebtTerms.TYPE -> Res.plurals.sync_history_noun_ext_debt_details
        DepositTerms.TYPE -> Res.plurals.sync_history_noun_ext_deposit_details
        Holding.TYPE -> Res.plurals.sync_history_noun_ext_holding
        CryptoHolding.TYPE -> Res.plurals.sync_history_noun_ext_crypto_holding
        RetailOrder.TYPE -> Res.plurals.sync_history_noun_ext_retail_order
        OrderColumnMapping.TYPE -> Res.plurals.sync_history_noun_ext_retail_order_format
        ITEM_CATEGORIES_TYPE -> Res.plurals.sync_history_noun_ext_retail_item_categories
        RetirementProfile.TYPE -> Res.plurals.sync_history_noun_ext_retirement_plan
        RetirementOutlook.TYPE -> Res.plurals.sync_history_noun_ext_retirement_outlook
        RetirementTargets.TYPE -> Res.plurals.sync_history_noun_ext_retirement_targets
        PensionEstimate.TYPE -> Res.plurals.sync_history_noun_ext_pension_estimate
        JurisdictionPeriod.TYPE -> Res.plurals.sync_history_noun_ext_residence_period
        Reimbursement.TYPE -> Res.plurals.sync_history_noun_ext_reimbursement
        SharedBill.TYPE -> Res.plurals.sync_history_noun_ext_shared_bill
        CustomReport.TYPE -> Res.plurals.sync_history_noun_ext_custom_report
        SavedSearch.TYPE -> Res.plurals.sync_history_noun_ext_saved_search
        TransactionTemplate.TYPE -> Res.plurals.sync_history_noun_ext_transaction_template
        ExchangeRate.TYPE -> Res.plurals.sync_history_noun_ext_exchange_rate
        AccountCurrency.TYPE -> Res.plurals.sync_history_noun_ext_account_currency
        AccountKindChoice.TYPE -> Res.plurals.sync_history_noun_ext_account_kind
        AccountIconChoice.TYPE -> Res.plurals.sync_history_noun_ext_account_icon
        BankSyncSignFlip.TYPE -> Res.plurals.sync_history_noun_ext_bank_sync_sign
        PaySchedule.TYPE -> Res.plurals.sync_history_noun_ext_pay_schedule
        Household.TYPE -> Res.plurals.sync_history_noun_ext_household
        PlanningSettings.TYPE -> Res.plurals.sync_history_noun_ext_planning_settings
        IgnoredCheck.TYPE -> Res.plurals.sync_history_noun_ext_ignored_check
        MaritalStatusRecord.TYPE -> Res.plurals.sync_history_noun_ext_marital_status
        SpouseBenefit.TYPE -> Res.plurals.sync_history_noun_ext_spouse_benefit
        CustomPaymentFormat.TYPE -> Res.plurals.sync_history_noun_ext_payment_format
        DeviceName.TYPE -> Res.plurals.sync_history_noun_ext_device_name
        ForeignTransactionFee.TYPE -> Res.plurals.sync_history_noun_ext_foreign_fee
        RecentCurrencies.TYPE -> Res.plurals.sync_history_noun_ext_recent_currencies
        TargetSnooze.TYPE -> Res.plurals.sync_history_noun_ext_target_snooze
        UkReliefSetting.TYPE -> Res.plurals.sync_history_noun_ext_uk_pension_relief
        else -> Res.plurals.sync_history_noun_item
    }

/** The label of a field shared by several kinds of record; null for one to name from its key. */
internal fun extensionFieldLabel(field: String): StringResource? =
    when (field) {
        NAME_FIELD -> Res.string.sync_history_field_name
        "targetMinor" -> Res.string.sync_history_field_target
        "targetDate" -> Res.string.sync_history_field_target_date
        "currency" -> Res.string.sync_history_field_currency
        AMOUNT_MINOR_FIELD -> Res.string.sync_field_amount
        "aprBasisPoints" -> Res.string.sync_history_field_interest_rate
        "minimumPaymentMinor" -> Res.string.sync_history_field_minimum_payment
        "dueDay" -> Res.string.sync_history_field_due_day
        ACCOUNT_ID_FIELD, "accountIds" -> Res.string.sync_field_account
        CATEGORY_ID_FIELD -> Res.string.sync_field_category
        PAYEE_NAME_FIELD, PAYEE_ID_FIELD -> Res.string.sync_field_payee
        NOTE_FIELD, NOTES_FIELD -> Res.string.sync_field_notes
        DATE_FIELD -> Res.string.sync_field_date
        "percentBasisPoints" -> Res.string.sync_history_field_percent
        "flatMinor" -> Res.string.sync_history_field_flat_fee
        "split" -> Res.string.sync_history_field_fee_split
        "familySharePercent" -> Res.string.sync_history_field_family_share
        SpouseBenefit.MONTHLY -> Res.string.sync_history_field_spouse_benefit
        SpouseBenefit.BIRTH_YEAR -> Res.string.sync_history_field_spouse_birth_year
        "codes" -> Res.string.sync_history_field_recent_currencies
        MONTH_FIELD -> Res.string.sync_history_field_month
        else -> null
    }

/** A stored value shown as words, such as a marital status; null to show the value as it is. */
internal fun extensionValueLabel(
    field: String,
    value: String,
): StringResource? =
    when {
        field != MaritalStatusRecord.FIELD -> null
        value == MaritalStatus.SINGLE.name -> Res.string.retirement_status_single
        value == MaritalStatus.MARRIED.name -> Res.string.retirement_status_married
        value == MaritalStatus.MARRIED_SEPARATELY.name -> Res.string.sync_history_value_married_separately
        else -> null
    }

/** A field key such as `minimumPaymentMinor` as words: "Minimum payment". */
internal fun extensionFieldWords(field: String): String =
    field
        .removeSuffix("Minor")
        .removeSuffix("BasisPoints")
        .removeSuffix("Id")
        .replace(Regex("([a-z0-9])([A-Z])")) { "${it.groupValues[1]} ${it.groupValues[2].lowercase()}" }
        .replace('_', ' ')
        .replaceFirstChar(Char::uppercaseChar)
