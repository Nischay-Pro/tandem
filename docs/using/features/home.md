# Home

Home is the first tab. It shows a few cards about the open budget, picked from your goals, and you choose which ones show and in what order.

![Tandem Home, Personalize Home, Budget Checkup, and Change history screens](../../images/screenshots/features/budgeting-control-light.webp)

## What sits at the top

Two cards always come first when they have something to show:

- **To budget**: for an envelope budget, this month's money left to give a job. It reads **To Budget** with the amount in green, **Overbudgeted** with the amount in red when you've assigned more than you have, or **All money assigned** with no amount. Tap it to open Budget. While there's money to budget, the **Auto-assign** row (**Share out what's left to budget**) opens Auto-assign. It's hidden while the budget is read-only. Tracking budgets don't show this card.
- **Review inbox**: shows when transactions are waiting for a category. It reads how many are **to review**, lists the first three, and **Review** opens the [review queue](review-queue.md). Tap a transaction to open it. This card stays at the top, wherever it sits in **Personalize Home**. Switch it off there to hide it.

If the last sync failed, a **Needs attention** card shows above everything with the reason. Tap it to open the [Sync Center](../sync-center.md). Pull down on Home to sync now.

Home waits up to a second for the budget to load, then shows its cards together so they don't jump around.

## Home sections

Pick which of these show in [Personalize Home](#personalize-home). Each section only shows once it has something to show. A section you haven't set up yet can show a **Set up** card instead (see [below](#set-up-cards)).

### Safe to spend today

What's left across this month's categories, split evenly over the days left in the month, today included. The large number is today's share. Under it, Tandem shows what's left in total and how many days are left, such as `$420.00 left this month · 14 days to go`.

- **What's left** is Actual's total balance for the month: every category's balance added up, the same figure as [You can still spend](budgeting.md#you-can-still-spend) on Budget. Money not yet assigned to a category doesn't count.
- **Per day** is what's left divided by the days left, rounded down. It's the same figure your watch shows.
- **Days to go** follow the **Month starts on** setting, as the reports and forecast do.
- When the categories add up to less than zero, the card shows that amount in red and reads **Over budget this month**.
- It only shows while Budget is on the current month. For a tracking budget, it waits until something is budgeted this month, since without a plan all spending would read as over.

Tap the card to open Budget.

### Spending at a glance

The four spending categories with the most spending this month, largest first. Income categories are left out. Each shows the category's icon and what you've spent, marked **Spent**, and under the name **Left** with what's left in the category or **Over budget by** with how far it's over. With amounts hidden, the second line is left out. **Budget** opens the Budget tab.

### Upcoming schedules

Your next scheduled payments and income from Actual: how many are **scheduled**, then the first three with their dates and amounts. Income shows with a + in the income colour. Tap one to see what you can do with it. Tap the header to fold the card. See [Schedules](schedules.md#schedules-screen).

### Debt overview

Every open account with a negative balance, with what you owe on the right. Under each one, Tandem shows:

- `$1,200.00 available · 40% used` when you've added a credit limit.
- **Estimate**: how many months it takes to pay off at the minimum payment, and the interest you'd pay on the way, once you've added the APR and minimum payment.
- **The minimum doesn't cover the interest** when the minimum payment is too low to ever pay the debt off.
- **Add the APR and minimum payment to estimate payoff** when those are missing.

With amounts hidden, only the APR shows. Tap an account to edit its [terms](credit-cards.md#card-terms). See also [Debt and loan tracking](accounts.md#debt-and-loan-tracking).

### Card payments

Each open credit card, with what you owe on the right and where it stands:

- **Nothing owed**: the card has no balance.
- **Fully covered by your budget**: everything owed was spent from categories that had the money, so it's set aside to pay.
- **carried as debt**: part of the balance is old debt no category covers. Tandem reads this from the card's debt category: whatever that category is short by, up to what you owe.
- **Pick its debt category**: Tandem can't tell covered spending from carried debt. Choose the card's **Debt category** in its [card terms](credit-cards.md#card-terms). A card marked as paid in full each month counts as fully covered without one.
- **Balance owed**: for a tracking budget or an off-budget card, which aren't paid from categories, so only the balance shows.

When the card has an APR, Tandem adds **About** a month's interest: the APR divided by 12, on the carried debt. While a promotional rate lasts, it uses that rate. If Tandem can't tell what's carried, it uses the whole balance.

The card's subtitle adds up all cards: the total carried as debt, or **Every card is covered**. A card in another currency is converted to the budget's currency first. If there's no exchange rate for it yet, Tandem says so. Tap a card to open it.

This follows Actual's way of budgeting for credit cards, and it uses this month's category balances. See [Payment readiness](credit-cards.md#payment-readiness).

When an on-budget card owes something, **Pay a card** at the bottom opens that card with its payment ready to fill in. See [Pay a card](credit-cards.md#pay-a-card).

### Savings goals

Each goal's progress toward its target, with **Add goal** to add one. A goal that isn't linked to a category or account yet shows its target, such as `Target $500.00`, and its target date when it has one. Deleting your last goal turns the card back into its **Set up** card in the same place. See [Goal timeline](goal-timeline.md#how-much-a-goal-has-saved).

### This month

This month's **Income**, **Budgeted** and **Spent**. **Spent** is spending minus refunds. If refunds are more than spending, it shows nothing spent. **Reports** opens the Reports tab.

### Accounts

Every open on-budget account with its balance, and their **Total**. Accounts in other currencies are converted to the budget's currency for the total. If an account's currency has no exchange rate yet, the total leaves it out and a note says which currencies are missing. Tap an account to open it. **Accounts** opens the Accounts tab.

### Budget

For a tracking budget, this month's **Saved**: income received minus what you spent. When you've spent more than came in, it reads **Overspent**. For an envelope budget it shows **To budget**, but it's left out while the To budget card shows at the top. **Open** opens Budget.

### Recent activity

Your four latest transactions, with income in green with a +, as Activity shows them: the payee's icon, the date, note and category, and a transfer marked **Transfer**. A split shows its lines. **See all** opens Activity.

### Net worth

Everything you own minus what you owe, across all open accounts, on-budget and off-budget. Under the total:

- **vs last month**: how much it moved since the end of last month, in green when it went up and red when it went down.
- A line of the last six months' month-end net worth, once there's more than one month. Months follow your month start setting and match the [Net worth report](reports.md#net-worth).
- A note naming any currency with no exchange rate yet, since those accounts are left out of the total.

Tap the card to open the Net worth report. This section shows only in Advanced mode.

### Shared bills

Each shared bill, by name and with the shared bills icon, with who has paid this month: **Everyone has paid**, **Waiting on** and the names still to pay, or **Not due yet**. It also shows how many have paid, such as `1 of 2 paid`. Tap a bill to open it. See [Shared bills](shared-bills.md).

## Set up cards

**Debt overview** and **Savings goals** need details Actual doesn't hold. Until they have something to show, they appear as a card with the section's name and what it's for above **Set up**, laid out like the other sections, when they match a goal you chose or you added them in **Suggested for you**. Once you've arranged Home yourself in **Personalize Home**, they appear whenever they're switched on. A **Set up** card sits in the section's own place, so Home's order stays the same when the section gets something to show or loses it. **Set up** on Savings goals opens a new goal. On Debt overview it opens Accounts.

## Personalize Home

Open **Settings → Personalize Home**, or **Personalize Home** in the App Menu.

1. Drag a section by its handle to move it, or use the handle's move up and move down actions.
2. Switch a section off to hide it from Home.
3. Changes save as you make them.

Under **Suggestions**:

- **Goals and focus** opens [Personalize Tandem](#personalize-tandem) to change your goals.
- **Use the suggested order** goes back to the order your goals suggest and shows every section again. It shows once you've changed the order or hidden something.

In Minimal mode, sections that only show in Advanced mode are marked **Shows in Advanced**.

These choices are kept on this device for each budget, so the people you share a budget with keep their own Home.

## The suggested order

Until you arrange Home yourself, Tandem orders it from your goals:

1. Sections you added in **Suggested for you**.
2. The first section for the goal you focus on.
3. The first section for each of your other goals.
4. The rest of each goal's sections.
5. **Accounts**, **Budget** and **Recent activity**.

Without goals, Home shows **Accounts**, **Budget** and **Recent activity**.

Each goal suggests these sections, first one first:

- **Stay organized**: Review inbox, Upcoming schedules, Accounts, Recent activity, Shared bills.
- **Get control of my spending**: Spending at a glance, This month, Safe to spend today.
- **Pay down debt**: Upcoming schedules, Debt overview, Card payments.
- **Save for something**: Savings goals.
- **Analyze my finances**: This month, Accounts, Net worth.

## Minimal and Advanced on Home

In Advanced mode, every section shows in order. In Minimal mode, the first three sections lead, **Set up** cards included, and the rest sit under **More for you**. When the Review inbox or To budget card shows at the top instead, the next section takes its place. **Net worth** shows only in Advanced mode. See [Minimal mode vs. Advanced mode](navigation.md#minimal-mode-vs-advanced-mode).

## Personalize Tandem

The first time you set up Tandem, it asks **Want Tandem tailored to you?** A budget you open later starts with the choices you already made, and you can change them for that budget. You can run it again from **Personalize Home → Goals and focus**. It has up to five steps:

1. Choose **Personalize Tandem**, or **Just connect to Actual** to start with a simple Home. Tap **Continue**.
2. **What would you like to do with your money?** Pick as many as you like: **Stay organized**, **Get control of my spending**, **Pay down debt**, **Save for something** or **Analyze my finances**.
3. **What should Tandem focus on first?** Shows only when you pick two or more goals. **Recommended** marks **Stay organized** if you picked it, otherwise the first goal in the list.
4. **How much detail would you like?** Choose **Minimal** (**Focused and calm**) or **Advanced** (**Compact and detailed**).
5. **Suggested for you**: the first section for each goal you picked. Tap **Add** on the ones you want first on Home, then **Open Home**.

## Reset personalization

**Settings → Reset personalization** puts Home back to the neutral layout for this budget: **Accounts**, **Budget** and **Recent activity**. Tap **Reset** to confirm, or **Keep my Home**. Your budget data isn't changed.
