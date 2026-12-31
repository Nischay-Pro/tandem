# Privacy mode

![Privacy switches: Hide budget amounts, Hide names too, Two-finger double tap and Shake to hide amounts](../../images/screenshots/pages/page-security-light.webp)

Open **Settings → Privacy and security** to control what appears on screen when other people are nearby or when you are sharing your screen. The switches are under **Privacy**.

## Hide budget amounts

- **Hide budget amounts**: masks money figures across the app, widgets, watches and notifications with dots. Tap any masked amount to show it for about 3 seconds without turning privacy mode off.
- **Hide names too**: also masks account, category, payee, schedule, savings goal and shared bill names, for screen sharing, screenshots or showing someone how you organize your budget. It can only be changed while **Hide budget amounts** is on. Notes and tag names are masked too, including the tag chip in Activity search, since they can name people. Shared bill member names stay visible, and so do the lists where you pick or edit a name. In **Clean up payees**, the **Name** of a group stays dots until you tap it.
- **Two-finger double tap**: when on, a quick two-finger double tap on any screen turns **Hide budget amounts** on or off.
- **Shake to hide amounts**: when on, shaking the phone turns **Hide budget amounts** on or off. Tandem only listens to the motion sensor while the app is open and this setting is on.

You can also turn amounts on and off from the Budget header menu: tick or untick **Hide amounts** under **Privacy**.

Gestures and shaking are off by default. All four settings apply to this device only.

### What else hides amounts

While **Hide budget amounts** is on:

- Automation apps, Siri and assistants can't read balances. See [Automations](../automations/index.md#security-gates).
- With **Hide names too**, the notification for a transaction an automation adds leaves out the payee and category. Answers you ask an assistant and the values Tandem passes to your own automations keep real names.
- Widgets and watches show a prompt to open Tandem instead of numbers. See [Widgets and watches](../widgets/index.md#privacy-and-encrypted-budgets).
- Notifications leave amounts out.
- Notes hide the amounts in the "Reassigned" lines [Move money](../features/budgeting.md#move-money) writes. Amounts you type into a note yourself still show.

## App-switcher and screenshot protection

- **Android 13 and later**: when **Biometric unlock**, **Hide budget amounts** or an encrypted budget is in use, Tandem keeps its screen out of the recent-apps carousel. Ordinary screenshots still work.
- **Android 12 and earlier**: in the same cases, Tandem marks its window as secure, which hides it from recent apps and also blocks screenshots and screen recording.
- **iOS**: Tandem always covers its screen when it goes to the background, so the app switcher never shows your balances. Split View and Slide Over windows stay visible while you use another app beside them.

## Private lock-screen notifications

- When **Hide budget amounts** is on, Tandem leaves amounts out of every notification, and names too when **Hide names too** is on.
- For **encrypted budgets**, open **Settings → Notifications** and keep **Show details on all encrypted budgets** off. Alerts from every encrypted budget then hide names and amounts. When it's on, alerts can show names and amounts, and your device's own lock-screen settings decide whether they appear before you unlock. The switch shows while an encrypted budget is open.
- On Android, a transaction an automation app adds shows only **Transaction added** and **Unlock to see the details.** on a locked screen.
