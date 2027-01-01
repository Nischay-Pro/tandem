# Tandem documentation

Choose a page by what you need to do.

## Use the app

| Page                                                              | For                                                                                   |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------------------- |
| [Install](using/install/index.md)                                 | Choosing how to install Tandem on Android, Wear OS, iPhone, iPad, and Apple Watch.    |
| [Features](using/features/index.md)                               | Exploring budgeting, accounts, receipts, reports, dashboards, and planning tools.     |
| [Tandem Extension Sync](using/tandem-extension.md)                | Understanding direct Actual sync vs. optional encrypted planning sync across devices. |
| [Automations](using/automations/index.md)                         | Setting up Apple Shortcuts, Android Tasker, Gemini AppFunctions, and sealed inbox.    |
| [Bank sync and backups](using/bank-sync/index.md)                 | Connecting banks, importing CSV/TSV/Excel/OFX/QFX/QIF/CAMT statements, OCR, and backups.         |
| [Widgets and watches](using/widgets/index.md)                     | Configuring Android, Samsung Cover, and iOS widgets, Wear OS, and Apple Watch.        |
| [Security and connections](using/security/index.md)               | Privacy mode, biometric lock, OpenID, custom proxy headers, LAN, and TLS trust.       |
| [Offline sync and conflicts](using/offline-sync-and-conflicts.md) | Using Tandem offline or reviewing pending edits.                                      |
| [Sync Center](using/sync-center.md)                               | Checking sync, fixing sync problems, and starting over.                               |
| [Sync status names](using/sync-status.md)                         | Interpreting Pending Changes and transaction statuses.                                |
| [Privacy policy](using/privacy.md)                                | Checking what the app does with your data and permissions.                            |
| [FAQ](faq.md)                                                     | Answers to common questions about sync, privacy, banking, and automations.            |

### Install

- [Google Play](using/install/google-play.md)
- [F-Droid](using/install/f-droid.md)
- [Obtainium](using/install/obtainium.md)
- [Android nightly](using/install/android-nightly.md)
- [Wear OS](using/install/wear-os.md)
- [iPhone and iPad](using/install/iphone-and-ipad.md)
- [iOS nightly](using/install/ios-nightly.md)
- [Connect to your budget](using/install/connect.md)

### Features

- [Navigation and layouts](using/features/navigation.md)
- [Home](using/features/home.md)
- [Budgeting](using/features/budgeting.md)
- [Categories](using/features/categories.md)
- [Goal templates](using/features/goal-templates.md)
- [Accounts](using/features/accounts.md)
- [Reconcile](using/features/reconcile.md)
- [Credit cards](using/features/credit-cards.md)
- [Loans and deposits](using/features/loans-and-deposits.md)
- [Holdings](using/features/holdings.md)
- [Crypto](using/features/crypto.md)
- [Currencies](using/features/currencies.md)
- [Transactions](using/features/transactions.md)
- [Activity](using/features/activity.md)
- [Review queue](using/features/review-queue.md)
- [Tags](using/features/tags.md)
- [Schedules and rules](using/features/schedules-and-rules.md)
- [Schedules](using/features/schedules.md)
- [Rules](using/features/rules.md)
- [Payees](using/features/payees.md)
- [Reports and dashboards](using/features/reports.md)
- [Age of Money](using/features/age-of-money.md)
- [Insights](using/features/insights.md)
- [Budget checkup](using/features/checkup.md)
- [Planning](using/features/planning.md)
- [What if](using/features/what-if.md)
- [Extra money](using/features/extra-money.md)
- [Paycheck planner](using/features/paychecks.md)
- [Goal timeline](using/features/goal-timeline.md)
- [Debt payoff](using/features/debt-payoff.md)
- [Retirement](using/features/retirement.md)
- [Where you've lived](using/features/residence.md)
- [Shared bills](using/features/shared-bills.md)
- [Reimbursements](using/features/reimbursements.md)
- [Household](using/features/household.md)
- [Appearance and alerts](using/features/appearance.md)
- [Change history](using/features/change-history.md)
- [Settings reference](using/features/settings.md)

### Automations

- [Apple Shortcuts](using/automations/apple-shortcuts.md)
- [Tasker](using/automations/tasker.md)
- [Gemini and Google Assistant](using/automations/gemini.md)
- [Payment messages](using/automations/payment-messages.md)
- [Encrypted budgets](using/automations/encrypted-budgets.md)
- [Error codes](using/automations/error-codes.md)

### Bank sync and backups

- [Bank sync](using/bank-sync/bank-connections.md)
- [Statement imports](using/bank-sync/statement-imports.md)
- [Import from another app and Start fresh](using/bank-sync/migrations.md)
- [Receipt scanning](using/bank-sync/receipt-scanning.md)
- [Order matching](using/bank-sync/order-matching.md)
- [Backups and export](using/bank-sync/backups.md)

### Widgets and watches

- [Android widgets](using/widgets/android.md)
- [iOS widgets](using/widgets/ios.md)
- [Wear OS app](using/widgets/wear-os.md)
- [Apple Watch app](using/widgets/apple-watch.md)

### Security and connections

- [Privacy mode](using/security/privacy-mode.md)
- [App lock](using/security/app-lock.md)
- [Server connections](using/security/server-connections.md)
- [Server and device](using/security/server-and-device.md)

## Run Tandem Extension Sync

| Page                                               | For                                                          |
| -------------------------------------------------- | ------------------------------------------------------------ |
| [Install extension sync](deploy/install.md)        | Operators adding optional planning sync beside Actual.       |
| [Configuration reference](deploy/configuration.md) | Operators changing settings in `.env`.                       |
| [Reverse proxy](deploy/reverse-proxy.md)           | Operators routing the extension sync path.                   |
| [Upgrade](deploy/upgrade.md)                       | Operators updating or rolling back extension sync.           |
| [Back up and restore](deploy/backup-restore.md)    | Operators protecting and recovering planning records.        |
| [Troubleshooting](deploy/troubleshooting.md)       | Operators diagnosing connection and readiness failures.      |
| [Trust and security](deploy/trust.md)              | Operators deciding what data and access the server can hold. |

## Understand Tandem

| Page                                                         | For                                                           |
| ------------------------------------------------------------ | ------------------------------------------------------------- |
| [Architecture and trust](concepts/architecture-and-trust.md) | Operators and developers reviewing data flow and privacy.     |
| [Actual compatibility](concepts/actual-compatibility.md)     | Operators checking the supported Actual release and behavior. |
| [Design decisions](concepts/decisions.md)                    | Contributors checking where data lives and why.               |
| [Glossary](concepts/glossary.md)                             | Anyone checking the meaning of Tandem terms.                  |

## Build and contribute

Start with [Contributing to Tandem](contributing.md) for reporting
issues, setting up development, and submitting patches.

- [AI contribution policy](develop/ai-contributions.md)

| Page                                                                | For                                                                   |
| ------------------------------------------------------------------- | --------------------------------------------------------------------- |
| [Build from source](develop/build-from-source.md)                   | Developers building the API, Android, Wear OS, or iOS apps.           |
| [Test Tandem](develop/testing.md)                                   | Contributors running API and mobile checks before review.             |
| [Pull requests](develop/pull-requests.md)                           | Contributors opening a pull request.                                  |
| [Feature docs](develop/feature-docs.md)                             | Contributors adding a screen, setting, widget or other app feature.   |
| [Actual compatibility tests](develop/actual-compatibility-tests.md) | Contributors checking direct sync against the pinned Actual release.  |
| [Toolchain](develop/toolchain.md)                                   | Developers setting up Gradle, Kotlin, and the handwritten API client. |
| [Dependency verification](develop/dependency-verification.md)       | Developers adding or updating a Gradle dependency.                    |
| [UI parts](develop/ui-components.md)                                | Developers adding or changing a mobile screen.                        |
| [UI wording](develop/ui-writing.md)                                 | Developers changing mobile interface text.                            |
| [Extension sync API](develop/api-reference.md)                      | Developers integrating with the optional extension sync service.      |
| [App and server versioning](develop/versioning.md)                  | Contributors changing the API or features the app depends on.         |
| [Sealed automation inbox](develop/sealed-inbox.md)                  | Developers changing automation writes to locked encrypted budgets.    |
| [OpenAPI document](api/openapi-v1.json)                             | Tools generating or checking API clients. Keep this path stable.      |
