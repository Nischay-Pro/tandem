# Reconcile

![Everyday checking account with the Reconcile button beside Add, Import and Balance](../../images/screenshots/pages/page-account-detail-everyday-checking-light.webp)

Reconciling checks an account against a bank statement. You tick the transactions that appear on the statement until Tandem's cleared balance matches the statement's balance, then mark them reconciled. It works like Actual's reconcile.

## Reconcile an account

1. Open the account and tap **Reconcile**.
2. Enter the **Statement balance**. It starts at the account's cleared balance, as in Actual. Use the plus/minus button next to it to flip the sign, since some number pads have no minus key. A credit card statement usually shows a negative balance here. When you leave the field, by tapping Done, closing the keyboard or tapping elsewhere in the sheet, the amount is written like every other amount, with thousands separators, such as `7,155.37`, and it keeps them when you flip the sign.
3. In the **Transactions** card, tick each transaction that appears on the statement. Transactions already cleared start ticked. Each row reads as it does in Activity: the payee's icon, the date and category, and the amount. A transfer shows the other account with the transfer icon and **Transfer** as its category. A split shows once, with its total and **Split** as its category.
4. Watch the two rows at the bottom:
   - **Cleared balance**: the account's cleared balance with your ticks applied. As in Actual, it counts every cleared transaction the account has ever had, its starting balance included, whatever its date. The other side of a transfer starts uncleared, so a transfer into the account counts only once you tick it.
   - **Difference**: the statement balance minus the cleared balance. It says **Tick transactions until this is 0** until it reaches zero, then **Matches your statement**. While the statement balance is empty it says **Enter your statement balance**.
5. Tap **Mark reconciled**. If there's still a difference, Tandem offers to [add it as a transaction](#statement-and-balance-dont-match).

**Mark reconciled** stays off while the statement balance is empty. To find an older transaction, tap **Load older transactions** at the end of the list.

## What Mark reconciled does

- Every ticked transaction is marked cleared and reconciled.
- A transaction that was cleared but you unticked is marked uncleared.
- A split is marked with all its parts, as Actual does. When a part is a transfer, its other side in the other account doesn't change.
- Only transactions loaded in the list are marked. Older cleared ones still count in the cleared balance, so tap **Load older transactions** first to mark them too.
- Transactions already reconciled aren't in the list and don't change.

The changes are saved on this device and sent to Actual on the next sync: "Reconciliation saved on this device. Sync when you're ready."

## When Reconcile isn't available

- **Reconcile** is off for a closed account, in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode), and until the account's transactions have loaded.
- If a transaction in the account has an edit that hasn't synced yet, Tandem asks you to **Sync pending edits before reconciling this account.**

## Statement and balance don't match

If the statement includes something that isn't in Tandem, add that transaction first. If you can't find the difference, tap **Mark reconciled** anyway. If a change to one of the ticked transactions is still waiting to sync, the question doesn't open and the reason shows under the list. Otherwise **Add an adjustment?** shows the statement balance, the cleared balance and the adjustment. Nothing is added until you tap **Add and reconcile**. **Cancel** goes back to your ticks. The amounts show their cents even when the budget hides decimals. If the cleared balance changes before the save, for example after a sync, nothing is added and Tandem asks you to check the difference again.

The transaction is the one Actual's reconcile creates:

- Its amount is the statement balance minus the cleared balance, so a statement of $1,000.00 against $1,002.50 cleared adds -$2.50.
- It is dated today and cleared, with the note **Reconciliation balance adjustment** and no payee.
- Your rules run on it, so one can give it a category. Otherwise it is uncategorized.

It is marked reconciled together with the ticked transactions, in the same save. This works when every transaction is already reconciled too.

To set an account's balance straight to a known figure instead, use [Update the balance](accounts.md#update-the-balance), which adds one **Balance adjustment** transaction.

## Accounts to reconcile

[Budget checkup](checkup.md#accounts-to-reconcile) lists accounts to reconcile: open accounts with transactions but no reconciled transaction dated in the last 60 days.
