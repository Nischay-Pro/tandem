# Currencies

![Currencies screen listing each account's currency](../../images/screenshots/pages/page-currencies-light.webp)

Actual keeps each budget in one currency. In Tandem you can mark accounts that hold another currency and add exchange rates. Tandem then shows those balances in their own currency and an approximate total in the budget's currency. Actual's balances never change, and converted values are estimates.

If the budget itself is in yen, won or rial, update Actual to 26.12 before using Tandem with it. See [Budgets in yen, won or rial](../../concepts/actual-compatibility.md#budgets-in-yen-won-or-rial).

## Open Currencies

- From the App Menu, open **Currencies** ("Accounts in other currencies").
- From an account's **Account options**, tap **Currency**.
- On the Accounts screen, tap the **Net worth** row. It appears once any open account is in another currency.

## Set an account's currency

**Account currencies** lists every open account with its balance and currency. The budget's own currency shows as, for example, **USD · Budget**.

1. Tap an account.
2. Pick its currency. The budget's currency is first (**The budget's currency**), followed by USD, EUR, GBP, CAD, AUD, NZD, INR, JPY, CHF, SEK, NOK, DKK, PLN, CZK, HUF, BRL, MXN, SGD, HKD, CNY, KRW, ZAR, AED, ILS and TRY. **Current** marks the one in use.
3. If there's no rate yet for that currency, Tandem opens the rate form so you can add one.

The account's currency is kept in Tandem's planning details, not in Actual.

## Add or change a rate

Under **Exchange rates**, each currency in use shows its latest rate, such as "1 EUR = 1.08 USD", and its date (**As of**). A fetched rate adds **Fetched**. A currency with no rate says **No rate yet · Tap to add one**.

1. Tap a currency.
2. Enter how many of the budget's currency one unit is worth, in the field **1 EUR in USD** (for example). The rate keeps every decimal you type, up to 17. Use the rate from your bank or a rate site.
3. Set **As of** to the day you checked. It starts at today.
4. Tap **Save rate**.

Earlier rates are kept. The form lists the last five under **Earlier rates**. Saving a rate for a day that already has one replaces it.

To remove the latest rate, tap **Remove rate** and confirm **Remove this rate?** Earlier rates stay.

## What converted values mean

Tandem converts with each currency's latest rate. A rate entered the other way round, such as USD to EUR, is used inverted.

- **Net worth** on this screen and on Accounts is the total of all open accounts in the budget's currency, the same total Home shows. On this screen its detail names the oldest rate date used: "Approximate, in USD with rates from Nov 21, 2026" (for example).
- If a currency has no rate, its accounts are left out of the total and Tandem says "Add a rate for EUR to include those accounts in the total."
- Group totals on Accounts, an account's balance in the budget's currency, [payment readiness](credit-cards.md#payment-readiness) and [holdings](holdings.md) use the same rates.

## Fetch rates automatically

Turn on **Settings → Connected services → Fetch exchange rates** to pull daily reference rates from [Frankfurter](https://www.frankfurter.app). Only currency codes and dates are sent, never amounts. You can also point Tandem at your own self-hosted Frankfurter `/v2` server. It is off by default.

When it is on, the **Exchange rates** section says "Fetched daily from Frankfurter, or entered by you" (or "your server"), and shows when rates were **Last fetched** or what went wrong. Before the first fetch it says "Tandem fetches rates the next time this budget opens or syncs." You can still enter rates by hand.

## Enter an amount in another currency

When you pay in another currency, such as €42.50 on a dollar card, you can type the amount as it was on the receipt. Tandem saves the transaction in the account's currency.

1. Add or edit a transaction. Next to the type, tap the currency. It starts at the account's currency.
2. Pick a currency. The list starts with **The account’s currency**, then the last five currencies you used, most recent first (**Recent**), then **All currencies** by code. Each row leads with the flag of the country that issues the currency, or the EU flag for the euro, and shows its code, name and symbol. Currencies shared by a group of countries without one flag, such as the CFA franc, show a coin instead. Search by code, name or country, such as "EUR", "yen" or "Germany". The list is built into Tandem, so searching needs no connection. **Recent** is kept with the budget's planning details, so every device that shares them through [extension sync](../tandem-extension.md) sees the same list.
3. Type the amount with the keypad. It uses that currency's decimals, so yen have none and Kuwaiti dinars have three. If you already typed a number, it stays and changes currency.

An **Exchange rate** card shows the rate, such as **1 EUR in USD**, and the amount **Charged in USD**. You can change either one:

- Type the rate your bank used, and Tandem works out the amount charged.
- Type the amount on your statement, and Tandem works out the rate.

Under the rate, Tandem shows where it comes from:

- **Market rate · (date)**: the rate Tandem looked up for that day. Tap it to read what it means. It's the mid-market rate, and banks usually charge a little more, so change it to match your statement.
- **Saved rate · (date)**: a [rate you saved](#add-or-change-a-rate) in Tandem.
- **Your rate**: a rate you typed, or one worked out from the amount charged. Tap **Use market rate** or **Use saved rate** to go back to the rate Tandem found and convert the amount with it again.

Amounts are converted exactly and rounded to the account currency's smallest unit, halves away from zero. Splits and transfers use the converted amount.

### Where the rate comes from

- With [Fetch exchange rates](#fetch-rates-automatically) on, Tandem looks up the rate for the transaction's date, or the latest rate for today, and marks it **Market rate**. Only the two currency codes and the date are sent. Changing the date or currency looks it up again, but never replaces a rate you typed. Tap **Look up the rate** to replace it.
- With fetching off, Tandem never looks a rate up. It says "Fetching exchange rates is off" and uses a [saved rate](#add-or-change-a-rate) for that day if you have one. Otherwise, type the rate.
- When the device is offline or the lookup fails, Tandem says so and works the same way as with fetching off.

When there's no rate at all, Tandem asks **What rate did your bank use?**, says why it has none and puts the cursor in the rate field. Type the rate or the amount charged, then tap **Use this rate**. Until there's a rate, **Save** opens this question again with "Add a rate to save this transaction."

### Foreign transaction fees

Many cards charge a fee on each purchase in another currency. Tell Tandem what an account charges, and it adds the fee whenever you type an amount in another currency on that account.

1. Open the account's [Account options](accounts.md#account-options) and tap **Fee and how it’s recorded** under **Foreign transaction fee**.
2. Enter the **Percent of each purchase**, such as 3 or 2.75, a **Flat fee per purchase** in the account's currency, or both.
3. Under **How to record the fee**, pick **Ask when saving**, **Own line** or **In the amount**.
4. Tap **Fee category** to pick the spending category a fee on its own line goes in.
5. Tap **Save fee**. The change shows in [Change history](change-history.md) and can be undone.

Tandem works the fee out from the converted amount: the percent of it, rounded to the account currency's smallest unit with halves away from zero, plus the flat fee. It applies to spending only, and **Charged in USD** (for example) then includes the fee.

The **Exchange rate** card shows the **Foreign transaction fee in USD** and its **Fee label**, such as "Foreign transaction fee · 3%" or "Foreign transaction fee · 3% + $0.50". You can change both for one transaction. Once you type the fee, Tandem stops working it out for that transaction.

The first time a fee applies on an account set to **Ask when saving**, **Save** asks "Record the foreign transaction fee as its own line or include it in the amount?":

- **Record it as its own line** splits the transaction: the purchase stays in its category and the fee gets its own line in the fee category, so fees add up in reports. If the account has no fee category yet, Tandem asks you to pick one and keeps it for the account.
- **Include it in the amount** keeps one amount that includes the fee.

**Remember for this card** starts checked. With it checked, your answer becomes the account's choice, which you can change later in **Account options**. Uncheck it to be asked again next time.

On a new transaction, the **Record the fee as its own line** switch on the **Exchange rate** card changes the choice for that transaction only. If you split the transaction yourself, Tandem leaves your lines as they are, and the fee is part of the total you split.

The fee settings are kept in Tandem's planning details, not in Actual.

### How it's kept

Actual has no field for this, so Tandem adds it to the end of the transaction's notes, for example:

```text title="FX tag in transaction notes"
Dinner in Paris [FX EUR 42.50 @ 1.0853 USD]
Dinner in Paris [FX EUR 42.50 @ 1.0853 USD + 1.38 Foreign transaction fee · 3%]
```

That reads as 42.50 euros at 1.0853 dollars each. The second line also keeps a foreign transaction fee of 1.38 dollars and its label. The notes field in the editor hides this part. When you edit the transaction later, Tandem shows the amount in euros again with the rate it was saved with ("The rate saved with this transaction."). Changing the date doesn't change that rate. Picking the account's currency again takes it out of the notes.

With **Hide amounts** on ([Privacy mode](../security/privacy-mode.md)), transaction lists and details show the foreign amount and the fee as •••.
