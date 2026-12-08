# Sync status names

These labels show whether a change has reached your Actual server through
direct sync and whether you need to make a choice. (If you also run the optional
Tandem Extension Sync service, it syncs encrypted planning records separately
and does not handle budget edits.)

| Status                   | Meaning                                                                                                                             |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| **Synced**               | Actual confirmed the change and this device read back the saved result.                                                             |
| **Pending Changes**      | One or more local changes still need to be sent to or confirmed by Actual.                                                          |
| **Saved on this device** | The change is stored locally. Actual has not confirmed it yet.                                                                      |
| **Needs review**         | Actual changed or removed the same record while this edit was waiting. Compare the versions and choose what to keep.                |
| **Status unknown**       | This device did not receive a final response from Actual. The change may have reached Actual. Check its status before trying again. |
| **Rejected**             | Actual did not apply the change. Open it to see the available actions.                                                              |

If a rejected budget change offers **Try again**, use it after the underlying
problem is fixed. If the app offers **Refresh budget** or **Check Actual**,
follow that action to get the latest information before deciding what to do.

Direct budget sync talks to your Actual server directly without a gateway
service. If [Sync Center](sync-center.md) reports that an edit or optional extension sync feature
requires a newer version, install a [newer app build](install/index.md) or ask
your operator to [update extension sync](../deploy/upgrade.md).

Conflict choices need a connection to Actual and are complete only after Actual
confirms them. If this device goes offline, keep the item and reconnect before
trying again. Do not clear app data, uninstall, or sign out while changes are
pending, need review, or have an unknown status.

See [Use Tandem offline and review conflicts](offline-sync-and-conflicts.md) for
the full flow.
