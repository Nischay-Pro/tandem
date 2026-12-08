# Bank sync

Tandem uses your Actual Budget server’s built-in bank sync support, so your banking credentials and tokens stay with your own Actual server and the provider you choose — never with Tandem’s developer.

## Supported bank sync providers

Tandem supports all five bank sync providers available in Actual Budget:

| Provider           | Region                  | How linking works                                                    |
| ------------------ | ----------------------- | -------------------------------------------------------------------- |
| **SimpleFIN**      | United States & Canada  | Connect using a SimpleFIN Bridge setup token.                        |
| **GoCardless**     | Europe & United Kingdom | Link banks through GoCardless Bank Account Data via browser sign-in. |
| **Enable Banking** | Europe & United Kingdom | Link European banks through Enable Banking via browser sign-in.      |
| **Pluggy.ai**      | Brazil                  | Connect Brazilian bank accounts via Pluggy.ai credentials.           |
| **Akahu**          | New Zealand             | Link New Zealand accounts through Akahu.                             |

## Per-budget vs. server-level credentials

Depending on the provider and your Actual server setup:

- **Server-level credentials** (such as GoCardless secret ID/key or Enable Banking app credentials) are configured once on your Actual server and shared by budgets on that server.
- **Per-budget credentials** (such as a SimpleFIN token or per-budget account links) are stored inside the budget itself so each budget can link its own institutions.

## Linking an account in Tandem

1. Open an account (or open **Bank connections** from the App Menu, or **Manage bank connections** in the Accounts header menu) and choose **Link bank account**.
2. Select your provider.
3. For browser-based providers (**GoCardless**, **Enable Banking**), Tandem opens your device’s browser to complete bank authorization, then returns you to Tandem to map the remote bank account to an Actual account.
4. For token-based providers (**SimpleFIN**, **Pluggy.ai**, **Akahu**), enter or confirm your credentials and pick the matching bank account.

Once linked, Tandem runs bank sync on your configured schedule during background syncs, or on demand whenever you tap **Sync bank** on an account or in Sync Center. Newly downloaded transactions automatically run through your Actual **Budget rules** and land in your **Review** queue if they still need a category.

## Configurable sync intervals

Under **Settings → Sync preferences**:

- **Sync when opening a budget**: check for server changes when you return to a budget.
- **Schedule background sync**: sync about every six hours, even when Tandem is closed. For an encrypted budget, this keeps a background sync key on the device; see [App lock](../security/app-lock.md#how-encrypted-budgets-behave-offline-and-in-background-sync).
- **Sync over**: the network automatic syncs use: **Wi-Fi**, **Mobile**, or **Both**. Hotspots and metered Wi-Fi count as mobile data.

Manual **Sync now** and on-demand bank syncs are always available on any connection. **Sync Center** at the bottom opens [Sync Center](../sync-center.md).

On Android, a sync that runs while Tandem is closed shows a silent progress notification in the **Background sync** channel. Turn that channel off in Android's notification settings to hide it.

## Troubleshooting bank connection failures

Turn on **Settings → Notifications → Bank sync failures** to be alerted immediately when a linked account cannot sync. Tandem translates provider error codes into plain-language next steps:

| Error                                          | Meaning                                                                                               | What to do                                                                                                                                     |
| ---------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `ITEM_LOGIN_REQUIRED` / `INVALID_ACCESS_TOKEN` | Your bank session expired or requires re-authentication (common every 90 days in EU/UK Open Banking). | For browser-linked banks, tap **Reconnect** in Tandem to sign in at the bank again. For other providers, refresh the link in Actual’s web app. |
| `RATE_LIMIT_EXCEEDED`                          | The bank asked to wait before syncing again.                                                          | Wait for the bank’s rate-limit window to reset, then tap **Try again**.                                                                        |
| `ACCOUNT_NEEDS_ATTENTION`                      | Your bank requires you to accept updated terms or resolve a notice.                                   | Sign in to your bank’s website or app, clear the prompt, then try syncing again.                                                               |
| `NO_ACCOUNTS` / `ACCOUNT_MISSING`              | The bank no longer shares this account.                                                               | Re-authorize the connection and ensure the account is still checked, or unlink it if the account was closed.                                   |
| `UNREADABLE_TRANSACTION`                       | The provider returned a malformed transaction payload.                                                | Tandem skips that sync so no corrupt data is saved. Try again later; if it persists, sync once from Actual’s web app.                          |
