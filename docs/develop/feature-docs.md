# Feature docs

Every user-facing feature of the app has docs. [`docs/features.yml`](https://github.com/Nischay-Pro/tandem/blob/main/docs/features.yml)
maps each part of the app people can reach to the docs page that explains it,
and CI fails when a new one lands without an entry.

## What counts

`scripts/feature-surfaces.py` reads the source, without building it, and lists
each surface with an id `kind:NAME`:

- screens (`route:`), Settings search entries (`settings-entry:`), switches
  and choices in Settings (`setting:`) and connected services (`connection:`);
- App Intents and App Shortcuts, AppFunctions, Tasker plugins, App Actions,
  launcher shortcuts and the iOS Home Screen quick action;
- widgets, controls, the Quick Settings tile, Wear OS tiles, complications and
  watch screens;
- notification types and channels, deep links, share targets, keyboard
  shortcuts and header menu actions;
- the lists people choose from: Home sections, reports, report insight cards,
  Budget checkup checks, goal templates, rule actions, layouts and themes.

Run `python3 scripts/feature-surfaces.py` to see them with their source line
and English label.

## Add an entry

When you add one of these, document it in a short section of the page that
covers it, using the exact words the app shows. Then add its id to
`docs/features.yml`:

```yaml
surfaces:
  route:TAGS:
    docs: using/features/tags.md#the-tags-screen
```

- **`docs`** is a page under `docs/`, with an optional `#anchor` as the docs
  site builds it: lowercase, punctuation dropped and every space turned into a
  dash, so `Budget & sync` becomes `#budget--sync`.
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
