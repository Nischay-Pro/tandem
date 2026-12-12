# Reconcile

![Everyday checking account with the Reconcile button beside Add, Import and Balance](../../images/screenshots/pages/page-account-detail-everyday-checking-light.webp)

Reconciling checks an account against a bank statement. You tick the transactions that appear on the statement until Tandem's cleared balance matches the statement's balance, then mark them reconciled. It works like Actual's reconcile.

## Reconcile an account

1. Open the account and tap **Reconcile**.
2. Enter the **Statement balance**. Use the plus/minus button next to it to make the balance negative, since some number pads have no minus key. A credit card statement usually shows a negative balance here.
3. Under **Transactions**, tick each transaction that appears on the statement. Transactions already cleared start ticked.
4. Watch the two rows at the bottom:
   - **Cleared balance**: the account's cleared balance with your ticks applied.
   - **Difference**: the statement balance minus the cleared balance. It says **Tick transactions until this is 0** until it reaches zero, then **Matches your statement**.
5. When the difference is 0, tap **Mark reconciled**.

**Mark reconciled** stays off until the difference is exactly 0. To find an older transaction, tap **Load older transactions** at the end of the list.

## What Mark reconciled does

- Every ticked transaction is marked cleared and reconciled.
- A transaction that was cleared but you unticked is marked uncleared.
- Transactions already reconciled, and split transactions' parents, aren't in the list and don't change.

The changes are saved on this device and sent to Actual on the next sync: "Reconciliation saved on this device. Sync when you're ready."

## When Reconcile isn't available

- **Reconcile** is off for a closed account, in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode), and when every transaction is already reconciled.
- If a transaction in the account has an edit that hasn't synced yet, Tandem asks you to **Sync pending edits before reconciling this account.**

## Statement and balance don't match

Tandem never adds an adjustment during reconcile. If the statement includes something that isn't in Tandem, add that transaction first. To set an account's balance straight to a known figure instead, use [Update the balance](accounts.md#update-the-balance), which adds one **Balance adjustment** transaction.

## Accounts to reconcile

[Budget checkup](checkup.md#accounts-to-reconcile) lists accounts to reconcile: open accounts with transactions but no reconciled transaction dated in the last 60 days.
