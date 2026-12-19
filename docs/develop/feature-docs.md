# Feature docs

Every user-facing feature of the app has docs. [`docs/features.yml`](https://github.com/Nischay-Pro/tandem/blob/main/docs/features.yml)
maps each part of the app people can reach to the docs page that explains it,
and CI fails when a new one lands without an entry.

## What counts

`scripts/feature-surfaces.py` reads the source, without building it, and lists
each surface with an id `kind:NAME`:

- screens (`route:`), Settings search entries (`settings-entry:`), switches
  and choices in Settings (`setting:`) and connected services (`connection:`)
- App Intents and App Shortcuts, AppFunctions, Tasker plugins, App Actions,
  launcher shortcuts and the iOS Home Screen quick action
- widgets, controls, the Quick Settings tile, Wear OS tiles, complications and
  watch screens
- notification types and channels, deep links, share targets, keyboard
  shortcuts and header menu actions
- the lists people choose from: Home sections, reports, report insight cards,
  Budget checkup checks, goal templates, rule actions, layouts and themes.

Run `python3 scripts/feature-surfaces.py` to see them with their source line
and English label.

## Add an entry

When you add one of these, document it in a short section of the page that
covers it, using the exact words the app shows. Then add its id to
`docs/features.yml`:

```yaml title="Map a surface in docs/features.yml"
surfaces:
  route:TAGS:
    docs: using/features/tags.md#the-tags-screen
```

- **`docs`** is a page under `docs/`, with an optional `#anchor` as the docs
  site builds it: lowercase, punctuation dropped and every space turned into a
  dash, so `Local / LAN server address fallback` becomes
  `#local--lan-server-address-fallback`.
- **`label`** is optional. The check looks for the surface's label on the page,
  ignoring case. Set `label` to the words the page uses only when the source
  has no label or the screen title is a sample, such as an account name.
- **`internal`** takes a reason, for the few surfaces that aren't features of
  their own, such as the splash screen or a picker inside another form.
- **`kind:*`** covers every surface of a kind on one page, such as
  `android-widget:*`. A single-surface entry wins over the glob.

Then run `python3 scripts/check-feature-docs.py`. It fails on a surface with no
entry, an entry that matches nothing, a missing page or anchor, a label the
page doesn't mention, and an `internal` entry without a reason. There's no
allowlist: when you rename or remove a surface, update its entry.

## Screenshots

Every page under `docs/using/` shows the screens it explains, in light and
dark. Declare them under `pages:` in `docs/features.yml`:

```yaml title="Declare page screenshots in docs/features.yml"
pages:
  using/sync-center.md:
    screens: sync-center
  using/features/credit-cards.md:
    screens: account-detail:Rewards credit card
  using/features/planning.md:
    images: features/planning-goals-debt-{mode}
  using/privacy.md:
    exempt: Privacy policy text.
```

- **`screens`** lists screens the debug build's screenshot script opens
  against the demo budget: a route name in lowercase with dashes, such as
  `sync-center` for `AppRoute.SYNC_CENTER`, or one of the script's own names in
  `ScreenshotScriptEffect.kt`, such as `add` or `account-detail`. Add
  `:<name>` to pick an account, category or transaction payee by name, and
  `@end` to scroll to the bottom of the screen before the capture. Each
  screen becomes `docs/images/screenshots/pages/page-<screen>-light.webp` and
  `-dark.webp`, with the name slugged in: `account-detail:Car loan@end` becomes
  `page-account-detail-car-loan-end`.
- **`images`** lists composed images from
  `scripts/screenshots/site-images.json`, such as the feature strips. Use
  `{mode}` for the light and dark pair (only watch faces have one look).
- **`exempt`** takes a reason, for the few pages with no screen in the app,
  such as install steps, the privacy policy or automations that run in another
  app.

Show each image on its page with the light file and alt text that says what
the screen shows. The docs site swaps in the dark file in dark mode:

```markdown title="Embed a page screenshot"
![Sync Center listing changes waiting to sync and the last sync time](../images/screenshots/pages/page-sync-center-light.webp)
```

The check fails on a page with no entry, a screen the script can't open, an
image that isn't in `site-images.json`, a missing light or dark file, and a
page that doesn't show its image with alt text.

### Capture new screens

`scripts/screenshots/page-captures.py` builds the Android capture list from
`docs/features.yml`, so a new screen needs no change to the capture scripts.
Run the **CI: app screenshots** workflow with **features** to capture every
screen on an emulator against the seeded demo budget. Its
`android-feature-screenshots-*` artifacts hold the raw captures. Turn them into
the docs images with:

```sh title="Process captured screenshots"
node scripts/screenshots/site-assets.mjs <downloaded captures folder>
```

The monthly run with **store** does the same and opens a pull request with the
refreshed images.

Home screen widgets are rendered with demo data rather than placed on a
launcher. On Android, the **widgets** batch opens the debug build's
`WidgetPreviewActivity`, which draws each widget's real views at the sizes the
docs list. On iOS, the **Render the iOS widgets** job builds the widget
extension's SwiftUI views into a throwaway package with
`scripts/screenshots/capture-ios-widgets.sh` and renders them on a simulator.

## Diagrams

Architecture and flow diagrams use [D2](https://d2lang.com/). Source files live in
`docs/images/diagrams/*.d2`, and compiled light and dark SVGs are committed
beside them so the docs site swaps themes without external fetches.

After editing any `.d2` file, regenerate both variants:

```sh title="Regenerate D2 light and dark SVGs"
./scripts/build-diagrams.sh
```

The `Docs: site and F-Droid repository` workflow verifies in CI that the
committed SVGs match the `.d2` sources.
Their captures are in the `android-feature-screenshots-widgets` and
`ios-widget-screenshots` artifacts.
