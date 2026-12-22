# Household

![Household screen explaining who can open the budget, who paid what and how to share it](../../images/screenshots/pages/page-household-light.webp)

**Household** helps you share a budget with the people you live with. Open it from **Household** in the App Menu.

Actual decides who can open a budget. Everyone who can sees the same accounts and transactions, and their changes sync to you. Tandem explains the steps, names the devices that make changes, splits this month's spending by whose account paid it, and keeps chosen goals and debts private.

## People with access

**People with access** lists the people Actual's user directory lets open this budget, each marked **Owner** or **Can open this budget**. Actual keeps a user directory only when the server uses OpenID sign-in, so the section is hidden on servers without one.

## Share this budget

**Share this budget** lists the steps for adding someone. The steps depend on your server:

1. **Turn on OpenID in Actual**: shown unless your server already uses OpenID. Actual shares budgets per person only with OpenID.
2. **Add them in Actual**: in Actual's settings, open the user directory and add the person.
3. **Give them this budget**: under User access for the budget, add them.
4. **They sign in with Tandem**: they enter your server address and sign in. The budget then shows up in their list. On a device you share, [only the person who saved the budget there can open it](../security/server-connections.md#several-people-on-one-device).
5. **Share the budget encryption password**: only for encrypted budgets. Tell them in person, never in the invite.
6. **Share planning details**: only when planning sync is on. Shared goals and debt details reach their device once it has the recovery key from **Settings** > [Planning recovery key](../security/app-lock.md#planning-recovery-key). See [Extension Sync](../tandem-extension.md).

Tap **Share an invite** to send a message with the budget's name and your server address. It never includes a password or key.

## Devices

**Devices** names the devices that change this budget. The names show in [Change history](change-history.md).

To name this device:

1. Tap **This device**. It says **Not named yet** until you name it.
2. Enter a **Name** (for example "Sam's phone"), up to 40 characters.
3. Tap **Save**.

Other devices that have been named are listed below as **Another device**. Names come from each device and aren't verified by Actual.

## Shared and private

**Shared and private** counts your savings goals and debt details:

- **Shared**: these reach every device on this budget. Until your server runs the [Tandem extension](../tandem-extension.md), they stay on this device too.
- **Private**: these stay on this device.

New goals and debts start private. To share one, turn off **Keep private** where you edit the goal or debt.

## Who paid what

**Who paid what this month** shows this month's spending by whose account paid it, and who owes whom to even out shared costs. Tap **Set up people and accounts** to start, or **Edit people and accounts** later. The setup screen is called **People and accounts**.

### Set up people and accounts

1. Under **People**, give each person a **Name**. The first time, Tandem fills in names from Actual's user directory when it has them. You need at least 2 people and can have up to 6. Tap **Add person** or **Remove**.
2. Optionally set each person's **Share of shared costs (%)**. Leave every share blank to split evenly, or give shares that add up to 100% (for example 60 and 40). Anything else shows **Shares must add up to 100%, or all be left blank.**
3. Under **Whose accounts**, pick a person or **Joint** for each open, on-budget account. Accounts start as joint. Removing a person makes their accounts joint again.
4. Under **Shared costs**, tick the categories whose spending is split between everyone, whoever paid. Income categories aren't listed.
5. Tap **Save**.

This setup is kept in Tandem's encrypted planning data. Nothing is written to Actual. To remove it, tap **Stop splitting** and confirm. People, account owners and shared categories are removed from Tandem. Your budget in Actual doesn't change.

### Read the month

For each person, the amount is what their own accounts spent this month. A line such as "Paid $80.00 of shared costs" shows how much of that was in shared-cost categories. **Joint accounts** shows what joint accounts spent, and how much of it was shared costs, which are already split.

The month follows your **Month starts on** setting and runs to today. Spending is counted as the [reports](reports.md#what-the-built-in-reports-count) count it:

- Off-budget accounts, transfers between budget accounts and income categories are left out. A categorized transfer to an off-budget account, such as a loan payment, counts as spending.
- A split transaction counts by its parts.
- A deposit with a category counts as a refund and lowers spending.
- A payment without a category isn't spending. A note says how many there are and their total.
- Amounts in another currency are converted into the budget's currency. If a currency has no exchange rate, a message names it.

### How settling up works

Only shared costs paid from someone's own account are settled. Joint-account spending is already shared.

1. Tandem adds up the shared costs each person paid from their own accounts this month.
2. It splits that total by everyone's share: evenly, or by the percentages you set. Leftover cents go to the largest remainders.
3. Each person's balance is what they paid minus their part.
4. The person who owes the most pays the person owed the most, and so on, until everyone is even.

Each result shows as "Alex owes Sam" with the amount. When no one owes anything, it says **All square**.

For example, with even shares, if Alex paid $300 of shared groceries from his own card and Sam paid $100 from hers, the total is $400 and each part is $200. Sam owes Alex $100.

Tandem doesn't record or track the settling payment.
