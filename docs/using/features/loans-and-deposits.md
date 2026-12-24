# Loans and deposits

![Car loan account scrolled to its month-by-month payoff schedule](../../images/screenshots/pages/page-account-detail-car-loan-end-light.webp)

Loans and mortgages can show their payoff and record a payment split into principal, interest and escrow. Savings accounts can be set up as term deposits to see what they will hold at maturity.

## Loan terms

1. Set the account's **Type** to **Loan** or **Mortgage** in [Account options](accounts.md#account-options).
2. Tap **Loan terms**. Until you add any, the row says **Add the APR, minimum payment and due day**.
3. Keep **Loan** selected (the other choices are **Credit card** and **Not a debt**).
4. Enter the **APR (%)** and the **Minimum payment**, which is the monthly payment. Optionally enter the **Due day of the month**.
5. Leave **Keep private** on to keep the terms on this device, or turn it off to share them with others who use this budget in Tandem.
6. Tap **Save**.

The [debt payoff planner](debt-payoff.md) uses the same terms.

## Loan payoff

Once a loan has an APR and a minimum payment and still owes money, its screen shows a **Loan** card ("From its APR and monthly payment"):

- **Paid off in** a month and year, with how many more payments that takes and the total interest still to pay.
- **Extra each month**: type an amount on the keypad that opens at the foot of the page to see "Paid off 8 months sooner, saving $1,240.00 in interest." (for example).
- The next 12 months: for each, how much of the payment is interest and how much is principal, and the balance left after it. With an extra amount entered, these rows include it.

How it's worked out: each month, interest is the balance times the APR divided by 12. The payment covers that interest first, and the rest reduces the balance. The first payment is next month. The last payment is only what is left.

If the monthly payment doesn't cover a month's interest, the card says "The monthly payment doesn't cover the interest, so this loan wouldn't be paid off."

Tandem never reads your lender's schedule. Escrow, fees and rate changes aren't in the estimate.

## Record a loan payment

1. On the **Loan** card, tap **Record a payment** ("Principal, interest and escrow").
2. Choose the account it is **Paid from**. Only open on-budget accounts are listed.
3. Check the **Principal** and **Interest**. They are this month's split of your minimum payment, from the schedule above.
4. When the loan is off budget, the payment leaves the budget, so you can pick its **Budget category (optional)**. It defaults to **Uncategorized**.
5. Optionally enter **Escrow (optional)**, such as property tax or insurance paid with the payment.
6. Tap the **Record** button. It shows the total, such as **Record $1,250.00**.

Tandem adds, dated today:

- A transfer of the whole amount from the paying account into the loan, with the note **Loan payment**.
- An interest charge in the loan account, with the note **Loan interest**.
- An escrow charge in the loan account, with the note **Loan escrow**, when you entered one.

So the loan's balance falls by the principal only. The sheet explains this: the whole amount moves into the loan, and the interest and escrow are then charged there.

If one of these can't be saved, Tandem keeps track of what was already added. The Loan card then shows **Finish recording a payment** ("Some of it isn't recorded yet"), and the sheet says the transfer is recorded. Tap **Record** again to add the rest. Nothing is added twice.

## Term deposits

Tandem shows **Set up as a deposit** ("Add its rate and maturity to see how it grows") on a **Savings** account. Use it for fixed-term deposits, CDs, GICs, recurring deposits or any savings with a known rate.

1. Tap **Set up as a deposit**.
2. Enter the **Yearly rate (%)**, such as 7.25.
3. Choose how often interest is added: **Monthly**, **Quarterly** or **Yearly**.
4. Optionally enter an amount **Added each month**.
5. Optionally set the date it **Matures on**. Leave it as **No maturity date** to see the next year.
6. Tap **Save**.

The deposit's terms are kept in Tandem's planning details. Actual sees only the account's transactions.

### The Deposit card

The **Deposit** card shows the rate, such as "7.25% a year, compounded quarterly", and:

- **At maturity** with the date, or **In a year** without one: the projected balance, with the interest earned and the total added each month.
- The projected balance every three months (every year for terms over two years), up to eight rows.
- **Edit deposit** to change or **Remove** the terms. Removing asks **Remove deposit terms?** first. The account itself isn't touched.

How it's worked out:

- It starts from the account's balance today. The principal is whatever the account holds.
- Each month's amount goes in at the start of the month.
- Interest is earned each month at the yearly rate divided by 12, and added to the balance at the end of each compounding period.
- The projection runs in whole months from this month to the maturity month. Interest from a period that hasn't ended by then isn't added.

Tandem never adds interest to Actual. Record it when your bank pays it, or use [Update the balance](accounts.md#update-the-balance).
