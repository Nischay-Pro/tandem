---
slug: /FAQ
title: FAQ
---

# FAQ

Answers to common questions about Tandem, Actual Budget compatibility, sync, privacy, and mobile behavior.

## General and licensing

### Where can I get help?

Join [Tandem on Discord](https://discord.gg/cFBCySFqvn) to ask questions, get help, or discuss
ideas. Use [GitHub Issues](https://github.com/Nischay-Pro/tandem/issues/new/choose)
for confirmed bugs and formal feature proposals. Report security
vulnerabilities only through
[GitHub's private reporting form](https://github.com/Nischay-Pro/tandem/security/advisories/new).

### What is Tandem, and is it affiliated with Actual Budget?

Tandem is an independent, open-source mobile app for your self-hosted Actual Budget server. It covers Android, iOS, iPad, foldables, Wear OS, and Apple Watch. It is not officially affiliated with the core Actual Budget project, but it speaks Actual's native sync protocol directly so Actual remains the source of truth.

### Is Tandem free? What is the license?

Yes. Tandem is free, with no subscription, no ads, and no in-app purchases. It is licensed under **AGPL-3.0-or-later** and distributed via Google Play (beta), F-Droid, Obtainium, TestFlight (beta), and GitHub nightly releases. See [Install](using/install/index.md).

### Do I need to create a Tandem account or run a Tandem server?

No. Budgeting, accounts, transactions, rules, schedules, reports, widgets, watches, receipt OCR, and automations all work with **only** your Actual Budget server. There is no Tandem account and no middleman server.

### Which Actual Budget server versions are supported?

Tandem supports **Actual 26.11 and 26.12** (tested against 26.12.0). If your server runs an older unsupported version, Tandem opens the budget in read-only mode until you update Actual. See [Actual compatibility](concepts/actual-compatibility.md).

### Are Google Play and TestFlight stable releases?

Not yet. Both Google Play (via the `tandem-testers` Google Group) and TestFlight are currently public beta channels. You can also install via [F-Droid](using/install/f-droid.md), [Obtainium](using/install/obtainium.md), or the [nightly releases](using/install/android-nightly.md).

## Sync, offline, and conflicts

### Does Tandem work offline?

Yes. Tandem keeps a local copy of each budget on your device and runs all budget calculations locally. You can view balances, add or edit transactions, and check reports offline. Changes wait in the local outbox and sync as standard Actual messages when your connection returns. See [Offline sync and conflicts](using/offline-sync-and-conflicts.md).

### What is Tandem Extension Sync, and do I need it?

No, it is optional. Tandem Extension Sync is a lightweight self-hosted service that stores **only AES-256-GCM encrypted** Tandem planning records (such as savings goals, debt payoff terms, retirement plans, shared bills, reimbursements, custom reports, and receipt photos). Actual ledger data never passes through it. See [Tandem Extension Sync](using/tandem-extension.md).

### Can I sync planning data without running another Docker container?

Yes. You can sync the same end-to-end encrypted planning records through a shared **WebDAV folder** (Nextcloud, NAS, and similar), an **iCloud Drive / Files folder** on iOS and iPadOS, or a **folder on this device** on Android.

### Why did my budget open in read-only mode?

There are two common causes:

- **Lock editing** is turned on in **Settings → Privacy and security**.
- Your Actual server is on an older version that Tandem no longer supports for writing. Update Actual to edit again.

See [App lock](using/security/app-lock.md).

### What happens if I edit the same item offline on two devices?

Tandem uses Actual's sync protocol (hybrid logical clocks and Merkle trie diffing) and groups pending edits in the outbox. If a transaction conflict needs attention, you can review **This device** vs. **Actual** field by field in [Sync Center](using/sync-center.md). For budget and schedule changes, Tandem [asks before replacing a newer change](using/offline-sync-and-conflicts.md#when-another-device-changed-the-same-thing).

## Mobile apps, watches, and widgets

### Will updating Tandem delete what's on my device?

No. Goals, debts, receipt photos, changes not yet sent, and settings are carried over to the new version. There are two cases where Tandem shows a message instead of opening, and deletes nothing:

- **Update Tandem:** a newer version saved the data. Install the newest version.
- **Your old data can’t be opened:** it comes from 2026.12.12 or earlier. **Start fresh** keeps the old data on the device, unused, and you sign in again. Erasing from Tandem or uninstalling it removes that data too.

### Does Wear OS require Google Play Services?

No. The Wear OS app pairs directly with your Android phone over an end-to-end encrypted Bluetooth link with a post-quantum key exchange. It works with F-Droid builds and never requests location permissions to scan. Because it does not route through Google's servers, the paired phone needs to be within Bluetooth range for fresh updates. See [Wear OS](using/widgets/wear-os.md).

### Does Apple Watch store my server password or full budget?

No. Like Wear OS, the Apple Watch app only receives compact summaries from Tandem on your iPhone and sends quick-added transactions back through it. See [Apple Watch](using/widgets/apple-watch.md).

### Does Tandem support Apple Card, Apple Cash, and Apple Savings directly?

Not via Apple's FinanceKit yet, because that requires Apple's FinanceKit entitlement approval. In the meantime, the **Tap to pay (Wallet automation)** Shortcut action works in every country today without FinanceKit. See [Apple Shortcuts](using/automations/apple-shortcuts.md).

## Bank sync, imports, and receipts

### Does Tandem handle my bank credentials?

No. Bank sync runs on your Actual server using Actual's built-in providers: **SimpleFIN**, **GoCardless**, **Enable Banking**, **Pluggy.ai**, and **Akahu**. Credentials never go to Tandem's developer. See [Bank sync](using/bank-sync/bank-connections.md).

### Can I import PDF bank statements?

No. Statement imports support **CSV, TSV, Excel (.xlsx), OFX, QFX, QIF, and CAMT.053** (up to 10 MB / 1,000 transactions per import), parsed 100% on your device. PDF e-receipts and order confirmations are supported through receipt sharing. See [Statement imports](using/bank-sync/statement-imports.md).

### Does receipt scanning send my photos to a server?

No. Android uses bundled on-device ML text recognition and iOS/iPadOS uses Apple's on-device text recognition. Nothing leaves the device to read a receipt. Optional receipt photos are off by default, and when enabled they are encrypted with your planning data and never sent to Actual. See [Receipt scanning](using/bank-sync/receipt-scanning.md).

### Why doesn't Actual's web app apply my `Flip amount` setting?

`Flip amount` (for fixing reversed bank-sync signs) is stored in Tandem's planning settings rather than in Actual's server config, so Actual's web app does not apply it during server-side syncs. See [Bank sync](using/bank-sync/bank-connections.md).

## Security, privacy, and connections

### Does the Tandem app collect telemetry or crash reports?

No. There is no analytics, ad SDK, tracking, or remote crash-reporting service in the app. Crash reports stay on your device unless you choose to share them. Optional external lookups (Frankfurter FX rates, Yahoo Finance tickers, CoinLore crypto prices, and bank logos) are all **off by default**. See [Privacy policy](using/privacy.md).

### Does Tandem work behind Cloudflare Access, Authelia, Authentik, or a self-signed certificate?

Yes. You can configure:

- **Password**, **OpenID Connect**, or **API key** (Actual 26.12+) sign-in.
- **Custom HTTP headers** for reverse proxies and Zero Trust gateways (sent on background sync as well).
- **Self-signed or private CA certificates**, pinned by SHA-256 fingerprint to that specific host instead of disabling TLS validation.

See [Server connections](using/security/server-connections.md).

### How does LAN fallback avoid leaking credentials on another network?

Tandem verifies your configured **Local address** in two steps: an unauthenticated fingerprint check first, then an authenticated check. If you are on a different Wi-Fi network with another device at the same IP, credentials are never sent to it. Note that background sync always uses your main Server URL.

### How do automatic backups work on iOS vs. Android?

On Android, automatic backups follow your chosen schedule (daily, every 3 days, weekly, or monthly). On iOS, automatic backups run when Tandem opens or during OS-scheduled background refreshes because iOS does not allow strict timers. Encrypted `.tandembackup` files use **AES-256-GCM + PBKDF2-HMAC-SHA512** and can be saved to a device folder and/or **WebDAV**. See [Backups and export](using/bank-sync/backups.md).

## Automations and assistants

### Do I need `actual-http-api` or `actualtap` to use Shortcuts, Tasker, or widgets?

No. All automations and widgets run directly on your device against the local budget copy and sync with Actual directly. See [Automations](using/automations/index.md).

### What can automations read or change?

Both switches in **Settings → Automation** start **off**. When enabled, **Add transactions** can only add transactions/transfers or mark them cleared (never edit or delete). **Read balances** returns totals and balances only (never transactions, payees, or notes), and is blocked while **Biometric unlock** or **Hide budget amounts** is on. Every automated write posts a one-tap **Undo** notification and records the source app in Change history.

### How do automations work when an encrypted budget is locked?

New writes are sealed on your device using the budget's public keys (hybrid **P-384 + ML-KEM-768** on Android and iOS 26+, **P-384** on iOS 16 to 18) and placed in a backup-excluded local inbox. Notifications stay generic on the lock screen. When you next unlock the budget, Tandem decrypts the inbox, runs Actual rules, and syncs. See [Encrypted budgets](using/automations/encrypted-budgets.md).

### Why is `Ask Tandem` not available on my iPhone?

`Ask Tandem` uses on-device Apple Intelligence parsing and requires **iOS 26 or later** on a device that supports Apple Intelligence. All other Shortcuts actions work on older supported iOS versions. See [Apple Shortcuts](using/automations/apple-shortcuts.md).
