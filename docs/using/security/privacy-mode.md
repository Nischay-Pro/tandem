# Privacy mode

Open **Settings → Security and privacy** to control what appears on screen when other people are nearby or when you are sharing your screen.

## Hide budget amounts

- **Hide budget amounts**: Masks dollar and currency figures across the app, widgets, watches, and notifications. Tap any masked amount to reveal it briefly without turning privacy mode off.
- **Two-finger double tap**: Toggle this gesture on to turn **Hide budget amounts** on or off instantly from any screen with a quick two-finger double tap.
- **Shake to hide amounts**: Shake the phone to turn **Hide budget amounts** on or off. Tandem only listens to the motion sensor while the app is open and this setting is on.
- **Hide names too**: When turned on alongside **Hide budget amounts**, Tandem also masks account names, category names, and payee names — ideal for screen sharing, screenshots, or showing someone how you organize your budget without exposing personal details.

## App-switcher and screenshot protection

On Android, when privacy protections or app lock are active, Tandem blocks the system app switcher (Recents) from capturing a thumbnail of your budget (using Android’s `setRecentsScreenshotEnabled(false)` on modern versions and `FLAG_SECURE` where required), so your balances never linger in the recent-apps carousel.

## Private lock-screen notifications

- When **Hide budget amounts** is on, Tandem omits amounts from every notification automatically.
- For **encrypted budgets**, open **Settings → Notifications** and keep **Show details** turned off to hide both names and amounts from notifications. When **Show details** is turned on, your device’s own lock-screen notification settings control whether details appear before unlock.
