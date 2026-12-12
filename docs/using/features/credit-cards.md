# Credit cards

![Rewards credit card account scrolled to payment readiness, estimated interest and Pay this card](../../images/screenshots/pages/page-account-detail-rewards-credit-card-end-light.webp)

Set an account's **Type** to **Credit card** in [Account options](accounts.md#account-options) to get the card features below. Tandem also treats an account as a card when its terms say **Credit card**.

## Card terms

1. Open the card's **Account options** and tap **Card terms**. Until you add any, the row says **Add the APR, minimum payment and due day**.
2. Choose what the account is: **Credit card**, **Loan** or **Not a debt**.
3. For a card, choose **I carry a balance** or **I pay it in full each month**.
4. Fill in what you know. "Used to estimate payoff. Leave anything you don't know blank."
   - **APR (%)**, such as 19.99.
   - **Minimum payment**.
   - **Due day of the month**, 1 to 31.
   - **Statement closes on day**, 1 to 31. This turns on [Billing cycle and statements](#billing-cycle-and-statements).
   - **Credit limit**. The [debt payoff planner](debt-payoff.md) uses it to show how much credit is available and used.
   - **Debt category**: the budget category that holds debt carried over from earlier months, or **None, debt isn't carried**. See [Payment readiness](#payment-readiness).
5. Leave **Keep private** on to keep the terms on this device ("Others on this budget won't see it"). Turn it off to share them with others who use this budget in Tandem.
6. Tap **Save**.

The saved terms show as one line, for example "19.99% APR · $35.00 minimum · due on day 12". The same terms are used by the debt payoff planner and by **Card payments due** reminders (see [notifications](appearance.md#granular-notifications-and-quiet-hours)), which need a due day and a balance owed.

A day past the end of a short month, such as 31 in February, falls on that month's last day.

## Payment readiness

The **Payment readiness** card on the account screen shows how much the card owes and how much of that your budget already covers. It follows Actual's guide to credit cards in an envelope budget:

- Spending on the card from a funded category is already covered. That money sits in the category.
- Debt carried over from earlier months sits in the card's **Debt category** as a negative balance.

The card shows:

- **Balance owed**: what the card owes now.
- **Set aside to pay** ("Spent from funded categories"): the part of the balance your budget already covers. This is the balance owed minus the carried debt.
- **Carried debt**: the debt category's negative balance for the current month, up to the balance owed.
- **Estimated interest** ("A month at 19.99% APR, on debt that carries over"): one month's interest at the APR, which is the balance times the APR divided by 12. Tandem charges it on the carried debt, on nothing when you pay in full each month, or on the whole balance when it can't tell.

The card's status line says one of:

- **Nothing owed**.
- **Fully covered by your budget**: no carried debt.
- **$X carried as debt**.
- **Covered amount unknown**: Tandem can't tell carried debt apart. Either pick the card's **Debt category** in its terms (**Pick its debt category**), or choose **I pay it in full each month** so Tandem knows nothing carries over.

Limits:

- An off-budget card isn't paid from categories: "Off-budget cards aren't paid from categories, so only the balance is shown."
- A tracking budget doesn't set money aside, so only the balance is shown.
- The debt category is read for the current month only. While the budget shows another month, Tandem can't read it.
- For a card in another currency, Tandem converts the balance to the budget's currency first. Without a rate it says **No rate for EUR yet** (for example) and asks you to add one in [Currencies](currencies.md).

When the statement closing day is set and the latest statement is unpaid and not yet due, the card also compares that statement with what is set aside: "$40.00 short of the statement due Jan 12." or "Enough is set aside for the statement due Jan 12."

## Pay a card

Tap **Pay this card** on the card's **Payment readiness** card, or **Pay a card** in the [Card payments](home.md#card-payments) section on Home. Both are hidden in read-only mode and for off-budget cards.

1. Check the **Card**. Tap it to pay another open, on-budget card that owes something.
2. Pick an amount, or type one under **Amount**:
   - **Statement balance**: what is still owed on the latest statement, when **Statement closes on day** is set.
   - **Current balance**: everything the card owes now.
   - **Set aside in your budget**: what your budget already covers, the **Set aside to pay** line above. It isn't offered for a card in another currency.
3. Choose where the money comes from under **Pay from**. Only open on-budget accounts are listed.
4. Pick the date. It starts on **Today**. When the card's terms have a **Due day of the month**, **On the due date** picks its next due date: with a statement closing day, the latest statement's while it's unpaid, otherwise the open cycle's. **Another date** opens a calendar for any other day.
5. Tap **Pay** with the amount.

"A card payment is a transfer between your own accounts, so spending already budgeted on the card isn't budgeted twice." Tandem records it the way Actual records any transfer: one transaction leaves the paying account and one arrives in the card, each with the other account as its payee, linked to each other and without a category.

### A payment that's already there

Bank sync or a statement import may already have added the payment. Before you pay, Tandem looks for a transaction with exactly the same amount within 7 days of the chosen date that isn't a transfer, a split or reconciled: money arriving in the card, or money leaving the paying account. Imported transactions come first, then the closest date.

When it finds one, it says "Uses the payment already in Card on Nov 20 instead of adding another." Paying then turns that transaction into its half of the transfer and adds only the missing half. When both halves are already there, Tandem links the two, like Actual's **Make transfer**, and adds nothing. Tap **Add a new one** to record a separate transfer instead, and **Use the existing one** to go back.

A transfer Tandem adds is uncleared, so when the bank later sends the same payment, bank sync and statement imports match it instead of adding it again.

## Billing cycle and statements

Once **Statement closes on day** is set, the account screen shows a **Billing cycle** card. Its heading shows the next payment, for example "Due Jan 12 (9d)": the latest statement's due date while it is unpaid and not past due, otherwise the due date for the cycle that is open now. Without a due day it shows **Closing on day 24** instead.

- **Current cycle**: the days the open cycle runs, from the day after the last closing day to the next.
- **Statement due**: what is still owed on the latest statement.
- **Cycle spend**: charges in the open cycle so far.

Below that are the last six statements, newest first. Each shows the days it covers, its status (**Paid**, **Due** with the date, or **Unpaid** when there's no due day), what was charged and paid during it, and what was owed when it closed. Tap a statement to see its transactions in Activity.

How Tandem works these out from the card's transactions:

- A statement's balance is today's balance minus everything dated after the statement closed.
- A statement is paid when nothing was owed at closing, or when payments dated after it closed, up to the next closing day, add up to what was owed.
- The due date is the first due day after the statement closes.

Tandem never reads statements from your bank. These are estimates from the transactions in Actual.
