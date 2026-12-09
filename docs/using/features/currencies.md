# Currencies

Actual keeps each budget in one currency. In Tandem you can mark accounts that hold another currency and add exchange rates. Tandem then shows those balances in their own currency and an approximate total in the budget's currency. Actual's balances never change, and converted values are estimates.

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
2. Enter how many of the budget's currency one unit is worth, in the field **1 EUR in USD** (for example). Use the rate from your bank or a rate site.
3. Set **As of** to the day you checked. It starts at today.
4. Tap **Save rate**.

Earlier rates are kept. The form lists the last five under **Earlier rates**. Saving a rate for a day that already has one replaces it.

To remove the latest rate, tap **Remove rate** and confirm **Remove this rate?** Earlier rates stay.

## What converted values mean

Tandem converts with each currency's latest rate. A rate entered the other way round, such as USD to EUR, is used inverted.

- **Net worth** on this screen and on Accounts is the total of all open accounts in the budget's currency. On this screen its detail names the oldest rate date used: "Approximate, in USD with rates from Nov 21, 2026" (for example).
- If a currency has no rate, its accounts are left out of the total and Tandem says "Add a rate for EUR to include those accounts in the total."
- Group totals on Accounts, an account's balance in the budget's currency, [payment readiness](credit-cards.md#payment-readiness) and [holdings](holdings.md) use the same rates.

## Fetch rates automatically

Turn on **Settings → Connected services → Fetch exchange rates** to pull daily reference rates from [Frankfurter](https://www.frankfurter.app). Only currency codes and dates are sent, never amounts. You can also point Tandem at your own self-hosted Frankfurter `/v2` server. It is off by default.

When it is on, the **Exchange rates** section says "Fetched daily from Frankfurter, or entered by you" (or "your server"), and shows when rates were **Last fetched** or what went wrong. Before the first fetch it says "Tandem fetches rates the next time this budget opens or syncs." You can still enter rates by hand.
