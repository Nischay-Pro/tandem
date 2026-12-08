# Backups & export

Open **Settings → Export & backup** to protect your budget and Tandem planning data or export your transactions.

## Full budget + Tandem extras backup

A Tandem backup captures your complete local budget copy **and** your Tandem extras (planning goals, debt terms, retirement settings, reimbursements, shared bills, templates, and preferences) in a single archive:

- **Manual backups**: Create a backup file at any time and save it to your device or cloud storage folder.
- **Scheduled automatic backups**: Turn on automatic backups to run on a recurring schedule in the background and keep a rolling backup log on this device.
  - On iPhone and iPad, choose any folder in Files under **Save to**, iCloud Drive included, and restore from it on a new device. iOS makes the backup when Tandem opens or refreshes in the background.
- **Optional passphrase encryption**: Turn on **Encrypt backups** and set a passphrase so every backup archive is encrypted before it is written to storage or uploaded. Keep your passphrase safe — Tandem cannot recover an encrypted backup without it.

## WebDAV automatic backup upload

If you run Nextcloud, OwnCloud, Synology Drive, or any standard WebDAV server, you can configure **WebDAV upload** under **Settings → Export & backup** (Android):

1. Enter your WebDAV folder URL and credentials.
2. Test the connection to verify write access.
3. Combine with **Encrypt backups** so your WebDAV server only ever receives encrypted archives.

Every scheduled backup automatically uploads to your WebDAV folder and records the result in Tandem’s backup log.

## Preview before restore

When you select a backup file to restore, Tandem opens a **preview screen** first showing the backup date, budget name, transaction count, and which Tandem extras are included. Nothing is overwritten until you confirm the restore.

## CSV transaction export

To analyze your spending in a spreadsheet or archive your ledger, choose **Export transactions (CSV)** under **Settings → Export & backup** and pick a time range:

- **This month**
- **This year**
- **Last year**
- **Everything**

Tandem generates a standard CSV file on this device containing dates, accounts, payees, categories, notes, cleared status, and amounts, ready to save or share.
