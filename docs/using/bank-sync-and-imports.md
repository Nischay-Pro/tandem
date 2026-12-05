# Bank sync, statement imports, and backups

For anyone connecting bank accounts, importing bank statements, scanning paper receipts, or protecting their budget with automatic backups in Tandem.

---

## Bank connections

Tandem uses your Actual Budget server’s built-in bank sync support, so your banking credentials and tokens stay with your own Actual server and the provider you choose — never with Tandem’s developer.

### Supported bank sync providers

Tandem supports all five bank sync providers available in Actual Budget:

| Provider           | Region                  | How linking works                                                    |
| ------------------ | ----------------------- | -------------------------------------------------------------------- |
| **SimpleFIN**      | United States & Canada  | Connect using a SimpleFIN Bridge setup token.                        |
| **GoCardless**     | Europe & United Kingdom | Link banks through GoCardless Bank Account Data via browser sign-in. |
| **Enable Banking** | Europe & United Kingdom | Link European banks through Enable Banking via browser sign-in.      |
| **Pluggy.ai**      | Brazil                  | Connect Brazilian bank accounts via Pluggy.ai credentials.           |
| **Akahu**          | New Zealand             | Link New Zealand accounts through Akahu.                             |

### Per-budget vs. server-level credentials

Depending on the provider and your Actual server setup:

- **Server-level credentials** (such as GoCardless secret ID/key or Enable Banking app credentials) are configured once on your Actual server and shared by budgets on that server.
- **Per-budget credentials** (such as a SimpleFIN token or per-budget account links) are stored inside the budget itself so each budget can link its own institutions.

### Linking an account in Tandem

1. Open an account (or open **Bank sync** from the App Menu) and choose **Link bank account**.
2. Select your provider.
3. For browser-based providers (**GoCardless**, **Enable Banking**), Tandem opens your device’s browser to complete bank authorization, then returns you to Tandem to map the remote bank account to an Actual account.
4. For token-based providers (**SimpleFIN**, **Pluggy.ai**, **Akahu**), enter or confirm your credentials and pick the matching bank account.

Once linked, Tandem runs bank sync on your configured schedule during background syncs, or on demand whenever you tap **Sync bank** on an account or in Sync Center. Newly downloaded transactions automatically run through your Actual **Budget rules** and land in your **Review** queue if they still need a category.

### Configurable sync intervals

Under **Settings → Sync preferences**, you can configure how often Tandem syncs in the background and which network it uses under **Sync over** (**Wi-Fi**, **Mobile**, or **Both**). Manual **Sync now** and on-demand bank syncs are always available on any connection.

### Troubleshooting bank connection failures

Turn on **Settings → Notifications → Bank sync failures** to be alerted immediately when a linked account cannot sync. Tandem translates provider error codes into plain-language next steps:

| Error                                          | Meaning                                                                                               | What to do                                                                                                                                     |
| ---------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `ITEM_LOGIN_REQUIRED` / `INVALID_ACCESS_TOKEN` | Your bank session expired or requires re-authentication (common every 90 days in EU/UK Open Banking). | For browser-linked banks, tap **Reconnect** in Tandem to sign in at the bank again. For other providers, refresh the link in Actual’s web app. |
| `RATE_LIMIT_EXCEEDED`                          | The bank asked to wait before syncing again.                                                          | Wait for the bank’s rate-limit window to reset, then tap **Try again**.                                                                        |
| `ACCOUNT_NEEDS_ATTENTION`                      | Your bank requires you to accept updated terms or resolve a notice.                                   | Sign in to your bank’s website or app, clear the prompt, then try syncing again.                                                               |
| `NO_ACCOUNTS` / `ACCOUNT_MISSING`              | The bank no longer shares this account.                                                               | Re-authorize the connection and ensure the account is still checked, or unlink it if the account was closed.                                   |
| `UNREADABLE_TRANSACTION`                       | The provider returned a malformed transaction payload.                                                | Tandem skips that sync so no corrupt data is saved. Try again later; if it persists, sync once from Actual’s web app.                          |

---

## Statement imports (100% on-device)

If you prefer not to link a bank — or your bank is not covered by a sync provider — you can import bank statements directly into Tandem. All parsing, column mapping, and duplicate detection run **100% on this device**.

### Supported file formats

- **CSV** (`.csv`) — with interactive column mapping (date, payee, notes, inflow/outflow or signed amount, delimiter, and date format)
- **TSV** (`.tsv`) — tab-separated statements
- **OFX** (`.ofx`) — Open Financial Exchange files
- **QFX** (`.qfx`) — Quicken Financial Exchange files
- **QIF** (`.qif`) — Quicken Interchange Format files

### How to import a statement

You can bring a statement file into Tandem in three ways:

1. **In-app file picker**: Open the target account (or **Import statement** from the App Menu) and choose a file from local storage or cloud drives.
2. **Android Open-with / Share sheet**: Download a statement from your bank’s app or browser, tap **Share** or **Open with**, and choose **Tandem** (supports both `ACTION_VIEW` and `ACTION_SEND`).
3. **iOS Files, Mail, or drag-and-drop**: Open a statement attachment from Mail or the Files app and share it to Tandem, or drag and drop the file directly into Tandem on iPad.

### Preview and duplicate matching

Before any transaction is saved to your budget:

1. **Preview**: Tandem parses the file on this device and shows every detected transaction with its date, payee, and amount. For CSV/TSV files, you can adjust column mappings, flip inflow/outflow signs, or skip header rows on the fly.
2. **Duplicate matching**: Tandem compares every incoming row against your local account register (checking imported IDs, dates, amounts, and payees) and flags likely duplicates automatically so you do not import the same charge twice.
3. **Review and confirm**: Toggle individual rows on or off, then confirm to queue the selected transactions as local edits. They sync to Actual on the next sync just like any other transaction, and Actual’s rules apply automatically.

---

## On-device receipt scanning

Tandem includes an offline **Receipt OCR Scanner** built directly into the transaction editor and accessible from app shortcuts, widgets, and iOS Control Center (`Scan receipt`).

- **Camera capture**: Tap **Scan receipt** when adding a transaction to photograph a paper receipt.
- **Share a photo**: Share an existing receipt photo or screenshot from your gallery or another app directly into Tandem.
- **100% on-device processing**: Tandem runs bundled TensorFlow Lite models locally on this device to locate text lines and read the **total amount**, **merchant name**, and **date**, then prefills the transaction form for you to verify before saving.
- **Receipt photos stay with the transaction**: with **Keep receipt photos** on under **Settings → Receipt photos** (off by default), the scanned photo is compressed (greyscale, about 100 KB by default) and saved with the transaction when you save it. Open the transaction to view, replace or remove it, or to add a photo to any transaction. Photos are encrypted with your planning details, travel only through the optional extension sync server and, unless you turn it off, Tandem backups, and are never sent to Actual. Deleting the transaction or the budget deletes its photos.

### Share an order confirmation or e-receipt

Share an order confirmation or e-receipt into Tandem from your mail app, a shop's app, or a file manager. Tandem reads plain text, an HTML email body, a saved `.html` or `.txt` file, or a PDF on this device and opens a new transaction with the **merchant**, **order date**, and **total** filled in. Nothing is sent over the network.

- **Items**: When the order lists two or more priced items, **Split by item** appears on the form, the same as after scanning a receipt. Shipping, tax, tips, and discounts are spread across the items by price.
- **Other currencies**: If the order was paid in a currency other than your budget's, Tandem leaves the amount empty, puts the order total (such as `USD 67.39`) in the notes, and asks you to enter the amount in your budget's currency.
- **PDFs**: On Android 15 and later, and on iPhone and iPad, Tandem reads the PDF's text. On older Android versions it reads the first page like a receipt photo.
- **Read-only and app lock**: Tandem waits until the app is unlocked, and doesn't open the form while the budget is read-only.

The result is a normal Actual transaction or split. Text that doesn't look like an order, such as a bank alert, is read as a [payment message](automations.md#5-custom-payment-message-formats-share-sheet-and-bank-alerts) instead.

---

## Export and automatic backups

Open **Settings → Export & backup** to protect your budget and Tandem planning data or export your transactions.

### Full budget + Tandem extras backup

A Tandem backup captures your complete local budget copy **and** your Tandem extras (planning goals, debt terms, retirement settings, reimbursements, shared bills, templates, and preferences) in a single archive:

- **Manual backups**: Create a backup file at any time and save it to your device or cloud storage folder.
- **Scheduled automatic backups**: Turn on automatic backups to run on a recurring schedule in the background and keep a rolling backup log on this device.
  - On iPhone and iPad, choose any folder in Files under **Save to**, iCloud Drive included, and restore from it on a new device. iOS makes the backup when Tandem opens or refreshes in the background.
- **Optional passphrase encryption**: Turn on **Encrypt backups** and set a passphrase so every backup archive is encrypted before it is written to storage or uploaded. Keep your passphrase safe — Tandem cannot recover an encrypted backup without it.

### WebDAV automatic backup upload

If you run Nextcloud, OwnCloud, Synology Drive, or any standard WebDAV server, you can configure **WebDAV upload** under **Settings → Export & backup** (Android):

1. Enter your WebDAV folder URL and credentials.
2. Test the connection to verify write access.
3. Combine with **Encrypt backups** so your WebDAV server only ever receives encrypted archives.

Every scheduled backup automatically uploads to your WebDAV folder and records the result in Tandem’s backup log.

### Preview before restore

When you select a backup file to restore, Tandem opens a **preview screen** first showing the backup date, budget name, transaction count, and which Tandem extras are included. Nothing is overwritten until you confirm the restore.

### CSV transaction export

To analyze your spending in a spreadsheet or archive your ledger, choose **Export transactions (CSV)** under **Settings → Export & backup** and pick a time range:

- **This month**
- **This year**
- **Last year**
- **Everything**

Tandem generates a standard CSV file on this device containing dates, accounts, payees, categories, notes, cleared status, and amounts, ready to save or share.

---

## Related guides

- [Complete feature guide](features-overview.md)
- [Privacy, security, and server connectivity](security-and-connectivity.md)
- [Use Tandem offline and review conflicts](offline-sync-and-conflicts.md)
- [Privacy policy](privacy.md)
