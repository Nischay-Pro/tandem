# Transactions

Add, edit, and review transactions, including splits, templates, and scanned receipts.

## Adding, editing, and protecting transactions

- **Fast entry**: Tap **Add transaction** to add expenses, income, or transfers between accounts with payee autocomplete, category lookup, date picker, cleared toggle, and notes.
- **Transaction details**: Tap a transaction to see it in full, then tap **Edit transaction** to change it.
- **Split transactions**: Divide a single transaction across multiple categories with a live remaining-amount indicator until the split balances to zero. After scanning a receipt, **Split by item** lists the items Tandem read, lets you send each to a category, spreads tax and discounts across them by price, and saves a standard Actual split.
- **Transaction Templates**: Save recurring or frequent purchases (such as a weekly coffee shop order or a multi-way paycheck split) as one-tap templates so you can log them in seconds.
- **Saved Activity searches**: Filter Activity by payee, category, account, date range, cleared status, or amount, and save frequent searches for one-tap reuse.
- **Reconciled transaction protection**: Tandem warns you before editing or deleting a reconciled transaction so your reconciled balance stays intact.

## Activity

The **Activity** tab lists your transactions, newest first, with each one's sync status.

- **Search and filter**: tap search to open **Search transactions**. Filter by payee, notes, tag, account, category, date, cleared, reconciled or approved status, transfers, amount, or whether it has a receipt photo. Save a search you use often.
- **Sort**: **Newest first**, **Oldest first**, **Highest amount**, **Lowest amount** or **Payee A–Z**.
- **Select several**: long-press a transaction, then tap others, or **Select all**.
  - Tap the pencil to **Set category**, **Set payee**, **Move to account**, **Mark cleared** or **Mark uncleared**, **Add tag** or **Remove tag**, **Link to schedule**, **Duplicate** them, or **Merge** two transactions with the same amount. The menu also shows the **Selected total**.
  - Tap delete to remove them. You can undo until the budget syncs.

Selecting isn't possible while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.

## On-device receipt OCR scanner

Capture a paper receipt with the camera or share a receipt photo directly into Tandem from another app. Tandem runs bundled on-device machine-learning models (`detect.tflite` and `read.tflite`) to extract the **total amount**, **merchant**, and **date** and prefill a new transaction. With **Keep receipt photos** turned on under **Settings → Receipt photos** (off by default), the photo is kept with the transaction: view, replace or remove it from the transaction's details, or add one to any transaction later. Choose the photo size and colour, how long photos are kept and a storage limit; the oldest photos are deleted first. Tandem stores it encrypted with your planning details, so it travels only through extension sync and Tandem backups and is never sent to Actual, which has no attachments. You can also share an order confirmation or e-receipt, as text, an HTML email, or a PDF, to fill in the merchant, date, total, and items the same way. See [Bank sync, statement imports, and backups](../bank-sync/receipt-scanning.md) for details.

## Transaction Review queue

The **Review** queue gathers newly imported, synced, or uncategorized transactions in one place so you can categorize, approve, split, or flag them quickly. You can also turn on **Count on the app icon** under **Settings → Notifications** to show a badge for how many transactions still need a category or approval.
