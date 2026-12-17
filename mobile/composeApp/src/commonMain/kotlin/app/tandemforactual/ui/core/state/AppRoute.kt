@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_schedules
import app.tandemforactual.ui.generated.resources.route_about
import app.tandemforactual.ui.generated.resources.route_account_detail
import app.tandemforactual.ui.generated.resources.route_account_options
import app.tandemforactual.ui.generated.resources.route_accounts
import app.tandemforactual.ui.generated.resources.route_activity
import app.tandemforactual.ui.generated.resources.route_activity_search
import app.tandemforactual.ui.generated.resources.route_app_permissions
import app.tandemforactual.ui.generated.resources.route_appearance
import app.tandemforactual.ui.generated.resources.route_automation
import app.tandemforactual.ui.generated.resources.route_bank_connections
import app.tandemforactual.ui.generated.resources.route_bill_calendar
import app.tandemforactual.ui.generated.resources.route_budget
import app.tandemforactual.ui.generated.resources.route_budget_chooser
import app.tandemforactual.ui.generated.resources.route_budget_preferences
import app.tandemforactual.ui.generated.resources.route_budget_rules
import app.tandemforactual.ui.generated.resources.route_budget_unlock
import app.tandemforactual.ui.generated.resources.route_cash_flow
import app.tandemforactual.ui.generated.resources.route_category_detail
import app.tandemforactual.ui.generated.resources.route_category_group
import app.tandemforactual.ui.generated.resources.route_change_history
import app.tandemforactual.ui.generated.resources.route_choose_category
import app.tandemforactual.ui.generated.resources.route_choose_payee
import app.tandemforactual.ui.generated.resources.route_closed_accounts
import app.tandemforactual.ui.generated.resources.route_conflict_inbox
import app.tandemforactual.ui.generated.resources.route_conflict_review
import app.tandemforactual.ui.generated.resources.route_connected_services
import app.tandemforactual.ui.generated.resources.route_crypto_holdings
import app.tandemforactual.ui.generated.resources.route_custom_report
import app.tandemforactual.ui.generated.resources.route_custom_reports
import app.tandemforactual.ui.generated.resources.route_dashboards
import app.tandemforactual.ui.generated.resources.route_data_health
import app.tandemforactual.ui.generated.resources.route_debt_payoff
import app.tandemforactual.ui.generated.resources.route_edit_transaction
import app.tandemforactual.ui.generated.resources.route_exchange_rates
import app.tandemforactual.ui.generated.resources.route_export
import app.tandemforactual.ui.generated.resources.route_extra_money
import app.tandemforactual.ui.generated.resources.route_first_sync
import app.tandemforactual.ui.generated.resources.route_goal_timeline
import app.tandemforactual.ui.generated.resources.route_home
import app.tandemforactual.ui.generated.resources.route_home_layout
import app.tandemforactual.ui.generated.resources.route_household
import app.tandemforactual.ui.generated.resources.route_household_setup
import app.tandemforactual.ui.generated.resources.route_local_data
import app.tandemforactual.ui.generated.resources.route_local_server_address
import app.tandemforactual.ui.generated.resources.route_manage_payees
import app.tandemforactual.ui.generated.resources.route_merchant_icon_licenses
import app.tandemforactual.ui.generated.resources.route_money_flow
import app.tandemforactual.ui.generated.resources.route_monthly_review
import app.tandemforactual.ui.generated.resources.route_new_transaction
import app.tandemforactual.ui.generated.resources.route_notifications
import app.tandemforactual.ui.generated.resources.route_paycheck_planner
import app.tandemforactual.ui.generated.resources.route_pending_changes
import app.tandemforactual.ui.generated.resources.route_permissions
import app.tandemforactual.ui.generated.resources.route_personalize
import app.tandemforactual.ui.generated.resources.route_planning_recovery_key
import app.tandemforactual.ui.generated.resources.route_public_pensions
import app.tandemforactual.ui.generated.resources.route_receipt_photos
import app.tandemforactual.ui.generated.resources.route_reimbursements
import app.tandemforactual.ui.generated.resources.route_relocation
import app.tandemforactual.ui.generated.resources.route_report_detail
import app.tandemforactual.ui.generated.resources.route_reports
import app.tandemforactual.ui.generated.resources.route_residence
import app.tandemforactual.ui.generated.resources.route_residence_period
import app.tandemforactual.ui.generated.resources.route_retail_orders
import app.tandemforactual.ui.generated.resources.route_retirement
import app.tandemforactual.ui.generated.resources.route_retirement_limits
import app.tandemforactual.ui.generated.resources.route_retirement_match
import app.tandemforactual.ui.generated.resources.route_retirement_setup
import app.tandemforactual.ui.generated.resources.route_review_transactions
import app.tandemforactual.ui.generated.resources.route_rrsp_room
import app.tandemforactual.ui.generated.resources.route_security_privacy
import app.tandemforactual.ui.generated.resources.route_server_address
import app.tandemforactual.ui.generated.resources.route_server_device
import app.tandemforactual.ui.generated.resources.route_settings
import app.tandemforactual.ui.generated.resources.route_setup_complete
import app.tandemforactual.ui.generated.resources.route_shared_bill
import app.tandemforactual.ui.generated.resources.route_shared_bill_edit
import app.tandemforactual.ui.generated.resources.route_shared_bill_payment
import app.tandemforactual.ui.generated.resources.route_shared_bills
import app.tandemforactual.ui.generated.resources.route_sign_in
import app.tandemforactual.ui.generated.resources.route_spending_forecast
import app.tandemforactual.ui.generated.resources.route_spending_trends
import app.tandemforactual.ui.generated.resources.route_startup
import app.tandemforactual.ui.generated.resources.route_subscriptions
import app.tandemforactual.ui.generated.resources.route_switch_budget
import app.tandemforactual.ui.generated.resources.route_sync_center
import app.tandemforactual.ui.generated.resources.route_sync_preferences
import app.tandemforactual.ui.generated.resources.route_tags
import app.tandemforactual.ui.generated.resources.route_transaction_detail
import app.tandemforactual.ui.generated.resources.route_transfer_to
import app.tandemforactual.ui.generated.resources.route_uncertain_write
import app.tandemforactual.ui.generated.resources.route_watch
import app.tandemforactual.ui.generated.resources.route_welcome
import app.tandemforactual.ui.generated.resources.route_what_counts
import app.tandemforactual.ui.generated.resources.route_what_if
import org.jetbrains.compose.resources.StringResource

internal enum class AppRoute(
    val title: StringResource,
) {
    STARTUP(Res.string.route_startup),
    WELCOME(Res.string.route_welcome),
    SERVER_ADDRESS(Res.string.route_server_address),
    SIGN_IN(Res.string.route_sign_in),
    BUDGET_CHOOSER(Res.string.route_budget_chooser),
    SWITCH_BUDGET(Res.string.route_switch_budget),
    LOCAL_SERVER_ADDRESS(Res.string.route_local_server_address),
    BUDGET_UNLOCK(Res.string.route_budget_unlock),
    FIRST_SYNC(Res.string.route_first_sync),
    PERMISSIONS(Res.string.route_permissions),
    SETUP_COMPLETE(Res.string.route_setup_complete),
    PERSONALIZE(Res.string.route_personalize),
    HOME_LAYOUT(Res.string.route_home_layout),
    HOME(Res.string.route_home),
    BUDGET(Res.string.route_budget),
    CATEGORY_GROUP(Res.string.route_category_group),
    CATEGORY_DETAIL(Res.string.route_category_detail),
    SCHEDULES(Res.string.menu_schedules),
    BUDGET_RULES(Res.string.route_budget_rules),
    ACCOUNTS(Res.string.route_accounts),
    ACCOUNT_DETAIL(Res.string.route_account_detail),
    ACCOUNT_OPTIONS(Res.string.route_account_options),
    CLOSED_ACCOUNTS(Res.string.route_closed_accounts),
    ACTIVITY(Res.string.route_activity),
    REPORTS(Res.string.route_reports),
    REPORT_DETAIL(Res.string.route_report_detail),
    ACTIVITY_SEARCH(Res.string.route_activity_search),
    TRANSACTION_DETAIL(Res.string.route_transaction_detail),
    NEW_TRANSACTION(Res.string.route_new_transaction),
    EDIT_TRANSACTION(Res.string.route_edit_transaction),
    CHOOSE_PAYEE(Res.string.route_choose_payee),
    MANAGE_PAYEES(Res.string.route_manage_payees),
    CHOOSE_CATEGORY(Res.string.route_choose_category),
    SYNC_CENTER(Res.string.route_sync_center),
    PENDING_CHANGES(Res.string.route_pending_changes),
    CONFLICT_INBOX(Res.string.route_conflict_inbox),
    CONFLICT_REVIEW(Res.string.route_conflict_review),
    UNCERTAIN_WRITE(Res.string.route_uncertain_write),
    SETTINGS(Res.string.route_settings),
    APPEARANCE(Res.string.route_appearance),
    BUDGET_PREFERENCES(Res.string.route_budget_preferences),
    SYNC_PREFERENCES(Res.string.route_sync_preferences),
    SERVER_DEVICE(Res.string.route_server_device),
    SECURITY_PRIVACY(Res.string.route_security_privacy),
    PLANNING_RECOVERY_KEY(Res.string.route_planning_recovery_key),
    NOTIFICATIONS(Res.string.route_notifications),
    APP_PERMISSIONS(Res.string.route_app_permissions),
    LOCAL_DATA(Res.string.route_local_data),
    RECEIPT_PHOTOS(Res.string.route_receipt_photos),
    AUTOMATION(Res.string.route_automation),
    CONNECTED_SERVICES(Res.string.route_connected_services),
    WATCH(Res.string.route_watch),
    ABOUT(Res.string.route_about),
    MERCHANT_ICON_LICENSES(Res.string.route_merchant_icon_licenses),
    CHANGE_HISTORY(Res.string.route_change_history),
    DEBT_PAYOFF(Res.string.route_debt_payoff),
    DATA_HEALTH(Res.string.route_data_health),
    REVIEW_TRANSACTIONS(Res.string.route_review_transactions),
    CASH_FLOW(Res.string.route_cash_flow),
    MONTHLY_REVIEW(Res.string.route_monthly_review),
    BANK_CONNECTIONS(Res.string.route_bank_connections),
    RETIREMENT(Res.string.route_retirement),
    REIMBURSEMENTS(Res.string.route_reimbursements),
    RETIREMENT_SETUP(Res.string.route_retirement_setup),
    RRSP_ROOM(Res.string.route_rrsp_room),
    RETIREMENT_MATCH(Res.string.route_retirement_match),
    RETIREMENT_LIMITS(Res.string.route_retirement_limits),
    RESIDENCE(Res.string.route_residence),
    RESIDENCE_PERIOD(Res.string.route_residence_period),
    RELOCATION(Res.string.route_relocation),
    PUBLIC_PENSIONS(Res.string.route_public_pensions),
    WHAT_IF(Res.string.route_what_if),
    EXTRA_MONEY(Res.string.route_extra_money),
    SPENDING_TRENDS(Res.string.route_spending_trends),
    SPENDING_FORECAST(Res.string.route_spending_forecast),
    BILL_CALENDAR(Res.string.route_bill_calendar),
    SUBSCRIPTIONS(Res.string.route_subscriptions),
    GOAL_TIMELINE(Res.string.route_goal_timeline),
    CUSTOM_REPORTS(Res.string.route_custom_reports),
    DASHBOARDS(Res.string.route_dashboards),
    MONEY_FLOW(Res.string.route_money_flow),
    SHARED_BILLS(Res.string.route_shared_bills),
    SHARED_BILL(Res.string.route_shared_bill),
    SHARED_BILL_EDIT(Res.string.route_shared_bill_edit),
    SHARED_BILL_PAYMENT(Res.string.route_shared_bill_payment),
    CUSTOM_REPORT(Res.string.route_custom_report),
    EXPORT(Res.string.route_export),
    EXCHANGE_RATES(Res.string.route_exchange_rates),
    CRYPTO_HOLDINGS(Res.string.route_crypto_holdings),
    HOUSEHOLD(Res.string.route_household),
    HOUSEHOLD_SETUP(Res.string.route_household_setup),
    PAYCHECK_PLANNER(Res.string.route_paycheck_planner),
    TAGS(Res.string.route_tags),
    RETAIL_ORDERS(Res.string.route_retail_orders),
    WHAT_COUNTS(Res.string.route_what_counts),
}

internal fun AppRoute.isBeta(): Boolean = this == AppRoute.RETIREMENT

internal fun AppRoute.isSetupRoute(): Boolean =
    this in
        setOf(
            AppRoute.WELCOME,
            AppRoute.SERVER_ADDRESS,
            AppRoute.SIGN_IN,
            AppRoute.BUDGET_CHOOSER,
            AppRoute.BUDGET_UNLOCK,
            AppRoute.FIRST_SYNC,
            AppRoute.PERMISSIONS,
            AppRoute.PERSONALIZE,
            AppRoute.SETUP_COMPLETE,
        )

/** The payee picker's title: Transfer to while it picks a transfer's destination account. */
internal fun choosePayeeTitle(state: AppState): StringResource =
    if (state.selectedBudgetId.isNotBlank() && state.transactionType == TRANSFER) {
        Res.string.route_transfer_to
    } else {
        AppRoute.CHOOSE_PAYEE.title
    }
