# Transactions

![Add transaction form with the amount keypad, payee, category and account](../../images/screenshots/pages/page-add-light.webp)

Add, edit, split and delete transactions. Every change is saved on this device first and sent to Actual on the next sync.

## Adding, editing, and protecting transactions

- [Add a transaction](#add-a-transaction) with the amount keypad, a payee, a category, an account and a date.
- [Transfer](#transfers) money between two of your accounts.
- [Split](#split-a-transaction) one transaction across several categories.
- Save frequent purchases as [templates](#templates) and add them in one tap.
- [Open a transaction](#transaction-details) to see it in full, edit it, add it again or turn it into a schedule.
- Tandem asks before you [edit or delete a reconciled transaction](#reconciled-transactions), so a balance you already reconciled stays intact.

None of this is possible while [read-only mode](../security/app-lock.md#lock-editing-read-only-mode) is on. The form shows **Read-only mode** instead. It shows the same when your Actual server's version is no longer supported. Update Actual to edit again.

## Add a transaction

1. Tap **Add transaction**. You can also use a [widget](../widgets/index.md), an app shortcut or the [keyboard shortcut](navigation.md#hardware-keyboard-shortcuts-and-ipad-menu-bar).
2. Type the amount on the keypad.
3. Tap the type under the amount to choose **Spending**, **Income** or **Transfer**. A new transaction starts as **Spending**. Its icon shows the type: a receipt for spending, coins for income and two arrows for a transfer.
4. Tap **Choose payee**, **Choose category**, **Choose account** and **Choose date** to fill in each one.
5. Add **Notes** if you like. Type `#` to add a [tag](tags.md).
6. Tap **Save transaction**, or **Save and add another** to keep the form open for the next one.

A new transaction starts dated today, in the account set under **New transactions go to** in [Settings](settings.md). By default that's the last on-budget account you used.

**Save and add another** keeps the account and date, clears the rest and opens the keypad again. Long-pressing **Save transaction** does the same.

Once saved, a notice says **Transaction added to Actual.**, or **Saved on this device and waiting to sync.** when it goes on the next sync. A problem saving stays on the form instead.

To leave without saving, tap **Cancel** or go back. If you've typed something, Tandem asks **Discard this transaction?** first. Changing only the type doesn't count, so an empty form closes without asking.

### Payee

**Choose payee** opens your payee list. When you have more than eight payees, a search field and a **Recent** section with the payees you used most recently appear at the top. The rest follow under **Payees**, also while you search.

- Pick **No payee** to leave it empty.
- Type a name that isn't in the list, then tap **Add** with that name, or press Done on the keyboard, to create the payee.
- Press Done when only one payee matches to pick it.
- The shop button at the top opens **Manage payees**. See [Payees](payees.md).

When the transaction has no category yet, picking a payee fills one in: the payee's [default category](payees.md#default-category), or else the category last used with that payee.

### Search in pickers

Pickers search the way Actual's do, and accents never count, so `cafe` finds **Café**:

- **Payee** and **Category** searches match the letters you type in order, with gaps allowed, so `amzn` finds **Amazon**. Capitals don't count. The best matches come first: names where your letters start a word or run together. For payees, shorter names come first on a tie. A category also matches its group's name followed by its own, listed after the categories whose own name matches. While you search, categories are listed best first, so a group's heading can show more than once. At most 100 matches show.
- Before you type, the payee list shows its first 100 payees, **Recent** first, then **More payees are available, search to find them**. Category lists show every category.
- **Account** searches list the accounts whose name holds your text, in their usual order.
- Spaces count, as in Actual: `rent ` with a space after it only finds names with a space after `rent`.

### Category

**Choose category** lists this month's categories by group. The five used most recently are under **Recent**, and any outside a group are under **Other**. Every category can be picked for every type, as in Actual. Spending lists the expense groups first and Income the income groups first, then the others, and searching finds all of them. Hidden categories aren't listed. Pick **Uncategorized** to leave it empty.

To record a refund, choose **Income** and pick the category the money was spent in. The amount counts against that category's spending, and switching the type keeps the category you chose.

If what you type matches nothing, **Create category** appears. Pick the **Category group**, then tap **Create** with the name. Names can be up to 100 characters.

A spending or income transaction in an on-budget account needs a category before it saves. If it has none, Tandem says "Choose a category to save this transaction." and scrolls to the category row. So does a transfer to an off-budget account. Transactions in off-budget accounts have no category row.

### Account and date

**Choose account** lists your open accounts in a tall sheet with a search field on top, under **On budget** and **Off budget**. A search with no match says **No matches**. **Choose date** opens a calendar, and **Today** and **Yesterday** under it pick those days in one tap. The arrows beside the date, **Previous day** and **Next day**, move it one day without opening the calendar. Other date fields in Tandem, such as schedule dates and claim deadlines, have the same arrows once a date is set. In a narrow field they sit under it.

## Enter the amount

The amount keypad opens when you add a transaction. Tap the amount to open it again, or tap anywhere else on the form to close it. In a wide window the keypad sits beside the form. In a short window it starts closed. Every number in the app uses the same keypad: five columns and four rows, digits always in the same place, and delete at the top right.

- Digits fill in from the right, so `1`, `2`, `5`, `0` gives `12.50`.
- Tap the decimal key to type a plain decimal instead: `1`, `2`, decimal key, `5` also gives `12.50`. A budget without decimals has no decimal key, and digits are whole units: `1`, `5`, `0`, `0` gives ¥1,500.
- Tap delete to remove the last digit. Long-press it to clear the amount.
- Use **+**, **−**, **×** and **÷** to work out a sum, then **=** to put the result in the amount. The sum so far shows above the amount, such as `3.00 +`. The key at the bottom right, an arrow down, works out any waiting sum and closes the keypad. When another number field follows, it is an arrow right that moves on to it.
- A sum is worked out from left to right. Once any number in it has a decimal key, every number in it is a plain decimal: `3 + .21` gives `3.21` and `12 + 3.5` gives `15.50`. Without one, digits fill in from the right, so `100 + 250` gives `3.50`. A sum keeps its sign as it goes, so `3. − 5 + 1` gives `1.00`: 3 − 5 is −2, plus 1 is −1, and the amount shows its size.
- A sum that comes out below zero turns **Spending** into **Income** and the other way round, so `12 − 20` in Spending becomes `8.00` in Income, and Tandem says so. If you tapped **Save** with that sum waiting, check the type and tap **Save** again. In a transfer, a split's total and every other field that can't be negative, Tandem says the amount can't be below zero and leaves the sum as it is.
- Tapping away from the keypad works out a waiting sum. Saving with a sum waiting works it out and saves in the same tap when the result passes the form's usual checks. If it doesn't, such as a split that no longer adds up, nothing is saved and the form shows why. If a sum can't be worked out, such as dividing by zero, the keypad stays open with the reason and nothing is saved.
- With a hardware keyboard, type digits, `.` or `,`, `+`, `-`, `*`, `/` and `=`. The first digit, separator, operator or Backspace you type folds the on-screen keypad away, and that key still counts. **Enter** does what the arrow key does, and **Tab** moves to the next number field. Save and Cancel stay where they are. Tap a number field to bring the keypad back. Keys pressed with Ctrl or Cmd, Esc and the arrow keys leave the keypad alone, and so does text from the phone's own keyboard or a paste.

In a budget without decimals, such as yen, an imported amount can still have a stored fraction. Lists round it, as Actual does, but the amount field shows it, such as `1,500.50`, so opening and saving never changes it.

Amounts are always positive. The type decides whether money goes out or comes in. If you go over the largest amount Tandem accepts, it tells you what that is.

To type an amount in another currency, such as €42.50 on a dollar card, tap the currency next to the type. It reads **Currency** when your budget and the account have no currency set, until you pick one. See [Enter an amount in another currency](currencies.md#enter-an-amount-in-another-currency).

### Budget number format

Tandem reads amounts in your budget's number format. If what you typed doesn't fit that format, it tells you how to write it, for example "Use a comma for decimals in this budget, such as 12,00." If it can read the amount but your budget writes it differently, the form shows **Budget format** with the amount as it will be saved, and **Confirm amount** asks before saving. Tap **Save** to keep it or **Edit** to change it.

## Transfers

Choose **Transfer** as the type. The rows change to **Choose source account** and **Choose destination account**, labelled **From** and **To** once chosen. The destination list, titled **Transfer to**, shows only your other accounts. A transfer has no payee or split.

As in Actual, whether a transfer has a category depends on its accounts:

- **From a budget account to an off-budget one**, the money leaves the budget, so **Choose category** appears once you choose the destination, and a new transfer needs one before it saves.
- **Between two budget accounts**, there is no category. If you change a transfer that has one so that both accounts are in the budget, saving clears it.
- **From an off-budget account**, there is no category on that side. If the money goes to a budget account, open the transaction in that account and edit it to set one.

Saved offline, a transfer shows both sides at once: the other account gains or loses the amount in its balance, lists, totals and reports, and the two sides count as one waiting change. When Actual has the transfer, its own other side replaces the waiting one. Editing the amount, accounts or notes, changing the transfer to a purchase, deleting it or undoing it moves or removes the other side with it. The other side shows the same **Waiting** label, and tapping it opens the transfer it follows. Change or delete a waiting transfer from that transaction: from the other side Tandem says which account to use. A bulk action leaves such a side out, or counts it with its transfer when both are selected.

Switching to **Transfer** clears the payee and any split, and keeps the category for a transfer that has one. Switching back clears the destination.

## Split a transaction

1. Tap **Split transaction** under the amount.
2. The first part starts with the whole amount and the category you chose. Pick a category for the second part and type its amount.
3. Tap **Add a category** for more parts. A new part starts at zero, as in Actual.
4. Tap the cross next to a part to remove it. The other parts stay as they are, and the amount it had is left to assign, as in Actual. Removing the last part turns the split back into one transaction without a category.

Each part's amount opens its own keypad under the form, or beside it in a wide window, with a sign key for a part that runs the other way, such as a refund. Type the decimal point to enter dollars and cents, such as `18.50`. While you type a part's amount, **Use remaining** shows the amount left to assign (negative when the parts are over) and adds it to that part, so the parts add up to the total. It is hidden when nothing is left. Tandem never changes an amount you typed on its own.

The card shows how much is left to assign, how much the parts go over the total, or **Every part is assigned**. Its last row, **Left to split**, shows the amount not yet given to a part, as in Actual. It turns red when the parts go over the total. A split saves only when every part has a category and a non-zero amount, and the parts add up to the total exactly. A part with a negative amount runs the other way, such as a refund inside a purchase.

Tap **Remove split** to go back to one category. The first part's category is kept when that part has the whole amount. Otherwise, choose a category. Transfers and transactions in off-budget accounts can't be split. In a split made in Actual, a part that is a transfer to a budget account shows that account and **Transfer**, and needs no category. Saving the split keeps it a transfer. Tandem can't add a transfer part.

After you scan a receipt or share an order, **Split by item** can build the split for you. See [Receipt scanning](../bank-sync/receipt-scanning.md#split-by-item).

## Templates

Templates are saved payee and amount pairs, shown as chips at the top of the add form for spending and income.

- Fill in a payee and an amount, then tap **Save as template** next to **Scan receipt**. The button stays in place and turns on once the payee and amount aren't saved yet, so the form doesn't move. The template also keeps the type, category and account.
- Tap a template to fill in the form. If its account is closed or gone, the form keeps its current account.
- Long-press a template and tap **Remove** to delete it. Transactions you already added stay as they are.

Transfers and splits can't be saved as templates. Templates are kept with your encrypted planning details, not in Actual.

## Save checks

Before saving, Tandem checks:

- **Category**: needed for spending and income in an on-budget account, unless the transaction is split, and for a transfer from an on-budget account to an off-budget one.
- **Date**: dates before 1 January 1995 aren't accepted. A date more than 10 years from today asks **Confirm future date** first. Tap **Save date** to keep it or **Change date** to pick another.
- **Amount format**: see [Budget number format](#budget-number-format).

## Transaction details

Tap a transaction to see its details:

- The payee or category icon, the amount, and a cloud that shows whether it's **Synced to Actual** or has **Changes not synced to Actual**. While a change is waiting, a notice says **Waiting to sync**, **Syncing**, **Status unknown**, **Change rejected** or **Needs review**. Tap it to see your pending changes. See [Sync status names](../sync-status.md).
- **Account**, **Category**, **Date** and **Notes**. A split's category reads **Split**, as in Actual.
- **Payee text**, when the payee came in under a different name. See [Original payee text](#original-payee-text).
- **Split**, with each part's category and amount, signed and in your currency like the amount above, when it's split. A part that is a transfer to a budget account shows that account. **Left to split** shows when the parts don't add up to the total.
- **Expect a reimbursement**, for spending. Enter **Who pays you back**, the **Amount owed** and an optional **Claim by** date, then tap **Track it**. It's kept with your planning details, not in Actual. See [Reimbursements](reimbursements.md).
- **Receipt**, to add or view a receipt photo. See [Receipt scanning](../bank-sync/receipt-scanning.md#photos-on-a-transaction).

At the bottom:

- **Edit transaction**, or **Edit split** for a split.
- **Add again** opens a new transaction with the same account, payee, category, amount, type and notes, dated today and not cleared. A split comes with every part, each with its amount, category, notes and own payee, as Actual's duplicate copies it. Closing the form, whether you save or discard it, returns to these details. A transfer keeps its destination, and its category if it has one. Not shown for a transfer that brought money in, which you can add again from the other account, or for a split with a transfer part.
- **Make this a schedule** opens Schedules with a new schedule based on this transaction. Not shown for splits. See [Schedules and rules](schedules-and-rules.md).
- **Delete** asks **Are you sure you want to delete the transaction?** first, as Actual does, then removes the transaction, or the whole split, and goes back. A reconciled transaction asks **Delete a reconciled transaction?** instead. A notice offers **Undo** while the delete is still waiting on this device. Once it has been sent, Undo can’t take back a change Actual already has, so the notice offers **Change history** instead, where you can undo it in Actual. The notice stays for its full time either way.

If the transaction is deleted in Actual or on another device while its details are open, they say **No longer in Actual** instead, with nothing left to edit.

## Edit or delete a transaction

The edit form works like the add form, with **Cancel** and **Save transaction** always at the bottom. Save turns on once you change something. On the amount, a digit replaces it, ⌫ takes off its last digit, and holding ⌫ clears it. An amount can be zero, as in Actual. Saving closes the form and returns to the transaction's details.

**Delete** sits at the end of the form, away from Save. It asks **Are you sure you want to delete the transaction?** first, then removes the transaction, with the same **Undo** notice.

If you tap **Cancel**, the close button or go back with unsaved changes, **Discard changes?** asks first. **Discard** leaves the transaction as it was. **Keep editing** returns to the form.

### Reconciled transactions

Tapping **Edit transaction** on a reconciled transaction asks **Edit a reconciled transaction?** first, because changing it can make the account stop matching its statement. Tap **Edit anyway** to go on. Deleting one from Activity asks **Delete a reconciled transaction?**, and bulk edits ask too. See [Activity](activity.md#change-many-at-once).

## Original payee text

A rule may have cleaned up the payee of a synced or imported transaction. When the text it came in with differs from the payee, the details show **Payee text**: **Came in as** and that text. Tap **Use this as the payee** to use that text instead. Tandem picks an existing payee with the same name, or creates one.

## Activity

The **Activity** tab lists all your transactions. You can search, filter, sort and change many at once. See [Activity](activity.md).

## On-device receipt OCR scanner

Tap **Scan receipt** on the add form to read a receipt photo on this device and fill in the amount, date and payee. You can keep the photo with the transaction, and share order confirmations into Tandem the same way. See [Receipt scanning](../bank-sync/receipt-scanning.md).

## Transaction Review queue

**Review transactions** shows your uncategorized transactions one card at a time, so you can categorize them quickly. See [Review queue](review-queue.md).
