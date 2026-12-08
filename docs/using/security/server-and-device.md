# Server and device

Open **Settings → Server and device** to see which server Tandem uses, how this device is signed in, and to sign out.

## Server

- **Server URL**: your Actual server's address, with **Connected** or **Disconnected**. Tap it to enter a different address, then sign in to that server.
- **Local address**: an optional address for your home network or VPN. See [Server connections](server-connections.md).
- **Check connection**: asks your server whether it answers now and shows when it last checked.
- **Custom headers**: see [Server connections](server-connections.md#custom-http-headers-cloudflare-access-authelia-authentik-and-more).

## This device

- **Device name**: the name this device signed in with. It comes from the device's own name. To name the device in change history, use **Household → Devices** instead.
- **Budgets this device can open**: how many budgets the sign-in can open. An API key opens only the budgets it was made for.
- **Saved sign-in**: whether the sign-in is kept protected on this device, or lasts only until the app closes.

Your Actual password is only used to sign in. It isn't saved on this device.

## Sign out

Signing out never changes your budgets in Actual.

- **Sign out**: unlinks this device. Your saved budgets and unsynced edits stay here for when you sign in again.
- **Sign out on this device only**: shows when the server can't be reached. It clears the sign-in saved here, but the server keeps the device linked until you unlink it from another signed-in device.
- **Sign in to this server**: shows after you've signed out, to link this device again.
- **Sign out and erase data**: signs out and deletes every saved budget from this device. Edits must be synced first. If some Tandem extras aren't saved anywhere else, Tandem offers **Back up first**.
