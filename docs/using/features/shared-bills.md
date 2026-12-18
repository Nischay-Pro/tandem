# Shared bills

![Shared bills for a family phone plan and home internet with each person's share and payment status](../../images/screenshots/pages/page-shared-bills-light.webp)

**Shared bills** is for a bill you pay in full each month while others pay you back their part, like a family phone plan. Tandem finds each person's payment in your accounts by its tags and shows who has paid. Open it from **Shared bills** in the App Menu.

The bill and its people are a Tandem planning record. The tags on payments and the tagging rules live in Actual.

## Set up a shared bill

1. Tap **Add shared bill**.
2. Under **Bill**, enter a **Name** (for example "Phone plan").
3. Optionally enter **Shares due by day**, from 1 to 28. Before that day, the current month shows **Not due yet**. Without it, the current month is due from the 1st.
4. For each person (**Person 1**, **Person 2**, and so on), enter:
   - **Name**.
   - **Monthly share**: what they owe you each month.
   - **Payment text**: how their payment appears in your bank, for example "Zelle from Alex". Tandem uses it to tag their payments and to recognise them in suggestions.
   - **How often they pay**: **Monthly**, **Every 2 months**, **Every 3 months**, **Twice a year** or **Yearly**.
5. Tap **Add person** for more people, or **Remove** to take one out.
6. Tap **Save**. It needs a bill name and at least one named person.

## Edit or delete a bill

Open a bill and tap **Edit bill** under **Automatic tagging**. The screen is called **Edit shared bill**.

- Changing someone's **Monthly share** applies from this month. Earlier months keep the share that was owed then, so months already settled don't change.
- Someone you add to an existing bill owes from this month. Earlier months show **Not tracked** for them.
- A new bill starts in the month you create it. Earlier months show **Not tracked**.

To delete, tap **Delete bill** and confirm. The bill and its people are removed from Tandem. Payments stay in your accounts.

## Tags

Tandem gives each bill a tag made from its name, and each person a tag made from theirs. A bill named "Phone plan" gets `#phone-plan`, and Alex gets `#alex`. If a tag is already used by another bill or person, Tandem adds a number, such as `#alex-2`, so a payment is never counted for the wrong bill or person.

A payment counts toward someone's share when its notes carry both the bill's tag and that person's tag, and it is money in.

## Automatic tagging

The **Automatic tagging** card on a bill sets up Actual rules that add both tags to each person's payments as they arrive.

1. Fill in **Payment text** for everyone. Until then the card says who is missing it.
2. Tap **Create tagging rules**.

Each rule matches money in whose payee, as your bank sent it, contains that person's payment text, and adds the bill's and the person's tags to its notes. When every rule is made, the card says **Rules are set up for everyone**. If some fail, Tandem tells you how many were made — check Rules and try again.

Rules only tag new payments. To count an earlier one, tag it from the bill (see below) or add the tags to its notes.

If you change someone's payment text, the card asks for a new rule for them. Tandem doesn't remove the old rule from Actual — delete it under [Rules](schedules-and-rules.md#budget-rules) if you no longer want it.

## Read a bill

The bill's card shows each person for the last 6 months.

- A badge for this month: **Paid**, an amount such as "$20.00 of $40.00" when partly paid, **Not due yet**, **Not paid** or **Not tracked**.
- One dot per month, coloured the same way as the badge: green for paid, amber for partly paid, red for not paid, and grey for a month that doesn't apply, such as before the bill or the person started, a month between someone's payments, or this month before the due day. Screen readers read each dot as the month and its state, for example "December, not paid".
- A line under the name:
  - **Paid through** a month, when they have paid ahead past this month.
  - Otherwise **Paid in full N months in a row**, counting back from last month.
  - Otherwise their share a month.
  - "pays every N months" when they don't pay monthly.

The **Shared bills** list shows each bill with "N of M paid this month" and each person's share and badge.

## How payments are counted

Tandem adds up everything a person has paid for the bill and fills months in order, starting with the first month they owed:

- Each month is filled up to the share owed that month. What's left moves to the next month.
- A payment that covers two months fills both.
- A late payment fills the oldest unpaid month first.
- A payment before their first month counts from their first month.

A month is **Paid** when it is filled, and partly paid when it has some money but not the full share. An empty month before the person's first month is **Not tracked**.

For someone who pays every few months, the months in a payment cycle aren't counted as unpaid until the cycle's last month is due. For example, with **Every 3 months**, a missing payment only shows as **Not paid** in the third month, from the due day.

## Suggested payments

**Might be a share** lists up to 5 untagged deposits from the last two months whose amount is exactly 1 to 12 months of someone's share. Transfers and starting balances are left out.

If the payee or notes mention a person's name or payment text, only that person is offered. Otherwise everyone whose share fits is.

- Tap the person's button (for example **Alex’s**) to tag the payment for them. Tandem adds the bill's and the person's tags to its notes, the same way a tagging rule does, so it counts toward their share at once and syncs to Actual.
- Tap **Not a share** to stop suggesting that payment for this bill. Tandem remembers it with the bill, so it stays hidden after you leave the screen or restart the app.

Both show a notice with **Undo**. Nothing is tagged until you tap.

## Add a payment by hand

Tap a person on the bill to open **Add a payment**. Use it when their payment wasn't tagged by a rule, or they paid in cash.

**In an account** lists untagged money in from the last two months, with payments that fit their share first. Their subtitle says **matches their share** or how many months of their share it is. Tap one to tag it for them.

**Cash or other** adds a new transaction for money that never reached a bank:

1. Choose **Cash**, **Check** or **Other**.
2. Check the **Amount**. It starts at their monthly share.
3. Pick the **Date** and the **Account** you keep the money in. Only open, on-budget accounts are offered.
4. Tap **Add payment**.

The transaction has no payee or category. Its notes say how and from whom, for example "Cash from Alex", followed by the bill's and the person's tags.

## Remove a payment

**Recent payments** lists the last 8 tagged payments. Tap one that isn't a share and confirm **Remove**. Its tags come off, so it no longer counts toward anyone's share. The payment stays in your account.

## On Home

Add the **Shared bills** card to Home in [Customizable Home dashboard](navigation.md#customizable-home-dashboard). It appears once you have a bill. Each bill shows **Everyone has paid**, **Waiting on** the people who haven't paid or have partly paid, or **Not due yet**, with how many have paid. Tap a bill to open it.

## Read-only mode

In read-only mode you can view bills, but saving, tagging, removing payments and creating rules are turned off, and suggestions are hidden.
