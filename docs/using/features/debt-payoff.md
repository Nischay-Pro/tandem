# Debt payoff

![Debt payoff plan with the debt-free date, payoff chart and extra payment choices](../../images/screenshots/pages/page-debt-payoff-light.webp)

**Debt payoff** plans paying off every debt and compares two ways to do it: highest interest first (the avalanche method) and smallest balance first (the snowball method). It shows when you'd be debt-free, the interest you'd pay, and how much paying extra saves.

Open it from the App Menu: **Debt payoff**.

## Which debts are included

Every open account with a balance owed, such as a credit card or loan, appears under **Your debts**, unless you've marked it **Not a debt**.

To be planned, a debt needs an APR and a minimum payment. Cards you pay in full each month are listed as **Paid in full each month · no interest** and left out of the plan. Debts still missing an APR or a minimum are left out too, and the top of the plan says how many, such as **Not counting 1 debt without details**.

- **No debts to plan**: no open account has a balance owed.
- **Add your debt details**: you have debts, but none has both an APR and a minimum yet. Tap one under **Your debts** to add them.

Accounts in another currency are converted to your budget's currency. If a rate is missing, Tandem says which currency needs one and leaves those accounts out.

## Debt details

Tap a debt under **Your debts** or **Payoff order** to set its details. Leave anything you don't know blank.

- Choose **Credit card**, **Loan** or **Not a debt**. Tandem suggests one from the account's type.
- For a credit card, choose **I carry a balance** or **I pay it in full each month**.
- **APR (%)**: the yearly interest rate, such as 19.99.
- **Minimum payment**: what you pay each month at the least.
- **Due day of the month**.
- For a credit card, also **Statement closes on day**, **Credit limit** and **Debt category**.
- **Keep private** keeps these details on this device, so others on this budget won't see them.

Tap **Save**. Debt details are a Tandem planning record. Nothing is written to Actual. They sync end-to-end encrypted when you use the [Tandem Extension](../tandem-extension.md).

For a credit card you carry a balance on, **Your debts** also shows what paying only the minimum would cost: how many months and how much interest. If the minimum doesn't cover the interest, Tandem says so. Paying more than the minimum is the only way down.

## Choose a strategy and an extra amount

1. Choose **Highest interest first** (the default) or **Smallest balance first**.
2. Under **Extra each month**, choose how much to pay on top of the minimums: **None** or one of five amounts scaled to your minimums. Tandem starts on **None** until you choose an amount. It keeps both choices when you leave the page, until you close the app, switch servers or someone else signs in.

**Highest interest first** (avalanche) puts the extra on the debt with the highest APR. When two have the same APR, the smaller balance goes first. It usually costs the least interest.

**Smallest balance first** (snowball) puts the extra on the smallest balance. When two are the same size, the higher APR goes first. You clear whole debts sooner, which some people find keeps them going.

## How the plan is worked out

Tandem works month by month until every debt is paid:

1. Each debt is charged a month's interest: its balance times its APR, divided by 12.
2. Every debt gets its minimum payment, or what's left if that's less.
3. The rest of your monthly payment goes to the first debt in the order. Your monthly payment is all your minimums plus the extra.
4. When a debt is paid off, its minimum isn't dropped: it rolls into paying the next debt in the order. Your monthly payment stays the same until you're debt-free.

If the payments never cover the interest, or the plan would run past 50 years, Tandem shows no payoff date.

Estimates use only the APR and minimums you entered, compounded monthly. Promotional rates and fees aren't included.

## Your plan

At the top, **Debt-free by** shows the month your last debt is paid off, with how many months that takes and the total interest. If some debts have no APR or minimum yet, a line under it says how many the plan doesn't count. **Already debt-free** means nothing is left to pay. **Not with these payments** means the payments don't cover the interest. Add more each month.

The chart shows the **Total owed each month until debt-free**. Drag across it to see what you'd owe after a given month.

The tiles under it compare:

- **Interest saved** **vs minimums only**: the interest your plan saves against paying only the minimums. If the minimums alone would never pay off your debt, the tile shows **Minimums alone**: **Never paid off**.
- With more than one debt, the other strategy (**Smallest first** or **Highest APR first**): how many months it would take, and whether it **saves** or **costs** more interest than the one you chose.

## Payoff order

**Payoff order** lists your debts in the order the extra goes to them, each with the month it's **Paid off**, its APR and its minimum.
