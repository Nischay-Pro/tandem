# Change history

![Change history listing recent edits with the time and the device that made them](../../images/screenshots/pages/page-change-history-light.webp)

**Change history** lists recent edits to the open budget, newest first, from this device and from others. Open it from **Change history** in the App Menu. Undoing a deleted transaction from its notice also works after the delete has synced. Tandem then reverts that change in Actual, as undoing it here does.

The changes this device already has show at once, and newer ones from Actual are added when it answers. If it can't be reached, the list says **Couldn't check for newer changes**. With nothing on the device to read, it shows **Couldn't read the change history**. Pull down to refresh.

Changes not sent to Actual yet are under **Waiting to send**. A bulk action is one row, which you can undo. Tap a single change to review or remove it, as in Sync Center. Once a change is sent, it appears in the list by itself.

## Read the list

Changes are grouped by day, with **Today** for today. Each change has a short title, such as "Added transaction Coffee · 4.50", "Edited Groceries · 52.10: amount and date" or "Deleted 3 transactions". A transaction is named by its payee and amount, and other records by their name. A budget change names the category, the month and the amounts, such as "Changed Groceries in December 2026 from 40.00 to 45.00". A note names what it belongs to, such as "Changed the note on Groceries". A transaction brought back by an undo reads "Restored transaction Coffee · 4.50". A tag is named with its #, such as "Added tag #trips" or "Deleted tag #trips". A rule has no name, so its title lists what changed in words, such as "Edited rule: conditions and actions". A skipped schedule date, or another move of a schedule's next date on its own, names the schedule and its new date, such as "Moved the next date of Phone plan to January 18, 2027". Undo it to put the earlier date back. A change that touched several kinds of records reads "Changed 4 items".

Changes to Tandem's own planning records, such as savings goals, shared bills and transaction templates, are listed with the budget's changes. They show the puzzle icon and an **Extension** label, and read like "Savings goal ‘House’ target changed from €10,000 to €12,000". Records that belong to an account name it, such as "Added debt details for Rewards credit card" or "Interest rate for Rewards credit card changed from 19.99% to 21.99%". Each save is one change, however many fields it set, such as "Added holding Bond index fund" or "Added store order Online Marketplace". Deleting a private record, such as a savings goal kept on this device, is listed too. See [Extension Sync](../tandem-extension.md).

Under the title are the time and where the change came from:

- **This device**, or the name a device was given under **Household → Devices**. Other devices without a name show as **Another device**.
- The source of a transaction added from outside the app, such as Tasker, Shortcuts or the watch.

Filter the list:

- **All**, including planning changes.
- **Transactions**.
- **Budget**: assigned amounts, categories and category groups.
- **Payees and rules**: payees, rules, schedules and their next dates.
- **Other devices**: changes not made on this device, including planning changes.

Tap a change, or **Show details**, to see each field it touched and the new value, such as **Amount**, **Category**, **Budgeted** or **Hidden**. Internal fields, such as ids and sort order, stay hidden. When a change set several budgets, as **Copy last month** does, each amount is named by its category and month, such as **Groceries in December 2026**. Up to six records show, and the rest are counted as **and N more**.

The list shows the latest 60 changes. Only edits made after this device first opened the budget appear here. With none yet, it shows **No changes yet**.

## Undo a change

1. Tap a change to open it, then tap **Undo this change**.
2. Confirm with **Undo**.

The change is reverted in Actual for everyone who uses the budget. Fields that were changed again since stay as they are. Undoing a planning change saves the earlier values as a new change that syncs to your other devices, and the history keeps both. A change to a private record is reverted on this device only, and the confirmation says so. Undo the undo to redo it. A change you undid shows **Undone** or **Partly undone** with an undo icon, and the undo is listed as **Undid: …**. With [Extension Sync](../tandem-extension.md), your other devices show this too; a change undone in another Actual app isn't marked. Tandem says what happened in a notice:

- **Change undone.**
- **Undone, except fields that were changed again later.**
- **Nothing to undo. These fields were changed again later.**
- **Undone, except fields whose earlier value isn't known.**
- **Couldn't undo. What these fields were before isn't known.**
- **Kept what is in use, and what would leave amounts that don't match or change a reconciled transaction.**
- **Kept what would use something deleted.**
- **Can't undo this change because what it changed was deleted.** Undo the deletion first to bring it back.
- **Couldn't undo this change.**, or why it failed.

For a transaction that came with the download, the earlier value is only known for edits made on this device. It isn't known for one that already was a split, a transfer or reconciled when you edited it. This device also forgets it after 90 days, when you use **Download again**, sign out or remove the budget from it, and it isn't known for two edits shown as one change.

Undo also keeps something as it is, and says so, when taking it back would do harm:

- A split or transfer whose lines would stop adding up, or whose sides would stop matching. Removed lines then stay removed, and added ones stay.
- A transaction reconciled after the change: its amount, date, account and cleared state stay, and it isn't deleted.
- A category, payee, account or schedule deleted since isn't put back, and a transaction isn't restored into a deleted account. A merged category or payee is still put back. When this is all that was kept, the message says **Kept what would use something deleted.**

An account, payee, category or category group you added stays while a transaction or rule uses it, including a change still waiting on this device. A category also stays while it has a budgeted amount or a goal, or while **Roll overspending into next month** (in a tracking budget, **Roll the balance into next month**) is on for it, and a group stays while a category is in it. A schedule you added stays while an action on it is waiting. What a kept transaction uses stays too. Other fields, such as notes, are still restored. A message about an earlier value that isn't known means this device doesn't have what a field held before.

After saving a savings goal or debt details, removing a transaction template, deleting a saved search or marking a reimbursement received, the notice offers **Undo**. After undoing, it offers **Redo**.

Undo isn't offered while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.
