# Crypto

![Crypto holdings with Bitcoin and Ether values entered by hand and their total](../../images/screenshots/pages/page-crypto-holdings-light.webp)

Track the coins you hold and what they're worth. Open it from the menu: **Crypto**. Holdings stay in Tandem's encrypted planning details and sync between your devices through the extension server when you use one. Actual sees only the balance updates you choose to make.

## Add a coin

1. Tap **Add coin**.
2. Tap **Choose a coin** and pick one. The list shows CoinLore's 300 most valued coins. Search by name or symbol.
   - With crypto prices on, **Search all coins for "…"** asks CoinLore about any other coin.
   - **Use "…"** adds a coin by the name you typed. It gets no prices from CoinLore, so enter its value by hand.
3. Enter the **Quantity**, such as 0.25.
4. Optionally enter **Value in EUR (optional)** (your budget's currency). Tandem uses this value while crypto prices are off or CoinLore has no price.
5. Optionally pick a **Linked account**: an open off-budget account, such as a tracking account for your wallet. An account holding only coins becomes **Crypto** unless you picked its type, while an investment or retirement account keeps its type.
6. Tap **Save**.

Tap a coin to edit it, or **Remove** it.

## Values

- Each row shows the quantity, the price in US dollars and the value. A coin with a value you entered says **Value you entered**. A coin with neither shows only its quantity.
- **Total value** adds up the coins in your budget's currency.
- CoinLore quotes prices in US dollars. Tandem converts them with your [exchange rates](currencies.md). Without a US dollar rate, coins are shown in US dollars and added up under **In US dollars**. Add a rate in Currencies, or turn on **Fetch exchange rates**: Tandem then also fetches the US dollar rate while you track coins.

## Prices

Crypto prices are off by default. Turn them on in **Settings → Connected services → Look up crypto prices**, or when setup asks about connections. While they're off, Tandem never contacts CoinLore and the screen shows **Look up prices on CoinLore**, which opens Connected services.

When they're on:

- Tandem looks up prices when you open **Crypto** and a price is more than 10 minutes old, at most once a minute. **Refresh prices** asks again. One request covers up to 100 coins, and requests are spaced apart, as CoinLore asks.
- Only CoinLore's coin IDs and the text you search for are sent. Never quantities, values or account details.
- The coin list is kept on this device for a week.
- The screen says when the prices are from: "Prices as of …. Data provided by [CoinLore](https://www.coinlore.com/)."

If a lookup fails, the last prices still count:

- "Couldn't reach CoinLore."
- "CoinLore is busy, so prices update later." Tandem waits 15 minutes before asking again.
- "CoinLore sent prices Tandem couldn't read."
- "CoinLore has no price for XYZ. Enter a value by hand instead."

## Update a linked account

Each account with linked coins gets its own card: **Value of linked coins** in the account's currency and its **Balance in Actual**. When they differ, **Update balance to match** adds one transaction dated today with the note **Balance adjustment**, through the usual pending changes, so you can undo it. When they match, the card says **Balance matches your holdings**. The row isn't offered while a linked coin has no value or no exchange rate.
