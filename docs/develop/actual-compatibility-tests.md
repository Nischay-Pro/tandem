# Actual compatibility tests

`scripts/test-actual-compatibility.sh` checks Tandem's direct sync against the
pinned Actual server releases:

1. Starts the pinned Actual image and bootstraps a password.
2. Seeds envelope and tracking budgets, then creates end-to-end encrypted
   budgets, all with Actual's own client. `services/api/scripts/rekey-budget.ts`
   then gives one a key like the ones made up to Actual 26.12 and the other one
   like the ones Actual 27.1 makes, so both kinds are opened whichever release
   the client is, and the script stops when either key is of the other kind.
3. Runs the Kotlin round trips: every budget edit applied through Actual and read
   back by Actual's client, and both encrypted budgets opened, edited and read back.
4. Runs OpenID sign-in against a fresh server of each pinned release. The test
   checks that the old return address is refused, Tandem's current return address
   is accepted, and the token works.
5. Compares offline edits with Actual's own client. See [Twin run](#twin-run).
6. Imports bank rows with their own ids over an add, a transfer, a split
   and statement rows Tandem made, with Actual's own client, and fails if Actual adds any of them again.

CI runs it in the API client job. Run it locally with Docker and the Android SDK:

```sh title="Run compatibility tests"
./scripts/test-actual-compatibility.sh
```

## Twin run

The twin run answers one question: when a phone edits a budget offline and
someone else changes the same thing meanwhile, does Tandem end up with what
Actual's own client would have?

1. Two identical budgets are seeded, 50 days in the past.
2. Actual's client plays the phone on one. Offline, it makes each edit on Monday.
3. On both budgets, a second Actual client changes the same things on Tuesday and
   syncs. A third edits on Tuesday too, but stays offline.
4. The phone reconnects on Wednesday. On the other budget, Tandem is the phone
   (`ConvergenceWithActualTest.kt`).
5. The third device reconnects. A fresh Actual client then reads both budgets,
   and every cell must match.

It runs against each pinned Actual release, and on an encrypted budget. The
client that plays Actual is always the pinned `@actual-app/api`.

The cases are in `scripts/actual-fixtures/twin-cases.mjs`. Where Tandem still
differs from Actual, the case lists the cell under `differs` with both values.
The run fails on a difference that isn't listed, and on a listed one that is
gone. When Tandem starts to agree with Actual, delete the line.

Tandem's side sends each edit through the API client, with the time it was made.
When another device changed the same thing since, Tandem asks instead of sending,
and the test checks that it does. Nobody answers here, so Actual's version stays. It doesn't cover the app's
own queue of waiting edits: its order, its merging or how it shows them.

To add a case, add it there and make the same edit in
`ConvergenceWithActualTest.kt`.

## Other Actual versions

`./scripts/test-actual-compatibility.sh --edge` uses Actual's current
development image for all scenarios and omits the older-release runs.
The `actual-edge.yml` workflow runs it daily outside the pull request checks.

When Actual releases a new version, update the image digest in the script and
the fixtures, then rerun.

CI also runs `scripts/check-actual-fixtures.sh`. It re-records the parity
fixtures with the pinned `@actual-app/api` and fails when Actual's results
differ from the committed ones, so bumping `@actual-app/api` shows exactly what
Tandem has to follow. Run it locally to re-record the fixtures.

The Sankey card's graphs are recorded separately, because Actual builds them in
its desktop client, which isn't published to npm. The script reads that file from
Actual's repository, so it needs network access. It runs it, so for each version
it lists the release's commit and the file's SHA-256, and stops before running
anything when the file differs. It doesn't run Actual's database queries: it
answers the budget view's months from its own records, and adds up the spent
view's rows itself.

```sh title="Re-record the Sankey card fixture"
node scripts/actual-fixtures/generate-sankey.mjs
pnpm exec prettier --write "mobile/data/src/jvmTest/resources/actual/sankey/*.json"
```

The formula cards' REGEX functions are recorded from Actual's spreadsheet plugin,
read from its repository and checked against its hash in the same way. Point the
script at a folder where `npm install hyperformula@3.5.0` was run.

```sh title="Re-record the REGEX fixture"
node scripts/actual-fixtures/generate-formula-regex.mjs /tmp/hyperformula
pnpm exec prettier --write "mobile/data/src/jvmTest/resources/actual/formula-regex/*.json"
```

The balance forecast fixtures are recorded separately, because the card's chart
is worked out in Actual's desktop client, which isn't published to npm. The
script reads those files from Actual's repository, so it needs network access. It
runs them, so for each version it lists the release's commit and the SHA-256 of
every file, and stops before running anything when a file differs. To add a
version, read the files at the release's commit, then commit their hashes to the
list. This prints one:

```sh title="Hash a file of Actual's balance forecast card"
curl -fsSL "https://raw.githubusercontent.com/actualbudget/actual/<commit>/packages/desktop-client/src/components/reports/reportRanges.ts" | sha256sum
```

```sh title="Re-record the balance forecast fixture"
TZ=UTC node scripts/actual-fixtures/generate-balance-forecast.mjs
pnpm exec prettier --write "mobile/data/src/jvmTest/resources/actual/balance-forecast/*.json"
```

Tandem supports the three latest Actual releases. The code always follows the
newest release. When a new release changes logic Tandem ports:

1. Add its `ActualRelease` entry and write the new behaviour as the main code.
2. Move the previous release's behaviour into `Legacy<release>.kt`, which
   implements `ActualLegacyRules`. Any larger old code goes in files named
   `Legacy<release>*.kt`, and its tests in `Legacy<release>Test.kt`.
3. Record the new release's goal-template fixtures with
   `scripts/actual-fixtures/generate-goal-templates.mjs`. They go in their own
   `goal-templates/<major>.<minor>/` folder.

Each older release also does what the releases after it did differently, so
`Legacy2611` delegates to `Legacy2612` and overrides only its own differences.
A release that isn't out yet counts as the newest code, while servers that report
no version get the newest announced release's rules.

When a release leaves the window, delete its `ActualRelease` entry, its
`Legacy<release>*` files and its fixture folder, and raise
`MINIMUM_ACTUAL_VERSION`. Nothing else changes.

An entry added before its release is out takes `announced = false`. It is still followed
when a server reports that version, but it stays out of the supported window and the
update notices, so no one is told their support is ending. Removing that argument, once
the release is out, is the whole switch.
