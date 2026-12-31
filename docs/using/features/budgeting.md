# Budgeting

![Android tablet showing the two-pane monthly budget grid and category details](../../images/screenshots/tablet-budget-light.webp)

Tandem supports both budgeting styles available in Actual Budget and calculates every month's numbers locally on this device, the same way Actual does.

:::info[On this page]

- [The Budget screen](#the-budget-screen) → month picker, alerts, and layout
- [Envelope budgeting](#envelope-budgeting) vs. [Tracking budgeting](#tracking-budgeting)
- [Copy last month](#copy-last-month) · [Plan templates](#plan-templates) · [Budget view options](#budget-view-options)
- [Months side by side](#months-side-by-side) on wide screens

:::

## The Budget screen

Budget shows one month at a time. Tap the month in the header to open **Choose month**: step through years with the arrows and tap a month. Pull down to sync.

From top to bottom, the screen shows:

- Alerts when something needs you: **Sign in to sync** if your session ended, a notice when your Actual server's version is no longer supported or soon won't be, and **Needs review**, **Rejected** or unconfirmed changes from [syncing](../offline-sync-and-conflicts.md). Tap the alert's button to deal with it.
- **Getting started**: three tips for a new budget. Tap **Got it** to hide it.
- **Copy last month** and **Plan templates**. See [Copy last month](#copy-last-month) and [Plan templates](#plan-templates).
- The month summary. See [Envelope budgeting](#envelope-budgeting) and [Tracking budgeting](#tracking-budgeting).
- **Month note**: plans or reminders for the month. Actual keeps it as the month's note, so it syncs.
- **Essentials**: the categories you added to Essentials. See [Categories](categories.md#essentials).
- **Months side by side**, on wide windows. See [Months side by side](#months-side-by-side).
- Your category groups and their categories. Tap a group's name to open it, or its arrow to collapse it. Tap a category to open it. See [Categories](categories.md). Under each name, the amounts such as **Assigned** and **Spent** wrap onto a new line whole when the text is large.
- Upcoming schedules, and **Recent activity** with your latest three transactions.

If the month has no budget yet, Budget shows **No plan for this month**. Sync a month that exists in Actual, or pick another month.

Use **Add group** at the bottom to create a category group, and **Add transaction** for a new transaction. Once you scroll, both shrink to their icons. On a narrow screen or with large text, **Add group** shows only its icon. In a short window, such as a phone on its side, **Add group** comes right after the last category group instead of floating; upcoming bills and recent activity follow it.

A small sync icon next to an amount means the change is saved on this device and **Waiting to sync**. When you change an amount, move money or hold money, Tandem shows a notice with a button to undo it. Undoing a change that hasn't synced yet takes it back without sending anything.

A transaction waiting to sync already counts, as Actual will count it once it syncs: in its category's spending and balance, the month's totals, and later months' rollover, overspending and To Budget. Edits to its amount, date, category or account, deletes, splits and transfers count the same way, and a transaction in an off-budget account doesn't count. A change with an unknown status, or one that needs review, isn't counted until it's resolved, as Actual may already have it.

In [read-only mode](../security/app-lock.md#lock-editing-read-only-mode), you can look at everything but can't change amounts.

## Envelope budgeting

In **Envelope** mode, every unit of income is given to a category before you spend it. What you don't spend stays in the category.

### The month summary

The **summary** card for the month shows how much money still needs a job:

- **To Budget**, in green: money you haven't assigned yet.
- **Overbudgeted**, in red: you assigned more than you have. The amount shows how much too much.
- **All money assigned**: exactly zero is left.

Open the card to see more rows:

- **Auto-assign**: shares out what's left to budget. Shows only while there's money to budget. See [Auto-assign](#auto-assign).
- **Hold for next month**: what you've set aside for next month, by hand or through income categories that hold their income, as Actual shows it. It reads **Held for next month** while income categories hold money. Tap it to change it. See [Hold for next month](#hold-for-next-month).
- **You can still spend**: shown for the current month only. See [You can still spend](#you-can-still-spend).

### How To budget is worked out

To budget follows Actual's sum:

**Available** − **Overspent last month** − **Budgeted** − **Held** = **To budget**

- **Available**: income received this month, plus what was left to budget last month, plus anything held last month for this month.
- **Overspent last month**: the total that categories went below zero last month, for categories that don't roll overspending over. That money has to come from this month.
- **Budgeted**: the total assigned to all spending categories this month.
- **Held**: money held for next month.

When [Months side by side](#months-side-by-side) is on, Tandem writes this sum out for the selected month, with real amounts, under the switch. **Overspent last month** and **Held** are left out when they're zero. If you've taken back more than you assigned, **Budgeted** is added with a plus instead of showing two minus signs, as in Actual.

### Assign money

1. Tap a category, then tap **Assigned** under **This month**.
2. Type the amount on the keypad (the decimal key makes the digits whole units), or tap a quick amount:
   - **Same as last month**: what the category had assigned last month.
   - **Last month's spending**: what it spent last month.
   - **Cover overspending**: enough to bring a negative balance back to zero.
   - **All of To budget**: the category's current amount plus everything left to budget.
3. **To budget left** shows what would be left to budget. It turns red below zero.
4. Tap **Save**.

Quick amounts only show when they apply. For example, **Cover overspending** shows only for an overspent category.

On a wide window, you can also type amounts straight into the [budget grid](#months-side-by-side).

### Move money

Move money changes two categories in the same month at once, without going through To budget. It works between spending categories.

1. Open a spending category and tap **Move money** under **This month**.
2. Tap **From** and **To** to pick each side. Each list starts with **To budget**, then every category under its group with what it has available.
3. Enter an **Amount**, or tap **Move all** to move everything the **From** category has.
4. Tap **Move money**.

Tandem fills the sheet in for you. If the category is overspent, it moves money in from the category with the most left, up to what covers the overspending. Otherwise it moves this category's money to the most overspent category, up to what covers it.

Moving from or to **To budget** only changes the category's assigned amount. Like Actual, a move out of **To budget** moves no more than it has available. If you enter more, the sheet tells you how much will move, and the budget and the undo notice show that amount. When **To budget** has nothing left, the sheet says so and nothing moves.

Like Actual, a move out of a category, into another category or into **To budget**, adds a line to the selected month's note, such as "- Reassigned $136.00 from Household → Car maintenance on December 15" or "- Reassigned $20.00 from Groceries → To Budget on December 15". The amount uses the budget's currency and number format, like the rest of the app, and always shows every decimal, even when the app hides decimals. A move out of **To budget** adds no line, as in Actual. **Undo** on the notice puts each category back to exactly what it had assigned before and takes the move's line back out of the note. It works even if the category the money went to has spent some of it since, so it no longer has that much available.

### Hold for next month

Holding takes money out of this month's To budget and adds it to next month's.

1. Open the month summary and tap **Hold for next month**.
2. The sheet starts with all of To budget. Change it with the keypad. You can use `+`, `−`, `×` and `÷`.
3. Tap **Hold amount**.

As in Actual, a hold takes no more than what's left to budget. If you enter more, the sheet tells you how much will be held. Holding again adds to what's already held. **Release all** puts everything you held by hand back into To budget. While changes wait to sync, a hold or a move out of To budget comes to what To budget had at that point in the order you made them, as Actual applies them. If the month is overbudgeted, Tandem asks you to move money back, or to release the hold to cover it.

While income categories set to **Hold for next month** hold money, you can't hold more by hand, as in Actual. The sheet offers **Disable current auto hold** instead, which stops every income category holding its money in this month only. Later months keep holding. If you had already held money by hand, it offers **Release all**.

### Auto-assign

Auto-assign shares out what's left to budget this month. Pick a rule:

- **Cover overspending**: bring categories that are below zero back to zero.
- **Spent last month**: give each category what it spent last month.
- **3-month average spent**: give each category its average monthly spending over the three months before, as far as this device has them.
- **Assigned last month**: match what each category was given last month.

Auto-assign only adds money. A category that already has as much as the rule asks for is left alone. The biggest needs are filled first, and it never assigns more than is left to budget. Tandem lists every change and how much is left before anything is saved, counting changes still waiting to sync, including the averages and last month's figures some rules use. Tap **Assign** and the total to save them all as one change.

To budget from your goal templates instead, see [Goal templates](goal-templates.md).

### You can still spend

For the current month, **You can still spend** is Actual's total balance for the month: every category's balance added up, so overspending lowers it and it can go below zero. Home's [Safe to spend today](home.md#safe-to-spend-today) and your watch show the same figure. Below zero, the row reads **Over budget this month** in red, without a daily share. Underneath:

- **About X a day**: that total divided by the days left in the month, counting today. The days follow the **Month starts on** setting: with **The 25th**, on 21 December they run to 24 December. Category insights, Home, the forecast and your watch count the same days.
- **X of bills still due**: the scheduled payments still due from today to the end of the month, and how much of that is overdue. For a schedule with an amount range, the larger payment counts. This is for your information: it isn't taken off the total.

### Rollover

In an envelope budget, money left in a category always rolls into next month.

Overspending is different. By default, a category's overspending comes out of next month's To budget, as **Overspent last month**, and the category starts next month at zero. Turn on **Roll overspending into next month** on a category's page to keep the shortfall in the category instead. Its next month then starts below zero, and To budget isn't touched.

The switch applies from the month you change it in and every month after.

On an income category the switch is called **Hold for next month** instead. It holds that category's income for next month automatically, as Actual does, unless you set a hold yourself. Turning it on releases what you held by hand that month, as in Actual.

## Tracking budgeting

If your Actual budget uses **Tracking** mode, each category gets a monthly plan instead of money. There's no To budget, holding or moving money, and income categories get an expected amount.

The month summary shows:

- **Projected savings**, for the current month and later ones: expected income minus what you budgeted. As in Actual, it heads the summary for these months, and past months are headed by what was saved.
- **Income**: what income categories received, against what they expected. As in Actual, both count the income group even when it's hidden, and leave out hidden income categories. Expected income already counts changes waiting to sync: deleted income categories and groups drop out, and categories moved into or out of the income group join or leave it with their plans.
- **Spending**: what spending categories spent, against what they budgeted. The bar turns red once spending is over the plan.
- **Saved**: income received minus spending. It reads **Overspent** if spending was more than income. Under it, Tandem compares it with your plan, which is expected income minus what you budgeted: **on plan**, **ahead** or **behind**, and by how much.
- **Over budget**: how many spending categories have gone below zero, and by how much in total.
- **You can still spend**, as for [envelope budgets](#you-can-still-spend), using each category's remaining amount.

Like Actual, these figures leave out hidden categories and the spending groups you've hidden.

With [Months side by side](#months-side-by-side) on, Tandem writes the month out as **Income** − **Spent** = **Saved**. If refunds were bigger than spending, it shows **Income** + **Refunds** instead.

### Rollover in tracking budgets

Without rollover, each month starts from its own plan. Turn on **Roll the balance into next month** on a category's page and what's left over, or overspent, carries into next month's balance for that category. The switch applies from that month on.

## Switch budget type

To switch a budget between envelope and tracking:

1. Open **Settings → Budget preferences → Budget type**.
2. Tap **Envelope** or **Tracking**.
3. Tandem says what changes. Tap **Switch**, or keep the type you have.

Your amounts for the other type are kept and come back if you switch again. See also [Settings reference](settings.md#budget-preferences).

## Copy last month

**Copy last month** replaces this month's budgeted amounts with last month's. A category with no amount set last month keeps its own, and hidden categories are left alone. Tandem asks first and says how many categories change and what this month's budgeted total goes from and to, counting changes still waiting to sync in both months. While the copy itself waits to sync, the budget, widgets and watch already show the copied amounts. You can undo it from [Change history](change-history.md). Tap **Copy**.

Hidden categories are skipped. In an envelope budget, income categories are skipped too.

## Plan templates

Tap **Plan templates** on Budget to open a sheet with two tools.

**Templates in category notes** applies the goal templates written in your category notes to the whole month. See [Goal templates](goal-templates.md#apply-templates-to-the-whole-month).

Saved plans let you reuse a whole month's amounts:

1. Type a **Template name**.
2. Tap the save button, such as **Save June 2027 plan**. Tandem saves every category's amount this month.
3. Later, open any month and tap **Apply** on a saved plan. If this would change amounts you've already set, Tandem asks first: tap **Replace amounts** or **Keep amounts**.

Saved plans are kept on this device, for this budget only. A plan can hold up to 500 categories, and Tandem keeps up to 40 plans. Saving with a name you've used replaces that plan. A plan can't be applied if one of its categories has been hidden or deleted since. Use the delete button next to a plan to remove it.

## Months side by side

On a wide window, such as a tablet or a large desktop-size window, Budget can show several months at once as a grid: as many as fit, up to six. **Months side by side** turns it on or off. Turn it off to reorder groups and categories.

- Each month's header shows its name, **To budget**, and for the current month a bar showing how far through the month today is, counting the same days as **About X a day**. Tap a header to select that month.
- Choose what each cell shows: **All**, **Budgeted**, **Spent** or **Balance**.
- Each cell has a thin bar for how much of the category's money is spent, carryover included. It's green while under, amber from 90% and red once the category is overspent.
- Income categories aren't in the grid. Tap them to open them.

### Edit amounts in the grid

Tap a cell, or press `Enter`, to type a new budgeted amount. You can type a sum such as `120+35`, `3*40` or `(100-20)/2`. An amount that doesn't add up turns the field red. `Enter`, `Tab` and the arrow keys save and move on. `Esc` drops the change.

Hold `Shift` with the arrows to select several cells. Moving past the first or last month slides the months along. For every key, see [Hardware keyboard shortcuts](navigation.md#hardware-keyboard-shortcuts-and-ipad-menu-bar).

Right-click or long-press a cell for the same changes. They apply to every selected cell:

- **Edit amount**: start typing in the cell.
- **Copy last month**: each cell gets what its category had budgeted the month before.
- **Budget what was spent**: each cell gets what its category spent in that month.
- **Set to zero**: clear the budgeted amounts.
- **Fill…**: open the fill sheet below.
- **Cover overspending**: for an overspent category, open **Move money** ready to cover it. Envelope budgets only.
- **Move money**: open **Move money** for the category. Envelope budgets only.
- **Open category**.

With a keyboard you can also:

- **Fill down**: copy the top row of the selection into the rows below. With one row selected, copy the row above into it.
- **Fill right**: copy the first month of the selection into the months after it. With one month selected, copy the month before into it.
- **Copy** and **Paste**: amounts copy as tab-separated text, so you can paste blocks to and from a spreadsheet. One copied value fills the whole selection. If any value can't be read as an amount, nothing is pasted.
- **Undo** and **Redo**: the last 50 grid changes.

### Fill several cells

**Fill…** opens a sheet titled with how many cells it fills. Pick how to fill them:

- **Amount**: the amount you type. Negative amounts become zero.
- **Change by %**: the current budgeted amount, changed by **Adjust by %**.
- **Last year**: what the category budgeted in the same month a year earlier.
- **3-month avg**, **6-month avg** or **12-month avg**: the category's average spending over the months before each cell's month, worked out as Actual does. For this month or a later one, the average covers the months before this month. A month without spending counts as nothing, months before the category was first budgeted or spent in are left out, refunds count against spending, and the result is rounded to the nearest cent. When refunds outweigh spending, the average is below zero, as in Actual. Changes still waiting to sync count. One difference: Actual also starts from a month where the category's budget was set to zero, which Tandem can't see, so Tandem may average fewer months.

Every fill except **Amount** can be moved up or down with **Adjust by %**, such as `10` or `-5`. Results below zero become zero, except averages.

The sheet lists every cell as category, month and its current amount, with the new amount filled in. Change any of them by hand. Leave one blank to keep it **Unchanged**. A **Last year** cell with nothing a year earlier stays unchanged too. Tap **Fill** to save. One **Undo** reverses the whole fill.

## Category insights, groups, and Goal Templates

Open any category to see how its spending is pacing, change its amount, roll it over, add it to Essentials and more. Open a group to add, reorder, hide and delete its categories. See [Categories](categories.md), which also covers [category insights](categories.md#insights) and [category groups](categories.md#category-groups).

Goal Templates budget categories for you from `#template` lines in their notes, the way Actual does. See [Goal templates](#goal-templates).

## Goal templates

Add a template from a category's page under **Templates**, then apply it to that category or to every category at once. Each type of template, its fields and how it's worked out are in [Goal templates](goal-templates.md):

- [**Fixed amount**](goal-templates.md#fixed-amount)
- [**Save by a date**](goal-templates.md#save-by-a-date)
- [**Percent of income**](goal-templates.md#percent-of-income)
- [**Average spending**](goal-templates.md#average-spending)
- [**Schedule**](goal-templates.md#schedule)
- [**Up to a cap**](goal-templates.md#up-to-a-cap)
- [**Remainder**](goal-templates.md#remainder)
- [**Balance goal**](goal-templates.md#balance-goal)

To set a category's target aside for the current month, [snooze it](goal-templates.md#snooze-a-target-for-this-month). A snoozed target asks for nothing that month and templates skip it.

## Budget view options

Tap the menu button in the Budget header to change how the budget looks. Your choices are saved on this device.

- **Lock budget**: shows for an unlocked encrypted budget. See [App lock](../security/app-lock.md#lock-budget).
- **Switch budget**: see [Connect to your budget](../install/connect.md#switch-budgets).
- **Expand all** or **Collapse all**: open or close every category group.
- **Category amounts**:
  - **Rows** shows each category as a compact row: what it spent and what's available, or remaining in a tracking budget. Income shows what was received. A slim bar under the amounts shows how much is spent, except in a compact layout.
  - **Cards** shows each one as a card with a progress bar, what it spent of the money it had, and how much is remaining or over.
  - **Rings** shows each category as a row with a small progress ring beside its amount, even in a compact layout. The ring fills as the category spends its money and turns red when it's overspent, or the text colour with **Status colours** off. Tracking income fills as money arrives against what's expected. Screen readers hear the percent and whether the category is overspent.
- **Show**:
  - **Fully spent categories**: turn off to hide spending categories whose balance is exactly zero after spending this month.
  - **Status colours**: show overspent categories and groups in red. With **Cards**, categories that aren't overspent show in green.
  - **Group totals**: show each group's planned amount under its name, and its available amount (remaining in a tracking budget, received for income) on the right.
- **Hide amounts**: see [Privacy mode](../security/privacy-mode.md).

For tighter rows, choose **Compact** under **Settings → Appearance → Budget layout**.
