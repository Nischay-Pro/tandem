# Order matching

![Order matching with an Online Marketplace order ready to confirm against its transaction](../../images/screenshots/pages/page-retail-orders-light.webp)

Import the order history a store lets you download, and Tandem matches each order to the bank transaction that paid for it. Confirm a match and the transaction is split by item, each item in its own category. Everything happens on this device: Tandem never signs in to a store or sends your orders anywhere.

## The order matching screen

Open the menu and tap **Match store orders**. The screen lists what is waiting:

- **Ready to confirm**: orders that match exactly one transaction. Tap one to check its items, or tap **Confirm all matches** to confirm every one at once.
- **Choose a transaction**: orders that more than one transaction could be. Tap one, then tap the transaction that paid for it.
- **Not matched yet**: orders with no transaction of the same amount near the order date. Sync your bank or import a statement, and they match once the transaction arrives. Tap the eye icon to **set aside** an order you don't want to match, such as one paid in cash.
- **Set aside**: orders you set aside. Tap the icon again to bring one back.

Nothing changes in your budget until you confirm. When every order in a file is matched or set aside, **Remove finished orders** clears them from the screen.

## Import an order history

1. Download the order history from the store (see [below](#get-your-order-history)).
2. Tap **Import order history** and choose the CSV file.
3. Amazon files are read straight away. For other stores, a **Read this file** sheet opens: type the store's name as it appears on your bank statement, choose which column holds the **Order date**, **Item**, **Item price** or **Order total**, and any other columns the file has. Turn on **Dates put the day first** for dates such as `31/12/2026`. The sheet shows how many orders it found — tap **Import orders**.

Tandem remembers the columns for each store, so the next file from the same store reads the same way. Importing the same file again updates the orders already there instead of adding them twice. Orders older than two years are left out.

## How orders are matched

Each charge is matched to a transaction with exactly the same amount, from 3 days before the charge to 10 days after it (30 days for refunds). A transaction whose payee looks like the store (for example `AMZN Mktp` for Amazon), or whose account, payee or notes carry the card's last four digits, is preferred.

- **Several shipments**: an Amazon order that shipped in parts is matched charge by charge, since Amazon charges each shipment separately. If the bank shows one charge for the whole order, that matches too.
- **Several orders in one charge**: two or three orders that together add up to one transaction from the store are matched together.
- **Refunds**: Amazon's refund file is read too, and each refund is matched to a deposit of the same amount.
- **Gift cards and split payments**: when an order was paid partly with a gift card or another card, a smaller transaction from the store is offered under **Choose a transaction** with "Paid in part another way".

Transactions that are already split, or already carry an order, aren't matched again.

## Confirm a match

Tapping an order shows its items as they will be written. Each item gets its share of the transaction's amount by price, so tax, shipping and discounts are spread over the items, and the shares always add up to the transaction.

Each item starts in a suggested category: the one you chose for the same item from this store before, else the category a rule on notes would give it, else the category you usually use with the payee. Tap an item to choose another category, then tap **Confirm match**.

- An order with two or more items becomes a [split](../features/transactions.md#split-a-transaction), one line per item with the item's name in the line's notes.
- An order with one item sets the transaction's category, if it has a suggested one.
- The transaction's notes get a tag such as `order:114-1234567-1234567`, so the same order is never applied twice, even after importing the file again.

Confirming sends the change through the outbox like any other edit, with one **Undo** for everything you confirmed. Earlier confirmations can be undone from [Change history](../features/change-history.md). Order matching can't be used while [read-only mode](../security/app-lock.md#lock-editing-read-only-mode) is on.

Imported orders, the columns for each store, orders you set aside and the categories you chose are kept with your encrypted planning details, never in Actual.

## Get your order history

### Amazon

1. Sign in to Amazon in a browser, open **Your Account**, then **Data and privacy → Request your data**.
2. Choose **Your Orders** and submit the request. Amazon emails you when the data is ready, which can take a few days.
3. Download the archive and unzip it. Import `Retail.OrderHistory.1.csv` from the `Retail.OrderHistory.1` folder. For refunds, also import the refunds file from the same archive: the one with **Order ID**, **Refund Amount** and **Refund Date** columns.

### Target

1. Sign in at target.com and open **Account → Orders**.
2. Target doesn't offer a CSV download of orders. Copy the orders you want into a spreadsheet with columns for the date, order number, item, price and total, and save it as CSV. A data file you get from Target in CSV form works the same way.
3. Import the file and map its columns in **Read this file**. Type `Target` as the store.

### Costco

1. Sign in at costco.com and open **Orders & Purchases**. Warehouse receipts and online orders are both listed there.
2. Costco doesn't offer a CSV either. Copy the orders you want into a spreadsheet with the date, item, price and order total, and save it as CSV.
3. Import the file and map its columns. Type `Costco` as the store so it matches the payee on your card statement.

### Other stores

Any CSV file with a header row works if it has an order date and either an item price or an order total. An order number column groups items into orders. Without one, rows with the same date and total are one order. A **Charge or ship date** column matches each shipment to its own charge, and a **Payment method** column with the card's last four digits helps pick the right transaction.
