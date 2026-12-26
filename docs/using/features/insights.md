# Insights

![Tandem Monthly Review, Spending Trends, Spending Forecast, and Cash Flow screens](../../images/screenshots/features/insights-reports-light.webp)

![The opening page of Your year with Tandem, with the recap year, story progress line, and annual money summary](../../images/screenshots/pages/page-year-review-light.webp)

Insights are screens that look back at a month, compare it with earlier ones, or look ahead. Tandem works them all out on this device from your synced budget.

Open each one from the App Menu:

- **Year in review**: A local year-by-year recap of income, category spending, payees, and a few standout moments.
- **Monthly review**: How this month went.
- **Spending trends**: Compared with past months.
- **Spending forecast**: Where this month lands.
- **Subscriptions**: What repeats and what it costs.
- **Cash flow**: Your balance ahead.
- **Bill calendar**: Bills and paydays by day.

**Spending trends** and **Spending forecast** are also linked from the [Reports](reports.md) screen.

With **Hide amounts** on, amounts are hidden. See [Privacy mode](../security/privacy-mode.md).

## Year in review

Open **Year in review** from the App Menu or the Reports screen. A year's recap unlocks on December 1, and stays available after that. Before December 1, earlier recaps remain selectable and Tandem shows how many days remain until the current year's recap opens. The year picker starts with the five most recent years; **All _n_ years** reveals older ones. It never offers a future year.

The recap is a scrollable story, from **Where it started** through the year’s money, monthly rhythm, balance changes, spending details, and a closing **Next stop** chapter. A moving marker follows your place in the story. Section titles are headings for screen readers, and each monthly bar announces its month and amount. With enlarged text, totals and detail rows reflow and the monthly chart becomes a readable list. The story also stays scrollable on a small foldable cover display.

It shows money in, category spending after refunds, what remained after spending, monthly spending, net-worth movement, the biggest categories and payees, the largest purchase, the most expensive day, and a comparison with the year before. For an unfinished year, the comparison uses the same dates from the previous year. A short optional prompt lets you pick whether debt payoff, investing and bucketing, or expense optimization sounds most like you; Tandem does not guess a financial persona.

Tandem also shows account balance changes for brokerage and investment, retirement, crypto, and debt accounts when those classes are included in **What counts in totals**. This is ledger movement, not investment performance; the recap does not invent historical market prices. A separate **Tandem plans, today** card summarizes current savings goals, debt payoff estimates from entered APRs and minimums, retirement setup, and saved brokerage or crypto holding values. Those are today's settings and saved prices, not historical snapshots.

The **Year in review** notification is its own setting under Settings → Notifications. When enabled, Tandem posts a dismissible reminder on the first app open during December, once per budget each year. Tapping it opens the recap.

It uses Tandem's report counting rules: income categories and uncategorized deposits count as income; spending is net of refunds; transfers between on-budget accounts and uncategorized outflows are left out; and split transactions count by their category lines. Categorized transfers to off-budget accounts count as spending when the budget's report settings include them. Amounts and names follow [Privacy mode](../security/privacy-mode.md). Everything is calculated on this device from the synced budget.

## Monthly review

A look back at one month: what came in, what went out, where it went, and the biggest purchases. It covers the month you have selected on the Budget tab, following your **Month starts on** setting. For the current budget month it counts the month you're in today, which with a payday start can have begun last month, and the headline names that month (see [Reports and insights](settings.md#reports-and-insights)). It counts the way the [reports](reports.md#what-the-built-in-reports-count) do: transfers between budget accounts are left out, and categorized transfers to off-budget accounts count as spending. A note says how many uncategorized payments aren't counted.

- The headline reads "_Month_ in review" and then **Saved** with the amount, or **Spent ... more than earned**.
- **Money in**: what came into income categories this month, plus deposits that have no category yet. Starting balances aren't counted. Under it, the number of deposits.
- **Money out**: the month's spending across all non-income categories. Refunds lower it. Under it, the number of purchases.
- A warning names up to three categories that are overspent, meaning their balance is below zero.
- **Where it went**: your 6 biggest spending categories, each with a bar against the largest. A red bar means the category is overspent. Under each, what you budgeted this month, or **Nothing budgeted**. Tap a category to see its transactions.
- **Biggest purchases**: the month's 5 largest purchases in your categories, with payee, category and date. Transfers between your budget accounts never show here.

If nothing has been recorded for the month, it says **Nothing recorded this month yet**.

## Spending trends

Spending in each category this month against an earlier baseline, with the biggest changes first.

1. Pick the month on the Budget tab.
2. Open **Spending trends**.
3. Pick what to compare with: **Last month**, **3-month average** or **6-month average**.

The top shows **Spent in** the month, the total, and how it compares, for example "$120.00 more than last month". Amounts show their cents smaller, as elsewhere in the app.

**By category** lists each category with this month's spending, the baseline amount ("... last month" or "... on average"), and a badge:

- An up arrow and a percentage (shown in red) when spending went up.
- A down arrow and a percentage (shown in green) when it went down.
- **About the same** when the change is within 5%.
- **New** when there was nothing in that category in the baseline.

Tap a category to see its transactions.

How it's counted:

- Spending is what you spent in your categories in on-budget accounts, minus refunds, as on Actual's budget. Hidden categories and categorized transfers to off-budget accounts, such as contributions and loan payments, count. Spending with no category, transfers between budget accounts and income don't.
- While the month isn't over, both sides are counted only up to today's day of the month, so a half-finished month is compared fairly. A note says which day.
- An average covers only months since you started recording. With less history, the label changes to match, for example "your 2-month average".
- Months follow the **Month starts on** setting. See [Settings reference](settings.md#reports-and-insights).

With no earlier month to compare with, it says **Not enough history yet**. With no spending at all, it says **No spending to compare**.

## Spending forecast

Where this month's spending is likely to land, in total and per category, and which budgets look set to run out.

The forecast only looks ahead from today, so it works for Actual's current budget month, counting the month you're in today. If another month is selected, it says **Forecasts look ahead from today**. Tap **Show this month** to switch.

The top shows the projected total for the month, then how much you've spent so far and how many days are left, today included. When you have budgeted categories, a bar compares what those categories are projected to spend with what they have, with a marker at what you assigned this month. Months follow the **Month starts on** setting.

A category's budget here is what it had to spend this month: what you budgeted plus anything carried over from last month. A category with nothing to spend is projected but never flagged.

### How the forecast works

For each category:

- **From history**: Tandem looks at up to 6 earlier months, starting from when the category was first used. It finds how much you usually spend after this day of the month, then scales that by your pace. Your pace is what you've spent so far compared with what you usually had spent by this day. The pace is kept between half and double, so one unusual purchase doesn't swing the forecast too far.
- **From this month's pace**: with no history yet, spending so far is stretched evenly over the whole month.
- If you usually spend nothing in the category by this day, the forecast is your usual full month, or what you've spent if that's more.
- A forecast is never lower than what you've already spent.

Each row in **By category** shows the projected amount, a bar of what you've spent with a marker at the budget, and a line such as "$80.00 spent of $200.00 · from 6 months of history". The second amount is what the category had to spend this month, not what's left, so it can differ from what the Budget screen shows as available. A category with nothing budgeted reads "$80.00 spent · Nothing budgeted". When overspending carried over from last month uses up everything you budgeted, the row shows both, such as "$80.00 spent · $200.00 budgeted, less $300.00 overspent last month".

### Heads up

**Heads up** lists the categories that may overspend, those already over first, then by the day they could run out:

- "... is already ... over budget" when spending has passed the budget.
- "At this pace, ... could run out around _date_, _n_ days early and end ... over." Tandem spreads the projected spending evenly over the days left to find the day the budget runs out.
- "... could end ... over budget" in other cases.

When every budgeted category is on track, it says "Every budgeted category is on pace to stay within its budget."

The forecast uses calendar months and leaves out off-budget accounts, transfers and income. It's a guide, not a promise.

## Cash flow

Your on-budget balance projected day by day from today, using your schedules. It warns before the balance dips below zero.

1. Open **Cash flow**.
2. Pick how far ahead to look: **30 days**, **60 days** (the default) or **90 days**.
3. Touch and drag along the chart to read the balance on any day.

The top shows the projected balance at the end of the period, or on the day you touch. Under it, "Today ... across _n_ on-budget accounts" shows the starting point.

How it's worked out:

- As in Actual's forecast, it starts from the total balance of your open on-budget accounts at the end of today, and adds transactions already entered for later days on their dates. Home's total already counts those, so the two can differ.
- Each scheduled transaction is added on the days it falls, using Actual's repeat rules.
- A schedule with an amount range uses the middle of the range.
- A transfer between two on-budget accounts doesn't change the total, so it's left out. A transfer to or from an off-budget account counts as money out or in.
- Amounts in another currency are converted into the budget's currency. If an account has no exchange rate, it's left out of today's balance and a message asks you to add one.
- Only schedules are counted here. Everyday spending that isn't scheduled is in [Months ahead](#months-ahead).

If the balance goes below zero, a warning says "Your balance dips to ... on _date_."

**Coming up** lists up to 40 scheduled transactions in the period. A schedule whose due date has passed without being posted is marked **Overdue** and counted today. Tap an overdue one to post or skip it. See [Schedules](schedules.md#post-skip-complete-edit-or-delete).

With no schedules in the period, it says **No scheduled transactions**. Add schedules for bills and paychecks to see where your balance is heading.

## Months ahead

**Months ahead** sits below the Cash flow chart. It looks further out and adds the spending and income your schedules don't cover.

Pick **3 months**, **6 months** (the default), **12 months** or **24 months**. The headline shows the expected balance at the end, or on the day you touch, and "Likely between ... and ...".

How it's worked out:

- **Expected**: today's on-budget balance, plus your schedules on their days, plus your usual unscheduled money spread evenly over the days.
- Your usual unscheduled money comes from the last 6 full months: how much your on-budget balance changed each month, on average, minus what your schedules account for in an average month. Starting balances aren't counted.
- **Likely range**: how far recent months strayed from that average. It holds about 8 in 10 outcomes if months vary like recent ones. It widens the further ahead you look.

The note under the chart changes with your history:

- With no full month of history yet, only schedules are projected.
- With one full month, there's no likely range yet. It appears once there are two.

If the expected line goes below zero, a warning says when. If only the low end of the range does, a note says your balance could fall that low in a lean stretch.

## Bill calendar

A month calendar of your scheduled bills and income.

- Use **Previous month** and **Next month** to change months.
- Under the month, a line totals the month, for example "$1,200.00 in bills · $3,000.00 coming in". It only counts money moving in or out of your open on-budget accounts.
- Each day shows up to three dots: a filled red dot for a bill and an outlined green dot for money coming in.
- Tap a day to list what's scheduled on it. Income shows with a + in green, the way Activity shows it. In the current month, today is picked to start with. In other months the list shows the whole month until you pick a day.

The calendar shows schedules only. A schedule with an amount range shows the middle of the range. With no schedules in the budget, it says **No schedules yet**. Schedules come from Actual. See [Schedules](schedules.md).

## Subscriptions

Charges that repeat, what they cost, and which went up or stopped. Tandem finds them in your transactions on this device. You don't need to set anything up.

The top shows what your active subscriptions cost in an average month, and "_n_ active · ... a year".

How Tandem finds a subscription:

- The same payee charged you at least three times, in any account. Transfers don't count.
- The usual gap between charges is about a week (6 to 8 days), a month (26 to 35 days), a quarter (84 to 98 days) or a year (350 to 380 days). At least two in three gaps must fit.
- Each charge is between three quarters and double the one before, so it's the same kind of payment.

The lists:

- **Price increases**: the price went up by 2% or more on one of the last two charges. Smaller changes, such as exchange rates, are ignored. Each row reads, for example, "Up from $15.49 · +16% · +$30.00 a year". With **Hide amounts** on, it only shows the percentage.
- **Active**: each subscription with how often it charges (**Weekly**, **Monthly**, **Every 3 months** or **Yearly**), when the next charge is likely, and **scheduled** when the payee already has a schedule.
- **Stopped**: no charge for more than one and a half times the usual gap, so it may have been cancelled. Each row shows when it was last charged.

Amounts are the latest charge. The monthly total spreads weekly, quarterly and yearly charges across months.

If nothing qualifies, it says **No subscriptions found**.

You can get a notification when a subscription's price goes up. See [Appearance and alerts](appearance.md).
