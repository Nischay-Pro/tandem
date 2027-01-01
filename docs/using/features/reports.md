# Reports and dashboards

![Tandem Dashboards, Custom Reports, and Subscriptions screens](../../images/screenshots/features/dashboards-subscriptions-light.webp)

![iPad showing Tandem spending and cash flow reports](../../images/screenshots/ipad-reports-light.webp)

Tandem works out every report on this device from your synced budget, so reports also work offline.

This page covers the built-in reports, Money flow, custom reports and the dashboards from Actual. [Age of Money](age-of-money.md) has its own page. Monthly review, Spending trends, Spending forecast, Cash flow, Bill calendar and Subscriptions are on [Insights](insights.md). Budget checkup has its own page: [Budget checkup](checkup.md).

:::info[On this page]

- [Open Reports](#open-reports) · [Choose a period](#choose-a-period)
- [Built-in reports](#what-the-built-in-reports-count) → [Net worth](#net-worth) · [Income and spending](#income-and-spending) · [Spending by category](#spending-by-category) · [Spending over time](#spending-over-time) · [Budgeted and spent](#budgeted-and-spent)
- [Money flow](#money-flow) · [Custom reports](#custom-reports) · [Dashboards](#dashboards)

:::

## Open Reports

- In **Advanced** mode, tap the **Reports** tab.
- In **Minimal** mode, open the App Menu and tap **Reports**.

If no budget is open, Reports asks you to **Choose budget** first. See [Navigation and layouts](navigation.md#minimal-mode-vs-advanced-mode) for the two modes.

The Reports screen shows, from the top:

1. The period picker.
2. A card with links to **Custom reports**, **Dashboards**, **Money flow**, **Spending trends** and **Spending forecast**. Under **Custom reports** it shows how many you have saved.
3. One card for each of the five built-in reports. Tap a card's title to open the full report.
4. The [Age of Money](age-of-money.md) card: how long your money sits before you spend it.

On a wide screen the cards sit in columns.

## Choose a period

The row of pills at the top picks the period every report on the screen uses, except **Net worth**, which has its own range (see [Net worth](#net-worth)). Reports open on the month you're in today, which follows your **Month starts on** setting, so with **The 25th** they open on November until 24 December. **Year to date** and **All** also end at that month, and in January before the start day **Year to date** is the month still running from December. The **Average** line leaves out the month you're in, even when it began last month.

- **Month**: one month. Use the arrows under the pills (**Previous month** and **Next month**) to step through months.
- **3M**, **6M**, **1Y** and **3Y**: the last 3, 6, 12 or 36 months, ending with the month shown. The arrows move the end month, so you can look at any run of months.
- **All**: everything from your budget's first month to today.
- **Year to date**: from January 1 of this year to today.
- **Last year**: January to December of last year.

**All**, **Year to date** and **Last year** are fixed, so they show their dates without arrows. The full reports use the same period, and Tandem remembers it while the app is open.

## What the built-in reports count

The built-in reports follow the same rules:

- Spending is what you spent in your categories in on-budget accounts, as on Actual's budget. A refund in a category lowers that category's spending. A category with more refunds than spending in the period shows a negative amount in the list and is left out of the chart. The total is the sum of every category, refunds included.
- Hidden categories and categorized transfers to off-budget accounts, such as contributions and loan payments, count as spending. Transfers between on-budget accounts never count.
- A transaction still in a category that was deleted counts nowhere, as on Actual's budget. When you delete a category in Tandem or Actual, its transactions move to the category you choose.
- Income is money into income categories, whether the category or its group is marked as income, plus deposits that have no category. Starting balances never count.
- Uncategorized spending isn't in any spending report. A note under the chart says how many uncategorized payments were left out and their total. Use [Budget checkup](checkup.md#uncategorized) to find and categorize them.
- Periods follow your **Month starts on** setting and stop at today, and opening Activity from a report shows those same days. Amounts in a currency with no exchange rate are left out, and a note says so.
- Split transactions count by their split lines, so each line goes to its own category.

## Spending by category

A ring chart of how much you spent in each category in the period. The summary reads, for example, "You spent $1,250.00 across 12 categories."

- The ring names up to 7 categories. Categories under 4% of the total are grouped into one **Other** slice.
- On the Reports screen, the card lists your 5 biggest categories. When there are more, the rest are added up in an **Other** row that opens the full report.
- In the full report, a legend under the ring gives each slice's share of the total, and the **Details** list shows every category with its amount.

Tap a slice, a legend entry or a row to see that category's transactions for the period in Activity. **Other** isn't a real category, so its slice doesn't open anything.

## Spending over time

A bar for each month's spending in the period. The dashed line, labelled **Average** in the legend, shows your average monthly spending.

The average only counts full months. The current month isn't over yet, so it's left out, and so are months at the start of the period before you recorded anything. If the only month with data is the current one, the summary says how much you've spent so far this month instead.

The **Details** list shows each month's spending. Tap a month to see all of that month's transactions.

## Income and spending

Two bars for each month: **Income** in solid green and **Spending** in hatched red. The summary says whether, over the whole period, you are spending less than you make, more than you make, or as much as you make. It turns green or red to match.

Each row in **Details** shows a month's income, spending, and **Net** (income minus spending). Tap a row or a bar to see that month's transactions.

## Budgeted and spent

For each category, what you budgeted against what you spent over the period, largest spending first. The summary reads, for example, "You spent $900.00 of $1,000.00 budgeted."

- **Budgeted** adds up what you assigned to the category in each month of the period. Money carried over from earlier months isn't included.
- **Spent** is counted the way Actual's budget counts it, the same figure [Spending by category](#spending-by-category) shows: net of refunds, so it can be below zero, and only from on-budget accounts.
- Hidden categories and categories in hidden groups count, as they do in Actual. Income categories are left out.
- A category that spent more than it was budgeted shows **Over budget**.

The card on the Reports screen shows the 5 categories with the most spending. The full report shows them all. Tap a category to see its transactions for the period.

## Net worth

What all your accounts held at the end of each month, split into **Assets** (accounts with a positive balance) and **Debts** (accounts with a negative balance). Net worth is assets minus debts.

Net worth doesn't use the period picker. In the full report, its own pills pick **3M**, **6M**, **1Y**, **3Y** or **All**, always ending with this month. **All** is the default, and the card on the Reports screen uses the same range.

How Tandem works it out:

- Like Actual's net worth report, it adds up every account's transactions to the end of each month. Accounts you've closed since count for the months they were open.
- Months follow your month start setting, so with a month starting on the 25th, each point is the balance on the 24th. The current month stops at today, as in Actual, so a transaction dated later doesn't count yet, while Home and Accounts already count it.
- Accounts in another currency are converted into the budget's currency at the rate for the end of each month. If a currency has no rate, its accounts are left out and a note names it.

Tap a point on the chart to see that month's net worth, assets and debts at the top. The **Monthly history** list shows the same figures for every month. Net worth doesn't open transactions.

## Read and explore the charts

- Tap a bar, point or slice to select it. A label shows its amount. Where it can, the label has **View transactions**, which opens the matching transactions in Activity.
- When a period has more months than fit on the screen, the chart scrolls sideways and starts at the latest month. Touch and hold, then drag, to move the selection from month to month.
- The current month's name is highlighted under the bars.
- Report figures use your budget's number format, decimals and currency symbol, like the rest of the app. The amounts beside the chart are shortened to fit, for example $2.5K or 2,5K €.
- With **Hide amounts** on, every amount and axis label is hidden. See [Privacy mode](../security/privacy-mode.md).
- With a screen reader, each chart reads its title, its summary and every point. Adjust the chart like a slider to move the selection.

On a wide screen, a full report shows the chart and its list side by side.

When a period has nothing to show, the report says **No data for this period**. Tap **Add transaction** to record one. If a report can't load, it says **Couldn’t load this report**. Tap **Try again**.

## Money flow

**Money flow** shows where your income went over the period, as a flow chart. Open it from the **Money flow** link on the Reports screen. It uses the same period as the other reports.

- On the left, each payee your income came from flows into one **Income** node. Pick **Income categories** at the top to start from your income categories instead.
- **Income** splits into your category groups, and each group splits into its categories.
- When you spent less than you earned, the rest flows to **Saved**. When you spent more, an **Overspent** node adds the difference on the income side.
- Above the chart, the totals show your income, your spending, and what you saved or overspent.

It counts money the same way as the built-in reports (see [What the built-in reports count](#what-the-built-in-reports-count)), so periods follow your **Month starts on** setting. To keep the chart readable, small payees and categories are grouped into **Other**, and so are any too small to label. A wide screen shows more of them before grouping.

Every node shows its name and amount. Labels for the first column sit to the left of the chart, labels for the last column to the right, and the rest sit above their nodes, so no label covers a band.

Tap a node or a band to see its amount and its share of the total. Tap it again to clear it. **Other** lists what it includes. Tap **View transactions** to open exactly the transactions that add up to that amount in Activity, including the parts of split transactions:

- A payee, category or group opens the transactions the chart counted for it. **Other** opens those of everything it includes.
- **Income** opens your income for the period. When you spent more than you earned, its node also holds **Overspent**, so use **Income** above the chart.
- A band opens the transactions it carries.

Tap **Income** or **Spent** in the totals above the chart to open those transactions too. **Saved** and **Overspent** aren't transactions, so they have nothing to open. With several currencies, the chart adds up converted amounts, while Activity shows each transaction in its account's currency.

The chart fits the width of the screen. With very large text it can be wider than the screen, so swipe sideways to see all of it. Every node and band can also be read and picked with a screen reader. With [Privacy Mode](../security/privacy-mode.md) on, amounts are hidden, and **Hide names too** hides payee and category names.

## Custom reports

Build your own report when the built-in ones don't answer your question, then save it to come back to.

Open it from the **Custom reports** link on the Reports screen, or from the App Menu (**Custom reports**, "Build and save your own"). The screen lists your **Saved reports**, each with a one-line summary and its current total. Tap **New report** to start one.

### Build a report

The custom reports builder has these controls. They match the options of Actual's custom reports, and a new report starts with Actual's defaults: **Total** mode, a **Bar** graph, **Payment**, **Category**, **Last 6 months** and **Monthly**.

- **Mode**: **Total** shows each group's total for the whole period, and **Time** shows how each group changes from one period to the next. Switching mode swaps **Bar** and **Stacked bar**, and moves a graph the new mode doesn't offer to **Table**, as Actual does.
- **Graph**: in **Total** mode **Table**, **Bar**, **Area** or **Donut**, and in **Time** mode **Table**, **Stacked bar** or **Line**. Each graph offers the options Actual offers with it. **Area** shows the report's total in each period and is grouped by **Interval** only. **Donut** doesn't offer **Net**. **Table** in **Time** mode doesn't offer **Net payment**, **Net deposit** or grouping by **Interval**. Picking a graph resets **Sort by** to that graph's default, and moves a grouping or balance type it doesn't offer to one it does.

- **Show**: Actual's balance types. **Payment** is money out and **Deposit** is money in, each counted in full, so a refund adds to **Deposit** instead of lowering **Payment**. **Net** is deposits minus payments. **Net payment** and **Net deposit** keep only the side of **Net** that each group ends up on. **Budgeted** shows what you budgeted to each expense category. As in Actual, picking **Budgeted** moves the report to **Category** if it was grouped by payee, account or tag, and to **Monthly** if it was split by day or week. As in Actual, its account and payee filters are kept but ignored, since budgeted amounts have no account or payee, and they count again when you pick another balance type.
- **Group by**: **Category**, **Group** (category group), **Category + group**, **Payee**, **Account**, **Tag** or **Interval**. **Category + group** is offered only with the **Donut** graph, as in Actual. **Budgeted** offers only **Category**, **Group**, **Category + group** and **Interval**. By **Tag**, each row is one set of tags from transaction notes, such as "#trip + #food", and money with none of them goes to **Untagged**. As in Actual, only saved, visible tags make rows, so with none saved the report says so and everything is **Untagged**. By **Interval**, each row is one month, or one period of the chosen interval, in date order.
- **Period**: **This week**, **Last week**, **This month**, **Last month**, **Current quarter**, **Previous quarter**, **Last 30 days**, **Last 3 months**, **Last 6 months**, **Last 12 months**, **Year to date**, **Last year**, **Prior year to date**, **All time** or **Custom**. As in Actual, "Last 3 months" means the 3 whole months before this one, plus this month while **Include this month** is on. Weeks, months and quarters run to their last day, so a transaction dated later this month already counts. Weeks start on the first day of the week set in Actual. **Prior year to date** runs from the start of last year to the same date last year, and **All time** from your first transaction to your last. A **Custom** period takes in every whole week, month, quarter or year it touches, by the interval, and exact days with **Daily**, as Actual's custom dates do.
- **Include this month**: shown for every period and on by default, as in Actual. For week and day periods it reads **Include this period**. You can change it only for **Last week**, **Last 3 months**, **Last 6 months** and **Last 12 months**. For other periods it’s greyed out and shows the report’s saved setting. From Actual 27.1, **Last month** is always last month alone, and its switch shows off. Before 27.1, **Last month** still counts the saved setting: on adds this month to last month, off counts last month alone. To change it there, pick **Last 3 months**, change the switch, then pick **Last month** again. For the other periods it has no effect.
- **Custom** adds **From** and **To** date fields. Until both are filled in, the report says "Enter both dates like 2026-01-31."
- **Interval**: **Daily**, **Weekly**, **Monthly**, **Quarterly** or **Yearly**. In **Time** mode, and grouped by **Interval**, the report splits each group's total into one period for each interval. Each interval offers the periods Actual pairs it with, and picking one moves a period it doesn't offer to Actual's default for it. **Quarterly** needs Actual 26.12 or later, so it isn't offered on Actual 26.11. A saved quarterly report opened on Actual 26.11 shows no figures, as Actual 26.11 can't run it, and asks you to pick another interval.
- **Sort by**: **Descending** (the default, largest first), **Ascending**, **Name** or **Budget**, which keeps the budget's own order of categories and groups. As in Actual, it's hidden for the **Area**, **Stacked bar** and **Line** graphs, and grouped by **Interval** for every graph but **Table**. **Table** in **Total** mode starts on **Budget**.
- **Accounts**, **Categories** and **Payees**: tap one to pick which ones the report includes. With none picked, the row says **All accounts**, **All categories** or **All payees**, and everything is included. **Budgeted** shows only **Categories**, and keeps your account and payee picks for later. Grouped by tag, **Tags** picks which tags make up the rows.
- A saved report can pick an account, category or payee that has since been deleted. The filter lists it as deleted, so you can untick it.
- **Match**: shown once two kinds of filter are set, counting the account and payee filters **Budgeted** keeps while it hides them. **All filters** counts money that matches every filter, **Any filter** money that matches at least one.
- **Show empty rows** (off by default) lists groups with nothing in the period too.
- **Show off-budget accounts** (off by default), **Show hidden categories** (on by default) and **Show uncategorized** (on by default) work as in Actual.
- **Trim empty intervals at the start and end** (off by default) leaves out the periods at either end with nothing in them.
- **Show legend** and **Show labels** (both off by default) are kept on this device for each budget and apply to all its custom reports, as in Actual. Picking a graph without a legend or labels turns them off, as Actual does. **Show legend** lists each group's colour under the graph, and **Show labels** writes the figures on it. They're greyed out where a graph has no legend or labels: **Table** has neither, **Area** has no legend and **Line** no labels.
- **Show trend lines** (off by default) is saved with the report and works with the **Line** graph. It draws a dashed straight line through each group's figures, fitted the way Actual fits it.

Custom reports follow the **Month starts on** setting, so "this month" runs from your chosen start day. A **Custom** period, a week or day period, and a **Daily** or **Weekly** interval always use calendar dates. See [Settings reference](settings.md#reports-and-insights).

### What a custom report counts

Custom reports count the way Actual's custom reports do, not the way the budget and the rest of Tandem count totals. The same report gives the same figures in Tandem and in Actual.

- Every transaction in the period counts, including transfers and starting balances. Split parents are left out, and each split line counts on its own.
- Payments are negative and deposits positive, as Actual shows them.
- By category, a categorized transaction in an on-budget account counts in its category. Starting balances count as deposits in **Starting Balances**. The rest go to rows of their own: **Uncategorized**, **Transfers** (transfers between budget accounts, and transfers with no category) and **Off budget**. By group, those three are one row, **Uncategorized and off budget**.
- By payee or account, a transaction with no payee or account isn't in any row.
- Off-budget accounts count only with **Show off-budget accounts** on. **Show uncategorized** off leaves out transactions with no category in budget accounts, transfers included. **Show hidden categories** off leaves out hidden categories and categories in hidden groups.
- **Net payment** and **Net deposit** totals add up each month, or each period with an interval, on its own, as Actual does.
- **Current quarter**, **Previous quarter**, **Last 30 days**, **Year to date**, **Last year** and **Prior year to date** start no earlier than your first transaction. If your first transaction comes after the end of such a period, the report is empty.
- **Budgeted** counts each expense category's budgeted amount for every month in the period. Income categories don't count.
- Rows with the same figure keep the budget's order of categories and groups, as Actual lists them.
- From Actual 26.12, **Show empty rows** leaves out the rows that the other options hide, and categories a **Categories** filter leaves out. On Actual 26.11 it lists every category and own row.
- Amounts in another currency are converted into the budget's currency. If a currency has no exchange rate, a message names it.

### Read the result

The top shows what the report counts and its dates, the total, and how many transactions and groups it covers, for example "42 transactions across 8 categories".

Under it is the graph you picked. As in Actual, the **Bar**, **Donut**, **Stacked bar** and **Line** graphs draw payments upward, and **Area** draws them below zero.

- **Table** in **Total** mode lists every group with its **Count**, **Share** and **Total**, and a **Total** row at the bottom. **Share** is each group's part of the total. It isn't shown for **Net**. By **Category**, each category group is a bold row with its categories under it, as in Actual.
- **Table** in **Time** mode has one column per period, with totals for each group and each period. It scrolls sideways.
- As in Actual, a long table scrolls its rows in its own area, between the header and the **Total** row.
- **Bar** shows a bar for each group from one zero line. Tap a bar to see its amount. With **Show labels**, each bar shows its figure in whole units.
- **Area** shows the report's total in each period. Touch it to read any period. With **Show labels**, each period other than zero shows its figure in whole units.
- **Donut** shows each group's share of the total. As in Actual, the middle shows the first slice's name, amount and share to two decimals. Tap another slice to see its own, and tap the picked slice again to open its transactions in Activity, as Actual does. Activity opens on the report's dates and on all of the report's account, category and payee filters together, even when the report matches any of them. A **Payment** report shows only money out and a **Deposit** report only money in, while the net types show both. When the report hides off-budget accounts or hidden categories, Activity leaves out the off-budget accounts and the categories hidden on their own, and still keeps uncategorized transactions. **Transfers** opens every transfer. **Uncategorized**, **Off budget** and their group have no record of their own, so as in Actual they open the report's transactions without narrowing to the slice. By **Interval**, a slice opens on that interval's own days. By **Tag**, a slice opens the transactions that use exactly its tags out of the report's tags, and **Untagged** the ones using none of them. A slice of a **Budgeted** report opens the budget instead. Hiding amounts hides the shares too. By **Category + group**, the inner ring shows the groups and the outer ring their categories, each in a lighter shade of its group's colour. With **Show labels**, each slice over 5% shows its share, except on a donut 300 points across or smaller, as in Actual.
- **Stacked bar** shows a bar for each period with each group stacked in its colour. Touch it to read every group's figure for one period, with their total. With **Show labels**, each block tall enough shows its figure in whole units.
- **Line** shows a line for each group across the periods. Touch it to read every group's figure for one period, with their total.

If nothing matches, the report says **Nothing matches**. Try a longer period or fewer filters.

### Save, change or delete a report

1. Tap **Save report**.
2. Type a **Name** (up to 60 characters). Tandem suggests one, such as "Payment by category".
3. Tap **Save**.

After you change a saved report, the button reads **Save changes**. When nothing has changed, it reads **Saved**. If you leave with unsaved changes, Tandem asks first.

To delete a report, open it, tap **Delete**, then tap **Delete** again to confirm.

Saved reports are kept with this budget's planning data. They show on your other devices that share planning data, and deleting one removes it there too.

## Dashboards

**Dashboards** shows the dashboards you set up in Actual's reports, card by card. You arrange dashboards and add most cards in Actual. In Tandem you can add and edit [formula cards](#formula-cards). Other cards show but don't change.

Open it from the **Dashboards** link on the Reports screen. If you have more than one dashboard, pick one from the pills at the top. The pills wrap onto more rows, so every dashboard's name shows in full. A dashboard with no cards says **No cards on this dashboard**.

From Actual 27.1, a note or tag filter on a card also reads the note of the split a part belongs to, as Actual does: a part matches when its own note or the split's note does, and **does not contain** leaves it out when either has the text. Also from 27.1, `%` and `?` in **contains** and **does not contain** stand for themselves; before, `%` matches any text and `?` any one character.

### Experimental cards

Some cards need one of Actual's experimental features, which you turn on in Actual's settings under **Experimental features**. From Actual 27.1, Sankey and Monte Carlo cards need none and always show. Actual leaves these cards empty while the feature is off, and so does Tandem: in place of the card, an info box names the feature to turn on. The setting syncs with your budget, so the card shows as soon as you turn the feature on in Actual and sync.

| Card                            | Experimental feature in Actual  |
| ------------------------------- | ------------------------------- |
| Budget analysis                 | **Budget Analysis Report**      |
| Balance forecast                | **Balance Forecast Report**     |
| Formula                         | **Excel formula mode**          |
| Sankey, before Actual 27.1      | **Sankey report**               |
| Monte Carlo, before Actual 27.1 | **Monte Carlo Analysis Report** |

While **Excel formula mode** is off, Tandem also hides **Add formula card**, as Actual can't add formula cards then.

How each kind of card shows:

- Net worth, cash flow, spending and budget analysis cards say **Open it as a Tandem report**. Tap **Open** to see Tandem's [Net worth](#net-worth), [Income and spending](#income-and-spending), [Spending by category](#spending-by-category) or [Budgeted and spent](#budgeted-and-spent) report. Budget analysis cards need Actual's **Budget Analysis Report** feature. See [Experimental cards](#experimental-cards).
- Text cards show their text, or **No text yet** when they're empty.
- Formula cards show their result. See [Formula cards](#formula-cards).
- Sankey cards show their flow chart, drawn the same way as [Money flow](#money-flow). See [Sankey cards](#sankey-cards).
- Summary cards show their total, average or percentage. See [Summary cards](#summary-cards).
- Calendar cards show each day's money in and out. See [Calendar cards](#calendar-cards).
- Age of Money cards show how long your money sits before you spend it. See [Age of Money cards](#age-of-money-cards).
- Crossover cards show how many years until your savings could pay for your monthly expenses. See [Crossover cards](#crossover-cards).
- Monte Carlo cards show the chance a retirement plan's money lasts. See [Monte Carlo cards](#monte-carlo-cards).
- Balance forecast cards show where your balance is heading with your scheduled transactions. See [Balance forecast cards](#balance-forecast-cards).
- Custom report cards show one of Actual's custom reports. Tandem keeps its own [custom reports](#custom-reports) apart from Actual's, so the card says to see it in Actual on the desktop.
- Any other card says "Tandem can’t show this card yet. See it in Actual on the desktop."

## Sankey cards

Sankey cards come from Actual's dashboards. Create and edit them in Actual. Tandem draws each one on your device with the card's own settings and updates it when your transactions change:

- **Spent** cards follow the transactions from payees through income categories and accounts to category groups and categories. **Budgeted** cards follow a month's budget from income to **Available funds**, **Budgeted**, and on to groups and categories, with **To budget**, **Overbudgeted** and money carried between months.
- The card's period, filters, first and last columns, sort order, what goes into **Other**, percentages and grouped accounts all carry over. Tandem only reads these settings and never changes them.
- Under the title, the card shows its months and whether it shows spending or budgeting.
- Like Actual, the card counts whole months, even when its period starts or ends partway through one. The months stay within the ones that have transactions: a period after your latest transaction shows that transaction's month, and one before your first transaction shows the first one. **All time** runs to your latest transaction's month when that's after this one.
- **Spent** cards leave out uncategorized transactions, as Actual does. From Actual 27.1 they also leave out off-budget accounts; before it they count every account. Tandem follows the Actual release your server runs. From Actual 26.12, spending and refunds are added up per payee, so a refund from another payee shows as its own band, and grouped accounts net each category and payee across accounts. On Actual 26.11, each category is added up per account, refunds netted, and grouped accounts keep each account's own total.
- With **Show transfers** on and accounts kept apart, transfers between on-budget accounts show as bands from one account to the next, as in Actual. An account that money is transferred into sits in a column after the account it came from. On Actual 26.11, transfers are netted between each pair of accounts. From Actual 26.12, transfers that go round in a circle cancel out first. A transfer band has **View transactions** when the transfers between its two accounts add up to it, which they don't when a circle of three or more accounts was cancelled out.
- On Actual 26.11, a card whose transfers go round in a circle, such as from Checking to Savings to Card and back to Checking, can't be drawn in Actual. Tandem draws the rest of the card without those transfers and says so on the card.
- A reversed income takes the name of its payee, or of its category when it has none. On Actual 26.11, a category's refunds are named after a payee in the same way. When several payees could give the name, Tandem picks the one Actual's query returns first: the earliest, and on the same day the one entered first. From Actual 27.1, a reversed income with several such names takes its category's name, and income without a payee is drawn as coming from **(No payee)**.
- From Actual 27.1, a card groups nodes under its **Group below** share of their column, 1% unless the card says otherwise, into one **Other** per column when there are two or more; accounts are never grouped by share. A card saved with **No percentage grouping**, or with Actual 26.12's **Show up to: All**, groups none this way. A column with more than eight nodes then gives up its smallest, and **Other** sits at the bottom of its column. Each version of Actual keeps reading its own setting, so a card saved on 26.12 and one saved on 27.1 work on both.
- Before Actual 27.1, a column keeps the card's **Show up to** number of nodes, at most eight, and Tandem also groups very thin ones into **Other** on the dashboard.
- With percentages on, each node shows its share of its column, worked out as Actual does before the card leaves out any columns. A node in the first column counts what flows out of it, and any other node what flows into it. From Actual 26.12, a node nothing flows into counts what flows out of it instead, and accounts share one total even when transfers put them in different columns. On Actual 26.11, a node nothing flows into outside the first column shows 0%, as it does in Actual. From Actual 27.1, an income category counts what it pays into accounts and an account the larger of what flows in and out.

Tap a node or band to see its amount and share, and **View transactions** for the transactions that add up to it, as in [Money flow](#money-flow). An account shows its money **In**, **Out** and **Net**, as in Actual 27.1, also counting the columns the card leaves out. Tap **In** or **Out** to open those transactions. A **Budgeted** card only has transactions for the money received. A card with a filter Tandem can't apply yet says "This card uses a filter Tandem can’t apply yet. See it in Actual."

Before Actual 27.1, Tandem, like Actual, shows Sankey cards only while the **Sankey report** feature is on. See [Experimental cards](#experimental-cards).

## Summary cards

Summary cards come from Actual's dashboards. Create and edit them in Actual. Tandem works out each one on your device with the card's own period and filters, the same way Actual does, and updates it when your transactions change:

- **Sum** adds up the matching transactions, such as total income or total expenses this year.
- **Average per month** divides that total by the months in the period. While the last month is still running, only the days so far count.
- **Average per year** divides it by the years in the period, counted in days.
- **Average per transaction** divides it by the number of matching transactions.
- **Percentage** divides it by the total of the card's second set of filters, over the same period or over all time.

Under the title, the card shows its months. The number shows without a sign: green when it's positive, red when it's negative and grey when it's zero. When amounts are hidden, the number is hidden too. If you gave the card a fixed number size in Actual, Tandem uses it and only makes the number smaller when it wouldn't fit on one line. Otherwise all summary numbers have the same size.

Amounts in accounts with another currency are converted at the rate on each transaction's date. Amounts without a rate are left out, and the card says which currencies need one. A card with a filter Tandem can't apply yet says "This card uses a filter Tandem can’t apply yet. See it in Actual." A percentage with nothing to divide by says **No data for this period**.

## Calendar cards

Calendar cards come from Actual's dashboards. Create and edit them in Actual. Tandem works out each one on your device with the card's own period and filters, the same way Actual does, and updates it when your transactions change:

- Without a saved period, the card shows this month, or up to the month of your latest transaction if that's later.
- Each day has two bars: money in on the left in green and money out on the right in red. A bar's height is that day's share of the month's money in or out, and a day with any shows a faint tint.
- Above the days, the month shows its total money in and out.
- When the card covers more than one month, it opens on the last one. Use the arrows to step through the others.
- Tap a day to see its money in and out and each one's share of the month. Tap it again to hide them.

Transfers count, as they do in Actual. Weeks start on the first day of the week for your language and region. When amounts are hidden, the totals and shares are hidden too.

Amounts in accounts with another currency are converted at the rate on each transaction's date. Amounts without a rate are left out, and the card says which currencies need one. A card with a filter Tandem can't apply yet says "This card uses a filter Tandem can’t apply yet. See it in Actual."

## Age of Money cards

Age of Money cards come from Actual's dashboards. Create and edit them in Actual. Tandem works out each one on your device the same way Actual's card does, and updates it when your transactions change. It's worked out differently from Tandem's own [Age of Money](age-of-money.md) card on the Reports screen, so the two can differ:

- Money coming into your on-budget accounts fills buckets, oldest first. Each payment takes from the oldest money left, and its age is the days since the last bucket it took from.
- The card shows the average age of your last 10 payments in its period, in days: green from 30 days, amber from 14 days and red below that. Under it, the card says whether the age is **Improving**, **Declining** or **Stable**, from the last two points on the line.
- The line shows that average at the end of each month, week or day, as the card is set up in Actual. Weekly and daily lines stop at today. Touch the line to see a point's age. When amounts are hidden, the ages are hidden too, as in Actual.
- Without a saved period, the card covers the last six months.
- Transfers between on-budget accounts don't count, since the money stays in your budget. Transfers to and from off-budget accounts do. When the card filters by account, transfers to or from on-budget accounts the filter leaves out count too.

If some spending had no recorded income left to pay for it, the card says its figure is incomplete. With no payments in the period, it says Age of Money shows once your recorded income covers your recent spending. Amounts in accounts with another currency are converted at the rate on each transaction's date, and the card names any currency without a rate. A card with a filter Tandem can't apply yet says "This card uses a filter Tandem can’t apply yet. See it in Actual."

## Crossover cards

Crossover cards come from Actual's dashboards. Create and edit them in Actual. Tandem works out each one on your device the same way Actual's card does, and updates it when your transactions change:

- Each month, the card adds up your spending in the card's expense categories, refunds netted, and your savings: the balance of the card's accounts at the month's end. Without picked categories, every category that isn't an income category counts, and hidden ones only when the card shows hidden categories. Without picked accounts, every account counts.
- **Monthly investment income** is what the savings would pay each month at the card's safe withdrawal rate, 4% a year unless the card sets another.
- After the last month, the card projects your savings forward with the card's expected monthly contribution added and its estimated return applied. Without an estimated return, the savings grow at the rate they grew over the card's months. Expenses stay flat at the median month with outliers left out, the plain median or the average, as the card is set up in Actual.
- **Target income** is the projected expenses times the card's adjustment. The crossover is the first month the investment income reaches it, marked with a dashed line. The card projects up to 50 years ahead.
- The big number is the years from now until the crossover, as Actual counts them, or **N/A** when there's no crossover within 50 years.
- The card covers every full month up to last month unless the card saves another period. Periods are kept within the months you've recorded, up to last month.

Touch the chart to see a month's investment income, expenses, target income and life savings. Projected months say **(projected)**. When amounts are hidden, the years and the figures are hidden too, as in Actual. Amounts in accounts with another currency are converted by the rate on each transaction's date for expenses and on each month's last day for savings, and the card names any currency without a rate.

## Monte Carlo cards

Monte Carlo cards come from Actual's dashboards. Create and edit the plan in Actual. Tandem runs each one on your device the same way Actual's card does, with the same simulated markets, so both show the same result:

- The plan's pots, spending phases, income, contributions, one-off withdrawals, taxes, fees, spending rule and return model all count as the card saves them.
- A pot linked to an account starts from the account's balance, counting every transaction, and never below zero. When your transactions change, the card runs again.
- The big number is the share of runs whose money lasts to the plan's last age, to one decimal place, with **Success rate to age** under it.
- The chart shows savings by age, in today's money when the plan has inflation: the median run as a line, with the middle half and the middle 80% of runs shaded around it.

Touch the chart to see an age's best 10%, top quartile, median, bottom quartile and worst 10%. When amounts are hidden, the success rate and the savings are hidden too, as in Actual. A pot linked to an account in another currency is converted at today's rate. Without a rate, the pot keeps the balance the plan saved, and the card names the currency. Before Actual 27.1, Tandem, like Actual, shows Monte Carlo cards only while the **Monte Carlo Analysis Report** feature is on. See [Experimental cards](#experimental-cards). Tandem follows the Actual release your server runs: a spending floor higher than a cheaper spending phase lifts that phase's spending on Actual 26.11, and from Actual 26.12 the phase keeps its planned spending.

## Balance forecast cards

Balance forecast cards come from Actual's dashboards. Create and edit them in Actual. Tandem works out each one on your device the same way Actual's card does, and updates it when your transactions, schedules, rules, payees, accounts or categories change, and in a tracking budget when your budget amounts change:

- The card starts from each account's balance and adds your transactions and every upcoming scheduled transaction day by day. A scheduled transaction already paid, up to two days early, doesn't count twice. A schedule paid into another account also adds the matching transaction there.
- Your rules run on each scheduled transaction first, so a rule that sets its category, notes or account counts, as in Actual. A rule that names a payee you don't have uses that name for the forecast, as Actual does, but Tandem doesn't add the payee to your budget.
- Without picked accounts, every account counts, along with schedules that have no account. The card's filters pick the transactions and scheduled transactions that count, and account filters can narrow the accounts too.
- The card covers 12 months from this month unless it saves another range. A card set to start today covers that many months from today.
- In a tracking budget, a card set to forecast from your budget starts from your on-budget balance and adds each month's budgeted income less its budgeted expenses.
- One line shows **Ending** and its date, and **Low** when the lowest point comes earlier. The line turns red below zero. A dashed line marks today. Under the chart, the card says how many scheduled transactions it counted.
- A card that compares lines shows each line's name and where it ends, or **No data**, and draws up to four lines told apart by their dashes.

Touch the chart to see a day's or month's balance on each line. When amounts are hidden, the balances, the ending date and each compared line's name are hidden too, as in Actual. Accounts in another currency are converted by the rate on each day, and the card names any currency without a rate. A card whose filters or rules Tandem can't run yet says so instead of showing a forecast. Like Actual, Tandem shows balance forecast cards only while Actual’s **Balance Forecast Report** feature is on. See [Experimental cards](#experimental-cards). Tandem follows the Actual release your server runs: lines to compare, ranges that start today and a today marker on daily charts come with Actual 26.12, and from 26.12 a schedule counts as paid when any transaction is linked to it, even one the card's filters leave out.

## Formula cards

Formula cards come from Actual's dashboards. Tandem works out each result on your device and updates it when your transactions change. You can create and edit them in Tandem or in Actual. Like Actual, Tandem shows and adds formula cards only while Actual's **Excel formula mode** feature is on. Tandem doesn't change that setting. See [Experimental cards](#experimental-cards).

### Create or edit a formula card

1. Open **Dashboards** and pick the dashboard.
2. Tap **Add formula card** at the bottom, or tap a formula card's **Edit**.
3. Give the card a **Name**, or leave it empty for Actual's default title.
4. Write the **Formula**. It starts with `=`, like a spreadsheet formula. Tap a function under it, such as `SUM` or `QUERY`, to add it where the cursor is.
5. **Preview** shows the result as the card will, and updates as you type.
6. Under **Queries**, add the named queries the formula reads. Type a name and tap **Add query**. Each query starts with no filters and a **Live range** from the first of this month to today, as in Actual. Pick its time frame: **Live range**, **Fixed dates**, **All time**, **Last month**, **Last year**, **Year to date**, **Last year to date**, **This quarter** or **Last quarter**. For a live range or fixed dates, choose the **Start** and **End**. A live range shows the dates it covers today. Tap `QUERY("name")` or `QUERY_COUNT("name")` under a query to use it in the formula.
7. Tap **Save**.

Tandem saves the card in Actual's own format, so Actual shows the same card. A new card goes after the last card on the dashboard, 4 columns wide and 2 rows high, where Actual puts a card you add there. Settings Tandem doesn't edit stay as they were, such as the colour formula, text size and title setting. A query's filters are set in Actual. Tandem keeps them and shows how many there are, and you can choose whether a query with more than one filter must **Match all filters** or **Match any filter**.

Tap **Delete** in the editor to remove a card. After you save or delete, **Undo** takes it back. Each change also shows in [Change history](change-history.md), where you can undo it later. While [Lock editing](../security/app-lock.md#lock-editing-read-only-mode) is on, you can't save or delete.

Tandem can calculate:

- The card's named queries with `QUERY`, `QUERY_COUNT` and `BALANCE_OF`, plus `BUDGET_QUERY`, `QUERY_EXTRACT_TIMEFRAME_START`, `QUERY_EXTRACT_TIMEFRAME_END`, `QUERY_EXTRACT_CATEGORIES` and `INTEGER_TO_AMOUNT`. As in Actual, `BUDGET_QUERY` reads an income category's spent amount as what it received, and counts its budgeted amount, balance and goal as 0, in tracking budgets too. Its `goal` adds up the goal that each category's templates set for each month.
- Common spreadsheet functions: `SUM`, `PRODUCT`, `MIN`, `MAX`, `AVERAGE`, `ABS`, `SQRT`, `POWER`, `MOD`, `SIGN`, `INT`, `PI`, `ROUND`, `ROUNDUP`, `ROUNDDOWN`, `TRUNC`, `IF`, `IFERROR`, `AND`, `OR`, `NOT`, `TRUE`, `FALSE`, `CONCATENATE`, `LEN`, `UPPER`, `LOWER`, `TRIM`, `LEFT`, `RIGHT`, `FIXED`, `FORMATNUMBER` and `FORMATCURRENCY`.
- `REGEXMATCH`, `REGEXEXTRACT` and `REGEXREPLACE`, with a server on Actual 27.1 or newer. Tandem leaves the result to Actual rather than guess when a pattern uses something it doesn't support, such as look-behind or the `u` flag, takes too long, or when `REGEXEXTRACT` finds a list that goes anywhere but `CONCATENATE`.

A number shows as money in the budget's currency. The card keeps the title setting, text size and colour chosen in Actual.

When a card can't show a result, it says why:

- "This formula uses ..., which Tandem can’t calculate yet. See the result in Actual." for a function Tandem doesn't support, such as date or finance functions.
- "This card uses a filter Tandem can’t apply yet. See it in Actual." when a query it reads has a filter Tandem doesn't know, such as one a newer Actual added.
- "Formula error: ..." when the formula can't be worked out.
- "Formula must start with =" when it doesn't.
