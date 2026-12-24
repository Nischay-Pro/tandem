# Categories

Tap a category on Budget to open its page. Tap a group's name to open the group. Both pages show the month selected on Budget.

## The category page

At the top are the category's icon, the month and a pencil to [edit the category](#edit-or-delete-a-category). The big number depends on the category and the budget type:

- Envelope spending category: **Available**, with what was assigned under it.
- Tracking spending category: **Remaining**, with what was budgeted.
- Income category: **Received**. A tracking budget also shows what was expected.

Below it, in order: [**Insights**](#insights), [**This month**](#this-month), [**Templates**](goal-templates.md), [**Category note**](#notes), **Where is this used?** and [**Add to Essentials**](#essentials). Income categories have no **Insights**, since those are about spending. As in Actual, an envelope budget's income categories have no **Templates** either: templates only apply to income in a tracking budget.

If the category isn't part of the selected month's budget, the page says **Not in this month's plan**.

## Insights

![A category showing it is over budget and what was spent last month](../../images/screenshots/category-insights-light.webp)

<p align="center"><em>Category insights show monthly pacing and a direct comparison with last month's spending.</em></p>

Category insights compare this month's spending with an even spread of the category's money through the month. Like Actual's figures, the spending and the spread are counted over the calendar month, whatever your **Month starts on** setting. The money is what was assigned or budgeted plus anything carried in from last month. Pacing shows for spending categories in the current month only:

- **On track**: spending is at or under the even spread, or less than 10% above it.
- **Spending faster than planned**: spending is more than 10% above the even spread for today's date.
- **Over budget**: spending is more than the category's money.

Under the status, Tandem shows what's left and about how much a day you can spend for the days left, counting today, rounded to the nearest cent. These are the same days left as **You can still spend**, so with **The 25th** on 21 December both count 4 days, to 24 December. On the last day it shows what's left today. Once over, it shows how much more than available you spent, counting money carried over from earlier months.

**Last month** shows what the category spent last month. For a month that's already over, it also says how much more or less was spent than the month before.

If a spending category has nothing assigned this month and spent something last month, **Assign last month's spending** sets it to that amount in one tap. In a tracking budget it reads **Budget last month's spending**. It shows for the current month and later months.

Refunds count against spending, so a category's spending never goes below zero.

## This month

- **Assigned** (envelope), **Budgeted** (tracking) or **Expected** (tracking income): tap to change the amount. See [Assign money](budgeting.md#assign-money). Envelope income categories have no amount to set.
- **Activity**: the month's net spending or income. Tap to see the transactions in Activity.
- **Roll overspending into next month** (envelope), **Hold for next month** (envelope income) or **Roll the balance into next month** (tracking). As in Actual, a tracking budget's income categories have no rollover. Turning on **Hold for next month** first releases any amount already held for that month, as Actual does. See [Rollover](budgeting.md#rollover).
- **Move money**: envelope spending categories only. See [Move money](budgeting.md#move-money).
- **Icon**: the category's icon, or **Automatic**.
- **Available** (envelope) or **Remaining** (tracking): the category's balance, for spending categories only. Available is what carried over from last month, plus what was assigned, plus this month's activity.

## Notes

**Category note** holds what the category is for, and its `#template` lines. Tandem saves it as the category's note in Actual, so it syncs. Category groups have a **Group note**, and each month has a **Month note** on Budget.

Tap **Edit**, or anywhere on the note, to change it. Links in a note open in the browser, and `#tags` show as chips in their colors. See [Tags](tags.md).

If the note changes in Actual or on another device while you have it open, the editor shows the new note, as Actual does. If you've already typed something, your text stays, and **Save** first shows the newer note and asks: **Replace it** saves yours over it, **Keep editing** goes back. Account notes, group notes and month notes work the same way.

## Essentials

Essentials are the categories you want in view first, such as rent, groceries and bills. Tap **Add to Essentials** at the bottom of a category's page, and it shows in the **Essentials** section at the top of Budget. Tap **Remove from Essentials** to take it out. Each shows its balance, or for an income category what was received, as its row on Budget does.

The watch shows your Essentials too, unless you pick its categories under **Settings → Watch**. With no Essentials, it shows the categories with money budgeted this month.

## Category icons

Tandem picks an icon from the category's name, such as a wrench for **Car maintenance** and a fuel pump for **Fuel**. Within a group no two categories get the same automatic icon: when two names suggest the same one, the second gets its next best fit, or a plain shape when nothing else fits. An icon you chose yourself is kept out of the group's automatic ones. To choose your own, tap the icon on the category's page, or use **Icon** in **Edit category**. Pick **Automatic** to go back.

## Where is this used?

Tap **Where is this used?** to see the transactions and rules that use the category. Tap one to open the matching transactions in Activity, or the rules.

## Edit or delete a category

1. Tap the pencil on the category's page.
2. Change the **Name**, move it to another **Category group**, or change its **Icon**.
3. Tap **Save**.

To delete it:

1. In **Edit category**, tap **Delete**.
2. If the category has transactions, or a budgeted amount in any month, including one still waiting to sync, the dialog asks where they go, as Actual does. Tap **Move transactions to** and pick another category from the category picker, grouped and ordered like the budget in Actual. As in Actual, the picker shows no balances. Actual requires a category here, so there's no way to leave them unassigned. Only categories of the same kind are offered: income for an income category, spending for a spending one. Hidden categories and the categories of hidden groups are offered too, marked **(hidden)**. If a sync deletes the category you picked while the dialog is open, Tandem clears it and asks you to choose again.
3. Tap **Delete**, or **Cancel**. As in Actual, there's no second confirmation. With nothing to move, there's no message under the **Delete** _name_? title, as in Actual.

The notice then offers **Undo**. A delete that hasn't been sent yet is simply dropped. Otherwise Tandem sends an undo after the delete, which brings the category back as it was, with its budget amounts, its transactions and its icon, and takes the moved budget amounts back out of the other category. If you tap **Undo** while the delete is still being sent, the category and the amounts it moved show as they were right away, without waiting for the undo to sync. If anything the delete changed was edited since, even by another device whose change arrives later, or Tandem restarted before sending the undo, Undo changes nothing and the category stays deleted. **Pending changes** then lists the undo as rejected and says why.

Before the delete syncs, even offline, the category you picked already shows what Actual will show after it: the budget amounts in every month, the transactions in its spending and in Activity, and its balance, rolled over by its own rollover setting. Budget and rollover changes still waiting to sync for earlier months are included, and the budget amounts move there even in a month saved on this device before that category existed. A category deleted with nothing to move drops out of every total, as in Actual. As in Actual, an income category's budget amounts don't move, only its transactions. This goes by the category's own income setting, whatever group it sits in. Group totals, **To Budget** and the month summary follow, and so do Reports, Insights, dashboards, formula cards, Money flow, custom reports, Shortcuts or Siri answers, the **Category over budget** automation and overspending alerts: the deleted category's spending and budget count under the category you picked, its overspending in earlier months no longer comes out of **To Budget**, and the deleted category or group no longer shows. In a tracking budget the month totals count only shown categories, as in Actual, so moving a hidden category into a shown one adds its figures, and the reverse takes them out. Hiding or showing a category or group before it syncs changes the totals the same way.

## Category groups

A category group's page shows what was assigned this month and how much is available. In a tracking budget it shows what was budgeted and what remains. For the income group it shows what was received, and in a tracking budget what was expected.

Each category shows a line such as what it spent and what's left. Tap one to open it. A group with no categories yet says so and offers **Add category**.

### Create a group or category

- **New group**: on Budget, tap **Add group**. Enter a **Group name** and tap **Create group**.
- **New category**: on a group's page, tap **Add category**, enter a name and tap **Save**.

### Rename or delete a group

1. On the group's page, tap the pencil next to the month.
2. Change the name and tap **Save**. **Save** stays dimmed until the name changes. A new icon applies as soon as you pick it.

To delete the group, tap **Delete group** in the same dialog. The group's categories are deleted too. If any of them has transactions, or a budgeted amount in any month, including one still waiting to sync, Tandem asks where they go, as Actual does: tap **Move transactions to** and pick a category in another group of the same kind, hidden ones included. Budget amounts and transaction history move there, and show there before the delete syncs. A group with nothing to move doesn't ask, and there's no message under the dialog's title, as in Actual. If the category you picked is deleted by a sync meanwhile, Tandem clears it and asks again.

Then tap **Delete**, or **Cancel**. The dialog also shows where the group is used.

### Reorder categories and groups

Long-press a category or a group header and drag it. Screen readers can use the **Show reorder controls** action, which shows up and down arrows. On Budget, turn **Months side by side** off first.

On a group's page, the reorder controls also have a hide button to hide or show that category.

### Hidden categories and groups

On a group's page, turn on **Show hidden items** to list its hidden categories and the budget's hidden category groups. Tap a hidden category, or **Show** next to a hidden group, to bring it back. Long-press a hidden category to reorder it.

Tap **Hide** in **Edit category**, or **Hide group** in **Edit group**, and confirm. It works offline and syncs later. Hiding takes a category out of the budget and out of the category lists. In a tracking budget, hidden categories also leave the month totals. In an envelope budget they still count, as in Actual. To bring one back, tap it in the hidden list. You can also search the app menu for its name: the result opens the hidden list, and nothing changes until you tap **Show** there.
