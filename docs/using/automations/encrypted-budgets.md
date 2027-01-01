# Encrypted budgets

![Sync preferences with Schedule background sync](../../images/screenshots/pages/page-sync-preferences-light.webp)

![Automation settings for apps that add transactions or read balances](../../images/screenshots/pages/page-automation-light.webp)

End-to-end encrypted Actual budgets keep their password out of memory while locked. Tandem handles automated writes and reads carefully so your budget stays private even when automations fire in the background.

## Automated Writes While Locked (Sealed Automation Inbox)

When you unlock an encrypted budget, Tandem generates a key pair for that budget:

- On **Android** and on **iOS 26 and later**, it's a post-quantum hybrid: a **P-384** key plus an **ML-KEM-768** key. An entry stays private as long as either one holds.
- On **iOS 16 to 18**, which have no ML-KEM, it's a **P-384** key alone. After you update to iOS 26, the next unlock makes a hybrid pair.
- The **private keys** stay strictly inside the budget's encrypted vault.
- The **public keys** are saved on this device in the clear so background automations can seal new entries without needing the budget password.

When an automation adds a transaction or transfer while the encrypted budget is locked:

1. Tandem validates the basic fields (amount sign, account, date, cleared flag).
2. It encrypts the payload with a fresh ephemeral **P-384 ECDH** key and, for a hybrid pair, a fresh **ML-KEM-768** encapsulation. **HKDF-SHA256** combines both secrets into a one-use **AES-256-GCM** key (authenticated against the entry header and budget ID), and the entry is appended to a local, backup-excluded inbox file.
3. The caller receives _"Saved. It will be added when you next open Tandem."_ and Tandem posts a **generic notification with Undo** that shows no amount, payee, or account.
4. The next time you open and unlock the budget in Tandem, Tandem decrypts the sealed entries in order, skips any that were withdrawn via Undo, runs payee matching and the 30-day `externalId` check, adds them to the outbox, and syncs them to Actual (where Actual's rules run).

### When a saved transaction can't be added

A transaction that no longer fits the budget, for example one naming a renamed or closed account, isn't added and isn't deleted. Tandem tells you once and lists it under **Needs review** in Sync Center, marked **Not added**, with its amount, date, account, payee and the reason.

Tandem tries it again at the next sync, so renaming or reopening the account adds it. If you add it yourself, **Discard** it so it isn't added twice. Tap the row to discard it or keep it. One that Tandem can't read is never added, so discard it.

Until it's added or discarded, it counts as an unsynced change:

- **Download again** keeps it.
- While the budget is unlocked, sync, discard or fix it before removing the budget, signing out or erasing.
- While the budget is locked, removing and erasing warn how many are deleted, and let you go on. That way a forgotten password doesn't trap you.
- After a new encryption key in Actual, they move to the new budget when the password is still the same. If the password changed, **Switch budget** says how many are locked with the old one. Set that password again in Actual to get them back, or **Discard** them there. Tandem never deletes them on its own.

![Sealed automation inbox sequence for locked encrypted budgets](../../images/diagrams/encrypted-budgets-inbox-light.svg)

For cryptographic details and the exact binary format, see [Sealed automation inbox](../../develop/sealed-inbox.md).

## Automated Reads for Encrypted Budgets

Background reads cannot prompt for your budget password, so reading balances or firing budget events while an encrypted budget is locked requires storing the unlock key in protected device storage:

- **Android**: Turn on **Schedule background sync** for that encrypted budget so Tandem keeps its background sync key in Android protected storage. Without it, reads fail with `BUDGET_LOCKED (4)`.
- **iOS**: Turn on **Read while locked** for that encrypted budget so widgets, Siri, and Shortcuts can read it while it's locked. Without it, reads fail with `BUDGET_LOCKED (4)` and ask you to open Tandem. (Spotlight indexing is always disabled for encrypted budgets regardless of this setting.)
