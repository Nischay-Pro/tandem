# Accounts

![Accounts grouped into bank, savings, credit card, cash and investment accounts with their balances](../../images/screenshots/pages/page-accounts-light.webp)

Track every kind of account Actual supports, from everyday accounts and loans to term deposits, holdings, and other currencies.

More on specific tasks and account kinds:

- [Reconcile](reconcile.md): tick off a bank statement and mark transactions reconciled.
- [Credit cards](credit-cards.md): card terms, payment readiness, billing cycles and statements.
- [Loans and deposits](loans-and-deposits.md): loan payoff, recording a loan payment, and term deposits.
- [Holdings](holdings.md): what an investment account holds and what it is worth.
- [Currencies](currencies.md): accounts in other currencies and exchange rates.

## Account register and organization

The **Accounts** screen lists every open account in the budget, grouped by type: **Bank accounts**, **Savings**, **Credit cards**, **Cash**, **Investments**, **Retirement**, **Crypto**, **Loans**, **Mortgages** and **Other**. Each group header shows the group's name and total, lined up with the account icons and balances below it. Each account shows its name, its type, **Off budget** when it is excluded from the budget, and its balance. An account linked to a bank also shows when the bank last synced it, or **Not synced yet**.

A small badge on an account's icon shows its bank link: **Linked to a bank**, **Bank sync is behind** (no bank sync for more than three days), or **Bank sync failed**. See [Bank sync](../bank-sync/bank-connections.md). When the account's recent imports look like they have the wrong sign, the badge shows **Amounts may be reversed** instead, unless bank sync failed.

Pull down on the list to run bank sync for linked accounts. When a sync or import brings in amounts that look reversed, a line at the top says how many accounts may have reversed amounts, and **Review** opens one. See [Amounts with the wrong sign](../bank-sync/bank-connections.md#amounts-with-the-wrong-sign).

### Find an account

- Tap the search button in the header, or tap the **Accounts** tab again, to **Search accounts**. The search field is ready to type in, with the keyboard up. Search matches the account's name, type, sync status and group.
- Use the chips above the list to show only **Bank** (bank, savings and cash), **Credit**, **Loans** (loans and mortgages) or **Other** (investments and other) accounts. **All** shows everything.

If nothing matches, Tandem shows **No matching accounts**.

### Header menu

Tap the menu button in the Accounts header for:

- **Add account**.
- **Manage bank connections**.
- **Sort accounts**: **Custom order**, **A → Z**, **Z → A**, **Balance ↑** or **Balance ↓**. The current sort is ticked. A sort orders the accounts within on budget, off budget and closed, as Actual's sidebar does, and the type groups follow it: sorting by balance puts the group with the largest balance first.
- **Switch budget** and **Sync Center**.

The same **Add account** and **Manage bank connections** buttons sit at the bottom of the list.

### Sort and reorder

A sort saves the budget's account order, so Actual's sidebar and your other devices show it too. Accounts are sorted within Actual's own sections (on budget, off budget, closed), and Tandem's type groups follow that order.

For a custom order:

1. Long-press an account. It shows a pencil and a drag handle.
2. Drag it to a new place within its group.
3. Tap an account to finish (**Finish reordering**).

The pencil opens [Account options](#account-options). On a computer or tablet with a mouse, right-click an account for **Open**, **Account options** and **Reorder accounts**. Reordering is off in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode).

### Closed accounts

When a budget has closed accounts, a **Closed** section at the bottom of the list shows how many there are. Tap it, or open **Closed accounts** from the App Menu, to see them. If there are none, the screen says **No closed accounts**.

### Accounts in other currencies

When any open account is kept in another currency, a **Net worth** row appears at the top of the list. It shows an approximate total of all open accounts in the budget's currency, and names any currency that still needs a rate. Tap it to open [Currencies](currencies.md). Group totals are converted the same way.

### No accounts yet

A budget with no accounts shows **No accounts yet** with **Sync now** (to load accounts from Actual) and **Add account**. With no budget open, Tandem asks you to **Choose a budget**.

## Add an account

1. Tap **Add account** in the header menu or at the bottom of the list.
2. Enter a **Name**, for example "Checking". The field is ready to type in when the sheet opens. Names can be up to 100 characters.
3. Enter the **Current balance**, or leave it blank to start at zero. The plus/minus button flips the sign, for a card or loan that owes money. On a card or loan, a balance without the minus says **Saves as money in credit. Tap ± if you owe it.** Tandem never changes the sign you typed. As in Actual, a balance other than zero is added as a cleared **Starting Balance** transaction dated today. On budget, it goes to the **Starting Balances** income category (or the first income category when there is none). Off budget, it has no category.
4. Check the **Type**. Tandem suggests one from the name and says **Suggested from the name**. For example, "mortgage" or "heloc" suggests **Mortgage**, "visa" or "card" suggests **Credit card**, "ISA" or "emergency" suggests **Savings**, "401k", "IRA", "RRSP" or "pension" suggests **Retirement**, "crypto" or "bitcoin" suggests **Crypto**, and "brokerage" or "TFSA" suggests **Investment**. If nothing in the name hints at a type, it says **Choose what this account is**.
5. Optionally pick an **Account group**, or leave it as **No group**. **Type** and **Account group** open a list of choices.
6. Turn on the **Off budget** switch if the account should be **Excluded from the budget**, such as an investment or a loan.
7. Tap **Add account**.

The new account is added to Actual on the next sync.

## The account screen

Tap an account to open it. The top shows its icon, name, **On budget** or **Off budget** (**Closed** for a closed account), and its balance. The balance label depends on the type:

- **Available balance** for on-budget money you hold.
- **Balance owed** for a credit card, loan or mortgage that owes money, shown without a minus sign.
- **Balance** otherwise, such as an off-budget investment or an asset account that has gone negative.

For an account in another currency, the approximate value in the budget's currency is shown under the balance. Other accounts show nothing under it, since the name and budget status are already at the top.

As in Actual, an account's balance counts a split by its own total, even when its parts don't add up to it. So do the cleared balance in [Reconcile](reconcile.md), the account type totals on the Accounts screen (they equal the rows under them) and the running balance beside each transaction. The check that decides whether a closing account still holds money counts the parts, as Actual's does, and so do net worth, the on-budget and off-budget totals and reports.

### Quick actions

Four buttons sit under the balance:

- **Add**: add a transaction to this account.
- **Reconcile**: tick off a statement. See [Reconcile](reconcile.md).
- **Import**: import a statement file. See [Statement imports](../bank-sync/statement-imports.md).
- **Balance**: set the balance by hand. See [below](#update-the-balance).

They are off in read-only mode. A closed account has none of them, since Actual takes no new transactions in a closed account. Reopen it first.

### Register

Under the quick actions:

- **Scheduled**: the account's missed, due and upcoming scheduled transactions. See [Schedules](schedules.md).
- **To approve**: transactions whose notes carry `#unreviewed`, waiting for a look. See [To approve](#to-approve).
- **Recent activity**: the six newest transactions. Tap one to open it. Tapping one part of a split opens the whole transaction. Tap **See all** for the full register in [Activity](activity.md).

In the full register, each transaction shows the account's [running balance](activity.md#running-balance) after it, when the list is sorted newest first with no search text. As in Actual, account balances count every transaction whatever its date, so a payment dated next week already comes off the balance in the account list, the header, the totals, net worth and widgets.

An account with no transactions shows **No activity yet** with **Add transaction** and **Import statement**.

When recent imports look like they have the wrong sign, a notice under the quick actions offers to reverse them. See [Amounts with the wrong sign](../bank-sync/bank-connections.md#amounts-with-the-wrong-sign).

Further down, depending on the account's type and terms: [Payment readiness](credit-cards.md#payment-readiness), with **Pay this card** (see [Pay a card](credit-cards.md#pay-a-card)), and [Billing cycle](credit-cards.md#billing-cycle-and-statements) for a credit card, the [Loan](loans-and-deposits.md#loan-payoff) card, the account's note, the [Deposit](loans-and-deposits.md#term-deposits) card, and [Holdings](holdings.md). The last row opens **Account options**.

### Update the balance

Use this for an account nothing syncs, such as a house, a car or a loan, when you know what it is worth today.

1. Tap **Balance**.
2. Enter the **New balance**. Use the plus/minus button to make it negative, since some number pads have no minus key. On a card or loan, a positive balance is saved as money in credit, and the dialog says so.
3. Tandem shows the change, for example "Adds a $120.00 adjustment dated today."
4. Tap **Save**.

Tandem adds one transaction dated today with the note **Balance adjustment** and no payee or category, the way Actual's reconcile does. It compares with the balance as of today, so future-dated transactions don't count. If the number already matches, it says **That's already the balance.**

### Account note

Each account has an **Account note**, kept in Actual. Use it for who uses the account or what it's for.

### To approve

A transaction waits under **To approve** on its account while its notes carry Actual's `#unreviewed` tag. Tandem adds the tag to new transactions from [bank sync](../bank-sync/bank-connections.md#review-new-bank-transactions) when **Review new bank transactions** is on, from automations with **Review before adding** on, and from [payment notifications](../automations/payment-messages.md). Typing `#unreviewed` in a transaction's notes, here or in Actual, puts it there too.

The card shows a count of how many are **waiting, not in the register yet**. For each one:

- Tap it to open and edit it.
- **Approve** takes `#unreviewed` out of its notes and leaves the rest of the notes as they were. You can undo this.
- **Reject** deletes it. You can undo this.
- **Approve all** approves every waiting transaction as one change, with one undo.

The tag lives in Actual's data, so what's waiting is the same on every device and in Actual's web app. Removing `#unreviewed` from the notes anywhere approves the transaction.

## Account options

Open an account and tap the pencil at the top, or **Account options** at the bottom. From here you can:

- **Rename account**: tap the pencil next to the name, enter the new **Name** and tap **Save**. The name field is ready to type in, with the keyboard up. When the type comes from the name, such as an account renamed to Roth IRA, the new type shows and counts in totals at once, before the rename syncs.
- **Icon**: pick a symbol for the account, or **Automatic** to use the icon for its type. **Choose a photo** uses a square photo instead, which stays on this device. **Remove photo** goes back to the icon.
- **Type**: **Bank account**, **Savings**, **Credit card**, **Cash**, **Investment**, **Retirement**, **Crypto**, **Loan**, **Mortgage** or **Other**. Until you pick one, Tandem shows its guess with **Suggested from the name**: an account linked to a pension plan, such as a 401(k) or RRSP, is **Retirement**, and one holding only coins is **Crypto**. Coins don't change an account that holds stocks or funds, or one whose name or bank type says investment, brokerage or retirement. The type decides what [What counts in totals](settings.md#what-counts-in-totals) leaves out of net worth. The type is kept in Tandem's planning details, not in Actual.
- **Card network**: for a credit card, **Visa**, **Mastercard**, **American Express**, **Discover**, **JCB**, **Diners Club** or **None**. You pick it. Tandem never reads card numbers.
- **Balance** and **Budget status** are shown for reference: **On budget** (counts toward the budget) or **Off budget** (excluded from the budget).
- **Currency**: what the account holds. Tap it to open [Currencies](currencies.md).
- **Card terms** or **Loan terms**: shown for a credit card, loan or mortgage. See [Credit cards](credit-cards.md#card-terms) and [Loans and deposits](loans-and-deposits.md#loan-terms).
- **Foreign transaction fee**: what the account charges for each purchase in another currency, whether the fee gets its own line or stays in the amount, and the fee's category. See [Foreign transaction fees](currencies.md#foreign-transaction-fees).
- **Where is this used?**: how many transactions and rules use the account. Tap a count to open them.
- **Close account**, or **Reopen account** for a closed one.

With **Settings → Connected services → Show bank logos** on, linked accounts show their bank's logo unless you picked an icon or photo. Logos are saved on the device and checked for a new version once a week in the background. Turning the setting off deletes them and brings back the built-in icons.

### Close an account

1. Open **Account options** and tap **Close account**.
2. Tandem shows what still uses the account.
3. If the account still has a balance, choose an account under **Transfer balance to**. Tandem moves the balance there before closing. When a budget account's balance goes to an off-budget account, pick a **Budget category** too, as Actual requires. Other transfers have no category.
4. Tap **Close account**.

The dialog says what will happen. An account with no transactions is deleted, as in Actual: **This account has no transactions, so it will be deleted.** Otherwise Actual closes it and keeps its transactions, and unlinks its bank connection when it has one. If the account has future-dated transactions, Tandem says so and counts them in the balance to move.

To reopen a closed account, open it from **Closed accounts**, go to **Account options** and tap **Reopen account**.

## Debt and loan tracking

Credit cards, loans and mortgages can hold terms: APR, minimum payment and due day, and for cards a statement closing day, credit limit and debt category. Tandem uses them for payment readiness, card statements, loan payoff, the [debt payoff planner](debt-payoff.md), and **Card payments due** reminders for cards with a due day and a balance owed.

See [Credit cards](credit-cards.md) and [Loans and deposits](loans-and-deposits.md).

## Term deposits

Add a yearly rate, compounding, a monthly amount and a maturity date to a savings account to see what it will hold at maturity. See [Loans and deposits](loans-and-deposits.md#term-deposits).

## Investment holdings

Record what an off-budget investment account holds to see its market value, gain or loss and mix, and bring its balance in line. See [Holdings](holdings.md).

## Multi-currency accounts and exchange rates

Mark accounts that hold another currency and add exchange rates. Tandem shows their balances in their own currency and an approximate total in the budget's currency. Actual's balances never change. See [Currencies](currencies.md).
