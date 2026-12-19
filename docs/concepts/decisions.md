# Design decisions

The decisions that shape Tandem, and where each kind of data lives.

## Where data lives

| Data                                                                        | Owner      | Where it's kept                                                            | How it syncs                                        |
| --------------------------------------------------------------------------- | ---------- | -------------------------------------------------------------------------- | --------------------------------------------------- |
| Accounts, transactions, categories, budgets, payees, rules, schedules, tags | Actual     | The budget file on Actual's server and a copy on each device               | Actual's own sync, from the device                  |
| Planning records: goals, debt terms, retirement plans, residence, pensions  | Tandem     | The device, each record sealed with the budget's planning key              | Optional extension sync, as sealed records only     |
| The planning key                                                            | Tandem     | Android Keystore or iOS Keychain, wrapped copy on extension sync           | Wrapped by the recovery key or the budget's own key |
| Sign-in, server address, device settings                                    | The device | Android Keystore or iOS Keychain and the app's private database            | Never                                               |
| Encrypted budget password                                                   | The person | In memory, or the device's protected storage if background sync is allowed | Never                                               |

Tandem never writes planning data into the budget file, and never keeps a second
ledger.

## Decisions

### One app, many capabilities

One Tandem app holds every goal and country feature, and people turn on what they
need. A person with accounts in several countries uses one app. The cost is a
larger test matrix, kept in check by feature modules that load only when used.

### Actual is the ledger

Every amount, balance and budget comes from Actual, and Tandem's edits are
ordinary Actual changes, so Actual's own apps always agree. Things Actual has no
place for, such as an employer match formula, are planning records that refer to
Actual accounts instead of copying them.

### Planning records are sealed on the device

Planning records are encrypted on the device before they're stored or synced.
The extension sync service holds only sealed records and can't read them. The
cost is a separate key to look after: adding a device takes the recovery key,
and losing one means replacing it.

### Budget data syncs directly with Actual

The app downloads the budget file and speaks Actual's sync protocol itself, so
budgeting needs nothing but an Actual server. The old budget gateway is gone.
the Tandem server only offers optional planning sync. Compatibility tests pin
the supported Actual release.

### Calculations are dated, local and explained

Country rules carry their years, sources and limits, and run on the device. When
a year isn't published yet, Tandem says so and shows the last known figure, and
you can enter a limit yourself when rules change first. Cases Tandem can't
decide stay visible instead of being guessed.

### Modes and goals change the view, not the data

Simple and advanced modes and the goals chosen at setup decide what Home shows
and which screens are suggested. They never change how money is counted, so
switching modes changes nothing in the budget.

### No sidecar API bridge required

Shortcuts, Tasker, Gemini AppFunctions, widgets and payment-alert parsers all
run on the device against the local budget copy and sync directly with Actual.
You don't need to host a separate `actual-http-api` or webhook container just
to log a card tap or check a category balance. The trade-off is that every
automation runs within the phone's own opt-in permission switches and OS
background limits.

### Locked encrypted budgets accept only sealed automation writes

When an encrypted budget is locked, automations cannot read or decrypt the
ledger. New writes are encrypted on the device to the budget's public keys
(hybrid **P-384 + ML-KEM-768** on Android and iOS 26+, **P-384** on iOS 16–18)
and wait in a backup-excluded local inbox until the next unlock. Notifications
stay generic so locked-screen previews never leak amounts or payees.

### Direct encrypted Bluetooth link for Wear OS

The Wear OS app pairs directly with your Android phone over an end-to-end
encrypted Bluetooth link with a post-quantum key exchange, rather than routing
through Google Play Services. That keeps F-Droid builds working and avoids
location-scanning permissions. The trade-off is that the watch expects the
paired phone within Bluetooth range for fresh updates.

### Pin certificates and verify LAN fallback before sending credentials

Self-signed and private CA certificates are pinned by SHA-256 fingerprint to
that specific host instead of disabling TLS validation. A configured **Local
address** (LAN fallback) is checked in two steps: an unauthenticated fingerprint
match first, then an authenticated check, so credentials are never sent to an
unrelated device on another network.
