# Holdings

![Brokerage account scrolled to its holdings, with each fund's value and gain](../../images/screenshots/pages/page-account-detail-brokerage-end-light.webp)

Record what an investment account holds, such as shares, funds or ETFs, to see its market value, gain or loss and mix. Holdings stay in Tandem's encrypted planning details: "Kept in Tandem only. Actual sees just the balance updates."

## Start tracking holdings

Tandem offers **Track holdings** on an account whose **Type** is **Investment** or **Retirement** and that is **Off budget**. Set both in [Account options](accounts.md#account-options) if needed.

1. Open the account and tap **Track holdings**.
2. Fill in the holding:
   - **Ticker or name**, up to 40 characters, such as VTI or "Company pension".
   - **Shares or units**, such as 12.5.
   - **Total cost**: what you paid in total, such as 1250, in the account's currency.
   - **Price per unit (optional)**.
   - **Price currency**: a three-letter code such as USD. Leave it blank when the price is in the account's currency.
3. Tap **Save**.

Add more with **Add holding**. Tap a holding to edit it, or **Remove** it. Removing asks **Remove holding?**: "Tandem forgets this holding. Transactions in Actual stay as they are."

## The Holdings card

- **Market value**: the total value of the holdings in the account's currency. For an account in another currency, the approximate value in the budget's currency is shown under it.
- **Gain** or **Loss**: market value minus what you paid, with the percentage of what you paid. The row shows **Paid** and the total cost.
- One row per holding, largest first: its units and price, its share of the total ("34% of holdings"), and its value. A holding with no price is **valued at cost**.

A holding priced in a currency with no exchange rate shows **No rate** and is left out of the totals. Tandem says "Add an exchange rate for EUR to value every holding." (for example). Add rates in [Currencies](currencies.md). Prices in another currency are converted through the budget's currency.

## Update balance to match

Actual only knows the account's balance. When it differs from the holdings' market value, the card shows **Update balance to match** with the difference, for example "Adds a +$310.00 adjustment to this account in Actual".

Tap it and Tandem asks first, showing your balance, the holdings value and the difference. Confirm to add one transaction dated today with the note **Balance adjustment**, the way Actual's reconcile updates an asset's value. Tandem compares with the balance as of today. When they match, the row says **Balance matches your holdings**. The row isn't offered while a holding is missing a rate.

## Prices

Prices are entered by hand unless you turn on **Settings → Connected services → Look up investment prices**. It is off by default. When it is on:

- Tandem looks up a price for each holding whose **Ticker or name** looks like a ticker (letters, digits and `.`, `=`, `^` or `-`), at most once a day, when you open the account.
- Only tickers are sent, to Yahoo Finance.
- A fetched price replaces the price you entered for that holding. If Yahoo Finance quotes a different currency, Tandem sets the **Price currency** to it.

While it is off and a holding looks like a ticker, the card shows **Look up prices by ticker** ("Off. Turn on Look up investment prices in Connected services."). Tap it to open Connected services.

If a lookup fails, prices you entered still count:

- "Couldn't reach Yahoo Finance."
- "Yahoo Finance is busy, so prices update later."
- "Yahoo Finance sent prices Tandem couldn't read."
- "Yahoo Finance has no price for XYZ. Enter one by hand instead."
