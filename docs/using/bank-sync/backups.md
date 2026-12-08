# Backups & export

Open **Settings → Export & backup** to protect your budget and Tandem planning data or export your transactions.

## Full budget + Tandem extras backup

A Tandem backup captures your complete local budget copy **and** your Tandem extras (planning goals, debt terms, retirement settings, reimbursements, shared bills, templates, and preferences) in a single archive:

- **Manual backups**: Create a backup file at any time and save it to your device or cloud storage folder.
- **Scheduled automatic backups**: Turn on automatic backups to run on a recurring schedule in the background and keep a rolling backup log on this device.
  - On iPhone and iPad, choose any folder in Files under **Save to**, iCloud Drive included, and restore from it on a new device. iOS makes the backup when Tandem opens or refreshes in the background.
- **Optional passphrase encryption**: Turn on **Encrypt backups** and set a passphrase so every backup archive is encrypted before it is written to storage or uploaded. Keep your passphrase safe — Tandem cannot recover an encrypted backup without it. Backups of an end-to-end encrypted budget are always encrypted, so Tandem asks for a passphrase first.

On Android, a backup that runs while Tandem is closed shows a silent progress notification in the **Backups** channel. Turn that channel off in Android's notification settings to hide it.

## WebDAV automatic backup upload

If you run Nextcloud, OwnCloud, Synology Drive, or any standard WebDAV server, you can configure **WebDAV upload** under **Settings → Export & backup** (Android):

1. Enter your WebDAV folder URL and credentials.
2. Test the connection to verify write access.
3. Combine with **Encrypt backups** so your WebDAV server only ever receives encrypted archives.

Every scheduled backup automatically uploads to your WebDAV folder and records the result in Tandem’s backup log.

Under **Back up using**, choose **Wi-Fi only** or **Wi-Fi or mobile data** for WebDAV uploads. Hotspots and metered Wi-Fi count as mobile data. Backups saved to a folder on the device don't use the network.

## Preview before restore

Tap **Restore from a backup file** and pick a backup. Tandem shows what's in it first: the budget's name and size, when the backup was made, how many Tandem extras it holds, and whether the file is encrypted. Nothing changes until you confirm.

Then choose where it goes:

- **Restore as a new budget**: uploads a copy of the backed-up budget to your Actual server as a new budget, with its Tandem extras, and opens it here. The budget you have open stays as it is. An end-to-end encrypted budget asks for its budget encryption password.
- **Restore only the Tandem extras**: brings the extras into the budget you have open and replaces the matching ones on every device that shares it. The budget itself isn't changed.

Tandem doesn't replace a budget on this device only, because the next sync with Actual would undo it.

## CSV transaction export

To analyze your spending in a spreadsheet or archive your ledger, choose **Export transactions (CSV)** under **Settings → Export & backup** and pick a time range:

- **This month**
- **This year**
- **Last year**
- **Everything**

Tandem generates a standard CSV file on this device containing dates, accounts, payees, categories, notes, cleared status, and amounts, ready to save or share.
