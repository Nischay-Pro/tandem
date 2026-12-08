# Reports & dashboards

![Tandem Monthly Review, Spending Trends, Spending Forecast, and Cash Flow screens](../../images/screenshots/features/insights-reports-light.webp)

![Tandem Dashboards, Custom Reports, and Subscriptions screens](../../images/screenshots/features/dashboards-subscriptions-light.webp)

![iPad showing Tandem spending and cash flow reports](../../images/screenshots/ipad-reports-light.webp)

Tandem includes a full suite of local analytics built directly on your synced budget database:

- **Built-in reports**: **Spending by category**, **Spending over time**, **Income and spending**, **Budgeted and spent**, and **Net worth** on the Reports tab, plus a separate **Cash flow** screen.
- **Custom Reports builder**: Build and save your own reports with custom date ranges, grouping, filters, and chart types.
- **Custom Dashboards**: Arrange multiple report cards onto personalized dashboards.
- **Formula cards**: Formula cards from Actual’s dashboards (turned on with Actual’s experimental formula mode) show their result in Tandem, worked out on your device from the card’s named queries with `QUERY`, `QUERY_COUNT`, `BALANCE_OF`, `BUDGET_QUERY` and common spreadsheet functions such as `SUM`, `IF` and `ROUND`. A card that uses a function Tandem can’t calculate yet, such as date or finance functions, says which one instead of showing a number. Create and edit formula cards in Actual.
- **Monthly review**: A guided end-of-month recap comparing income, spending, savings rate, and top category changes.
- **Spending trends & Spending forecast**: Track category trends over time and project where this month’s spending is headed based on your current pace.
- **Bill calendar**: A calendar view of every scheduled bill and credit card due date across the month.
- **Subscriptions**: Automatically surfaces recurring subscriptions and their monthly and annual cost, and lists price increases first with the old price and what the rise costs a year. Changes under 2% (such as exchange rates) are ignored.
- **Budget checkup**: A checklist of bookkeeping problems worth a look. See [below](#budget-checkup).

## Budget checkup

Open **Budget checkup** from the App Menu. It checks the open budget without changing anything, and lists:

- **Uncategorized**: on-budget transactions that don't count toward any category yet.
- **Possible duplicates**: transactions with the same account, date, payee and amount. Tap **Delete this copy**, or **Not a duplicate** to stop listing them.
- **Dated in the future**: transactions dated after today that aren't from a schedule, so they may be typos.
- **Uncleared for over a month**: check them against your bank and clear them.
- **Accounts to reconcile**: open accounts with no reconciliation in the last 60 days.
- **Without a payee**: adding a payee helps rules and reports.
- **Unused payees**: payees no transaction or rule uses. Tap **Delete payee**, or **Ignore** to stop listing one.
- **Rules to check**: rules that won't work as written, such as one that points to something deleted or never runs, and rules that may not do what you meant, such as duplicates. Some offer a fix, like **Keep one rule** or **Merge into one rule**.

When nothing needs attention, it shows **All clear**.
