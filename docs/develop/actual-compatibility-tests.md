# Actual compatibility tests

`scripts/test-actual-compatibility.sh` checks Tandem's direct sync against the
pinned Actual server release:

1. Starts the pinned Actual image and bootstraps a password.
2. Seeds envelope and tracking budgets, then creates end-to-end encrypted
   budgets, all with Actual's own client. One of them then gets a key like the
   ones Actual 27.1 makes, from `services/api/scripts/rekey-budget.ts`.
3. Runs the Kotlin round trips: every budget edit applied through Actual and read
   back by Actual's client, and both encrypted budgets opened, edited and read back.
4. Turns on OpenID at a fresh server of each supported release, with a small
   provider the test runs itself, and signs in: the old kind of return address
   must be refused, the one Tandem listens on accepted, and the token must work.
5. Imports bank rows with their own ids over an add, a transfer, a split
   and statement rows Tandem made, with Actual's own client, and fails if Actual adds any of them again.

CI runs it in the API client job. Run it locally with Docker and the Android SDK:

```sh title="Run compatibility tests"
./scripts/test-actual-compatibility.sh
```

`./scripts/test-actual-compatibility.sh --edge` runs the same tests against
Actual's current development build. The `actual-edge.yml` workflow does that
every day. It doesn't block pull requests: a failure means the next Actual
release may break Tandem.

When Actual releases a new version, update the image digest in the script and
the fixtures, then rerun.

CI also runs `scripts/check-actual-fixtures.sh`. It re-records the parity
fixtures with the pinned `@actual-app/api` and fails when Actual's results
differ from the committed ones, so bumping `@actual-app/api` shows exactly what
Tandem has to follow. Run it locally to re-record the fixtures.

Tandem supports the three latest Actual releases. The code always follows the
newest release. When a new release changes logic Tandem ports:

1. Add its `ActualRelease` entry and write the new behaviour as the main code.
2. Move the previous release's behaviour into `Legacy<release>.kt`, which
   implements `ActualLegacyRules`. Any larger old code goes in files named
   `Legacy<release>*.kt`, and its tests in `Legacy<release>Test.kt`.
3. Record the new release's goal-template fixtures with
   `scripts/actual-fixtures/generate-goal-templates.mjs`. They go in their own
   `goal-templates/<major>.<minor>/` folder.

When a release leaves the window, delete its `ActualRelease` entry, its
`Legacy<release>*` files and its fixture folder, and raise
`MINIMUM_ACTUAL_VERSION`. Nothing else changes.
