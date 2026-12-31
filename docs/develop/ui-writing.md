# Mobile UI theme and branding

The shared Compose UI uses Actual Budget's semantic palette: Actual Purple for
selection and primary actions, navy-neutral surfaces, and green, red, and gold
for positive, negative, and warning states. The light theme follows Actual's
published light values. Dark mode maps the same roles onto navy surfaces and
uses a lighter purple for contrast. Pure Black remains available as the OLED
option. A saved accent choice is preserved, and new installs start with Actual
Purple.

The main header uses a cloud icon to summarize sync state: green means sync is
enabled and current, blue means work is pending or in progress, red means the
server or a change needs attention, and gray with a slash means sync is off.
Tapping it opens Sync Center. Accent choices use a simple swatch/name row with
a selection mark. Background and Motion keeps a style sample and three
selectable background choices. Visual Settings has no decorative live-preview
card.

The active logo sources are `mobile/branding/tandem-mark.svg` and its light
background variant, `mobile/branding/tandem-mark-light.svg`. Shared Compose
screens choose the purple tile on dark surfaces and the purple mark on white
for light surfaces, and both are clipped to the same squircle. Android uses the
purple field as its adaptive-icon background with the white mark inset as the
foreground. iOS uses the purple-field mark as its app icon and applies its
native squircle mask. The Android system splash and in-app loading mark use the
purple squircle tile on the navy splash background.

Android uses an adaptive icon and a navy system splash: the first system splash
shows an inset squircle tile without the mask cutting through the tile or mark.
The app's own loading screen follows after it. The iOS host project at
`mobile/iosApp/TandemForActual.xcodeproj` contains the app icon, launch
storyboard, and native background-task entry point. Its build phase links the
Kotlin framework through
`:composeApp:embedAndSignAppleFrameworkForXcode`.
The shared appearance preference is forwarded to SwiftUI, so iOS system chrome
follows the selected light, dark, or system mode alongside the Compose screens.

## Wording

Which shared part to use for each element, and the words for buttons, are in
[UI parts](ui-components.md).

The first-run welcome screen gives three short benefits and shows four setup
steps: Server, Sign in, Budget, and First sync. After a successful first sync,
Tandem may offer the optional “Stay in the loop” screen. The notification
permission request happens only after “Allow notifications” is tapped. “Not
now” continues to sync preferences. Tandem does not repeat the onboarding
prompt after either choice. If the system permission was denied and can no
longer be requested, the platform action opens notification settings. The
“Keep it up to date” screen lets people choose whether to **Sync in the
background** and which network to use under **Sync over**.

Assume people already have an Actual Budget and want to connect Tandem to it.
The normal setup path connects to that existing server, signs in, chooses an
existing budget, and syncs it. Do not present creating an Actual budget as a
normal setup step. Tandem talks to Actual directly, so connection help should
point at the Actual server address, not at any other service. Avoid terms such
as “proxy” and “route” in setup messages.

| Idea                                 | Use                                                                                        | Avoid                                         |
| ------------------------------------ | ------------------------------------------------------------------------------------------ | --------------------------------------------- |
| A local copy                         | Saved on this device                                                                       | Saved on this phone                           |
| Repeating an action                  | Try again                                                                                  | Retry sync, Retry edit, Retry loading budgets |
| Removing a pending local edit        | Remove edit                                                                                | Discard or Dismiss                            |
| Deleting one transaction             | Delete transaction?                                                                        | Delete this transaction?                      |
| A conflict that needs a choice       | Needs review                                                                               | Needs your review, Review changes             |
| Network for automatic sync           | Sync over, with Wi-Fi, Mobile, and Both as choices                                         | Use unrestricted networks                     |
| Alerts for rejected edits            | Rejected edit alerts                                                                       | Not applied alerts                            |
| OS notification permission control   | Allow notifications / Turn on in notification settings / Turn off in notification settings | System permissions, Enable, Disable           |
| Categories kept at the top of Budget | Essentials / Add to Essentials / Remove from Essentials                                    | Pinned, Pin, Unpin                            |
| Product description                  | A local-first app for Actual Budget                                                        |                                               |
| Pending local edit collection        | Pending Changes (screen title), pending edits in prose                                     | Pending changes in the screen title           |

Keep action labels consistent when the surrounding screen already makes the
object clear. Use a short next step in error messages, such as “Try again.”

### Messages about an edit or a sync

These rules apply to every message that reports what happened to a person’s
edit. They follow the Apple Human Interface Guidelines for writing.

- Say what happened to the edit first, then what to do. For example: “Your edit
  is still on this device. Try again.” If nothing is needed, say so.
- Every message that reports a failure ends with a next step. “Nothing was
  changed.” alone is not enough.
- Write whole sentences with a subject. Name the thing you mean instead of
  “it” or “here”: “Tandem removed the waiting deletion”, not “Cleared the
  pending deletion here.”
- Use the words people see on screen. Do not put internal terms in a message,
  such as “split child”, “revision”, “operation”, or “projection”.
- Name the states the same way on the badge, the row, the banner, and in
  messages: Needs review, Status unknown, and Rejected. Do not mix in
  “conflict” or “uncertain” as a status name. “Conflict” may still name the two
  differing versions on the review screen.
- For an amount that is refused, say which mark to use and give an example
  that fits the budget. Say “decimals” rather than “cents” unless the currency
  has exactly two decimal places.
- Use curly apostrophes in text. The apostrophe check in CI enforces this.
- Write “and”, not “&”, in labels, such as “Budget and sync”. Screen readers read it better.
  The vocabulary check in CI enforces this. Sample names the user types, such as “Travel & Leisure”, are exempt.
- Keep an alert switch for a phone notification separate from the in-app
  banner. A banner for a change that needs review, a rejected edit, or an edit
  with an unknown status always shows, whatever the notification switches say.

Android builds and physical-device display checks run from Linux. The shared
Kotlin targets compile for iOS here, but the native Swift host, Xcode asset
catalog, and iOS launch screen need a macOS/Xcode build for verification.

## Text resources and translation

App text is moving into Compose resources so Tandem can be translated. English lives in
`mobile/composeApp/src/commonMain/composeResources/values/strings.xml`. Read it with
`stringResource(Res.string.<name>)`. It currently covers the navigation tabs, Settings,
setup and onboarding flows, certificate trust prompts, and budget creation, and other
screens move over as they're touched.

- Name keys after where the text appears, such as `settings_sync_preferences` and
  `settings_sync_preferences_detail`.
- Write values in the same style as the rest of this guide. `check-mobile-ui-apostrophes.py` and
  `check-mobile-ui-vocabulary.py` check `strings.xml` the same way they check Kotlin and Swift literals.
- `check-mobile-ui-literals.py` fails when a composable passes an English literal to `Text(...)`,
  `contentDescription`, or a display parameter such as `title`, `label`, `placeholder` or `onClickLabel`. It
  reads the text parameters of the `design/` and `core/` composables, such as a `ListRow` title, and checks
  them whether the literal is passed by name or by position. It also fails on capitalised labels paired with
  a value for pills and pickers, and on English sentences or phrases built in `core/` and `feature/` code.
  Example addresses, license names, stored values and failure messages that never reach the screen go in
  its short, commented allowlist.
- A translation is a sibling folder with the same keys, such as `values-fr/strings.xml`. Compose picks it
  from the device language, and any key it lacks falls back to English.
- A translation may only hold keys English still has. Run `python3 scripts/check-translation-coverage.py --fix`
  to drop orphaned keys. CI fails while any remain. The language picker marks a language Partial with the
  share of strings it translates, which the build works out from the `strings.xml` files.
- Submit shared UI translations through [Tandem on Weblate](https://hosted.weblate.org/projects/tandem/).
  Weblate sends translations to GitHub as pull requests. CI fails a pull request that drops a
  translation or turns it back into the English text while the English is unchanged. When that is intended,
  such as a translator choosing the English word, add the `translations-reviewed` label and re-run CI.

### Weblate component settings

The [Shared UI component](https://hosted.weblate.org/projects/tandem/shared-ui/) tracks
`Nischay-Pro/tandem` through the Hosted Weblate GitHub App. The App manages push credentials and
translation pull request branches.

| Setting                        | Value                                                                    |
| ------------------------------ | ------------------------------------------------------------------------ |
| Component                      | Shared UI (`shared-ui`)                                                  |
| Version control system         | GitHub App                                                               |
| Source code repository         | `https://github.com/Nischay-Pro/tandem.git`                              |
| Repository branch              | `main`                                                                   |
| Push on commit                 | Disabled during cutover                                                  |
| File format                    | Compose Multiplatform Resource                                           |
| File mask                      | `mobile/composeApp/src/commonMain/composeResources/values-*/strings.xml` |
| Monolingual base language file | `mobile/composeApp/src/commonMain/composeResources/values/strings.xml`   |
| Template for new translations  | Leave empty                                                              |

Check that the existing locale files appear in the component, including the region-specific locales.
Verify that a push to `main` updates the component and that a Weblate translation opens a pull request.
Disable the old Crowdin GitHub connection at cutover so only Weblate publishes translation updates.
