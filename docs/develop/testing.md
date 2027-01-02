# Test Tandem

For contributors checking API and mobile changes before review. Run the API
quality gate in its Compose environment and use CI for platform-specific checks.

:::info[On this page]

- [API quality gate](#api-quality-gate) → Docker Compose integration suite
- [Mobile checks](#mobile-checks) → JVM, Android, and iOS checks

:::

## API quality gate

1. **Run the integration-test profile** from the repository root:

   ```sh title="Run API tests in Docker"
   docker compose -f docker-compose.dev.yml --profile test run --build --rm integration-tests
   ```

   It runs formatting, lint, type checks, API tests, and coverage against a
   disposable PostgreSQL database. Use synthetic data only.

   **Check:** the command exits successfully. If it fails, read the first
   failing check in its output, fix that issue, then rerun the command. For
   local API behavior with Actual, follow
   [Actual compatibility tests](actual-compatibility-tests.md).

The test profile uses Docker because it provides the API's pinned Node and
PostgreSQL versions. Direct `pnpm check:all` needs `DATABASE_URL` to point to a
disposable database so the store's integration tests can run.

## Mobile checks

1. **Run the JVM and Android-host checks** from `mobile/`:

   ```sh title="Run mobile tests and lint checks"
   ./gradlew \
     :api-client:jvmTest :api-client:ktlintCheck \
     :data:jvmTest :data:ktlintCheck \
     :composeApp:testAndroidHostTest :composeApp:ktlintCheck \
     :androidApp:testDebugUnitTest :androidApp:ktlintCheck \
     :wearApp:testDebugUnitTest :wearApp:ktlintCheck \
     :watch-protocol:jvmTest :watch-protocol:ktlintCheck \
     :baselineprofile:ktlintCheck
   ```

   **Check:** every task succeeds. If Gradle cannot find Java or the Android
   SDK, use the [toolchain guide](toolchain.md) and set `ANDROID_HOME` if
   needed.

2. **Use CI for the full platform gate.** Push a branch and review the
   Android, iOS, API-client, and documentation jobs in GitHub Actions.

   **Check:** all required jobs pass. The `ios` CI job runs conditionally on
   macOS when `scripts/ci-ios-needed.sh` reports iOS-relevant changes, since iOS
   simulator and Xcode host tests are not verified by a Linux build. If a job
   fails, use its log and rerun the matching command from the workflow before
   changing code.

For docs-only changes, CI runs the documentation and formatting checks
and validates the pull request title and description. The docs-only paths
are Markdown files, `docs/features.yml`, `docs/images/`, and `website/`.
Changes outside those paths trigger the full suite, including conditional
platform jobs. On `main`, CI compares against the last commit that passed
the full suite so a docs-only push still catches untested code changes.

## Static checks

The documentation job also runs these on every change. Each must report
nothing. Linters keep their default limits: fix the code instead of raising a
limit, turning a rule off, adding a baseline or excluding a file.

- **Gradle wrapper:** the wrapper JAR must match a published Gradle release.
- **ShellCheck:** every tracked shell script, found by its `.sh` name or a
  `sh` or `bash` shebang, so the Git hooks and `mobile/gradlew` are included.
  `scripts/shellcheck.sh` runs the pinned ShellCheck image that CI, actionlint
  and the tests use, so run it locally rather than another ShellCheck version,
  which can disagree. actionlint runs the same ShellCheck on every workflow
  `run:` block, and `scripts/check-github-workflows.sh` fails if it ever stops
  doing so. `scripts/check-shellcheck-directives.sh` fails on any `shellcheck`
  directive that disables a check, in a script or a workflow `run:` block, a
  `.shellcheckrc` that turns checks off, and `SHELLCHECK_OPTS` in workflows or
  scripts.
- **gradlew:** `gradle wrapper` writes three `shellcheck disable` comments into
  `gradlew`, so after a manual wrapper upgrade run
  `scripts/strip-gradlew-shellcheck-disables.sh`. For Dependabot's wrapper
  updates, the `Maintenance: Strip gradlew ShellCheck comments` workflow runs it
  and commits the result to the Dependabot branch. Dependabot then stops
  rebasing that pull request. Comment `@dependabot recreate` to rebuild it, and
  the workflow runs again. CI runs on `dependabot/` branches, including ones a
  workflow starts, only read the Gradle cache and never get its encryption key:
  the key lives only in GitHub environments, with no repository-level copy,
  and the `gradle-cache` one serves only `main`.
- **SwiftLint:** the Swift sources, when a Swift file or `.swiftlint.yml`
  changes. `.swiftlint.yml` adds opt-in rules and treats warnings as errors, and the
  default limits stay. The only exceptions are the two `@Guide` descriptions
  the on-device model reads, which are single string literals passed to a
  macro, so they keep a `swiftlint:disable:next line_length` line. It runs in
  the SwiftLint Docker image:

  ```sh title="Run SwiftLint in Docker"
  docker run --rm -v "$PWD:/work:ro" -w /work ghcr.io/realm/swiftlint:0.65.1 lint --quiet
  ```

- **Stable dependencies:** `scripts/check-prerelease-dependencies.py` fails
  when the version catalog, Gradle wrapper, `package.json` files or Python
  requirements use a snapshot, alpha, beta, release candidate, dev or milestone
  version. A pre-release Tandem really needs goes in the script's `ALLOWED`
  list with the reason.
- **Licences:** `scripts/check-licenses.py` fails when a production npm
  package's licence isn't compatible with Tandem's AGPL-3.0. The accepted
  licences are listed in the script. The documentation website's packages
  aren't checked, since the site isn't shipped software.
- **Unused strings:** `scripts/check-unused-strings.py` fails when a string in
  the shared Compose resources or an Android `strings.xml` is never used. Run
  it with `--fix` to remove such strings from English and every translation.

The `API breaking changes` workflow runs on every pull request and must pass
before merging. When the pull request changes `docs/api/openapi-v1.json`, it
compares it with the spec on `main` using oasdiff and fails on a breaking
change, such as a removed path or a new required field. Otherwise it passes at
once. If the break
is intended, add the `api-breaking-reviewed` label: the workflow runs again
when labels change and reads them at run time, so the check passes straight
away. The quality gate already fails when the committed spec doesn't match the
API (`pnpm api:openapi:check`).

## Security and runner reports

- **Dependency graph:** every push to `main` sends the dependencies the mobile
  build resolves to GitHub, so Dependabot alerts cover Gradle libraries too.
- **OpenSSF Scorecard** rates the repository's supply-chain practices on each
  push to `main` and weekly, and reports findings in code scanning.
- **Runner resources:** every job that sets up the mobile build adds its peak
  CPU, memory, swap and disk use to the job summary.
- **Emulator tests:** a weekly workflow runs the data layer's device tests on
  an Android emulator and a launch test of the watch app on a Wear OS emulator.
- **Baseline profile and benchmarks:** a weekly run generates the startup
  profile, runs the macrobenchmarks and opens a pull request when the profile
  changed. CI runs the same job, and **Required CI** needs it to pass, for pull
  requests that change what it is built from: `mobile/baselineprofile/`,
  `mobile/androidApp/build.gradle.kts`, the root Gradle build files,
  `gradle.properties`, `libs.versions.toml` (which pins the benchmark and
  profile libraries), the generated profiles, the demo budget seeding scripts
  and the two baseline profile workflows. Other pull requests
  show the job as skipped. App code changes are left to the weekly run, because
  the job takes over an hour.

## Fuzz testing

[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) fuzzes the parsers
that read outside input: watch link frames and envelopes, the watch's Data
Layer messages, statement files (CSV, Excel, OFX, QIF and CAMT), order history files, server
addresses and recovery key QR codes. Each target is a `*Fuzzer` object with a
`fuzzerTestOneInput` function in a module's JVM or Android-host tests. A parser
may fail only with its own documented exception, and where it has an encoder
the target also checks the round trip.

- **Seeds run as tests:** each target's seeds are in
  `src/<test source set>/resources/fuzz/<target>/`, and `FuzzSeedsTest` runs
  them with the ordinary tests. Add a crashing input to that folder to keep the
  fix covered.
- **CI:** `fuzz.yml` fuzzes for 10 minutes on Monday, Wednesday and Friday,
  and for 5 minutes on pull requests that change a fuzzed parser. Gradle
  compiles the targets and collects the classpath it verified, and
  `scripts/fuzz-parsers.sh` runs Jazzer on each target in turn, starting from
  its seeds. A crash fails the job and keeps its input and a Java reproducer as
  the `fuzz-crashes` artifact for 5 days. A new target needs a line in the
  script and a seed folder.
- **Locally:** with Java 25, build the classpaths from `mobile/`, then run the
  script from the repository root with a total time in seconds and, if you
  like, the targets to fuzz. Crashing inputs land in `fuzz-crashes/`.

  ```sh title="Fuzz watch protocol bundle parser"
  (cd mobile && ./gradlew :watch-protocol:fuzzBundle)
  scripts/fuzz-parsers.sh 120 link_frame link_envelope
  ```

## Test APK for pull requests

When a pull request changes `mobile/`, CI also builds a debug APK of the phone
app and keeps it for 7 days. Once CI finishes, a comment on the pull request
links to it with a QR code to scan from the phone, and later runs update that
comment and delete the pull request's older test APKs. Download it while signed
in to GitHub.

The APK uses the debug package name (`.localtest`), so it installs next to the
store and nightly apps, and its version name ends in `-pr` and the pull request
number. It's signed with a debug key made for that pull request and kept in its
CI cache, never with the release or nightly keys, so builds of the same pull
request update each other. Uninstall another pull request's test app first.

## Install local Git checks

1. **Install the repository hooks once:**

   ```sh title="Install git hooks"
   ./scripts/install-git-hooks.sh
   ```

   The pre-commit hook checks formatting and mobile text/design rules, and runs
   targeted lint or compilation for staged source files. The pre-push hook
   runs broader repository and mobile checks.

   **Check:** a local commit runs the hook without an installation error. If
   a hook is missing, rerun the installer. Hooks do not replace CI. Use CI to
   check Xcode and simulator behavior.

2. **On a machine that can't run Gradle,** turn on light mode:

   ```sh title="Enable lighter git hooks"
   git config tandem.lightHooks true
   ```

   The hooks then skip the Gradle build, and workflow checks when Go is
   missing. Kotlin style is still checked: both hooks run
   `scripts/ktlint.sh`, which downloads the pinned ktlint and its
   dependencies once, verifies them against Gradle's dependency verification
   metadata and needs only Java, Python and gpg. CI still builds and tests every
   change.

## Secret and personal details checks

The pre-commit hook and CI block secrets and personal details before they
reach GitHub:

- **gitleaks** scans staged changes on commit. In CI it scans the checked-out
  tree and the pull request's own commits, or the whole history of the commit
  a push builds. Install it from the
  [gitleaks releases](https://github.com/gitleaks/gitleaks/releases) or your
  package manager (`brew install gitleaks`). Without it, the hook prints a
  notice and skips the scan, though CI still runs it.
- **`scripts/check-personal-details.py`** rejects private hostnames under the
  project domain, email addresses and international phone numbers. It prints
  the file, line and kind of match, never the value. Use `example.com`,
  `example.org` or `example.net` addresses in tests and docs.

To allow a false positive, fix the text if you can. Otherwise add a narrow
entry with a short reason: an `[[allowlists]]` entry in `.gitleaks.toml`, or
an `EMAIL_ALLOWLIST` entry in `scripts/check-personal-details.py`. Never
allowlist a real secret. Rotate it instead.

## Demo budget

`pnpm demo:up` starts a local Actual server on `http://localhost:5006`
(password `demo-password`) and loads two fictional budgets: "Demo household"
(envelope) and "Demo household (tracking)". Each has 13 months of history
ending today, built from a fixed seed by `scripts/demo-budget/generate.mjs`.
`docker compose -f docker-compose.dev.yml up` starts the same server alongside
the API. The data persists in a Compose volume. `pnpm dev:down --volumes`
clears it.

`scripts/demo-budget/manifest.json` lists what the budgets contain. After
changing the generator, run `pnpm demo:manifest` and commit the new manifest.
CI checks it with `node --test scripts/demo-budget/generate.test.mjs`. Set
`DEMO_TODAY=YYYY-MM-DD` to load the exact data the manifest describes.

Optional: `pnpm test:mutation` runs incremental API mutation tests.
`pnpm test:mutation:full` forces the full configured set. GitHub Actions also
runs the full suite weekly and on manual dispatch. See
[Build Tandem from source](build-from-source.md) to build the apps and API.

## Empty budget

New budgets made in the app start from
`mobile/composeApp/src/commonMain/composeResources/files/empty-budget.sqlite`,
the file Actual itself creates for a new budget with every migration run.
After updating `@actual-app/api`, run `node scripts/empty-budget/generate.mjs`
and commit the new file so new budgets match the server's Actual version.

## iOS build for a registered device

`ios-device-build.yml` (run by hand) builds a Release app signed for
development, so it installs only on the iPad registered by the
`IOS_DEVICE_UDID` secret in the `ios-device-build` environment and accepts presses from the accessibility
inspector for driving and profiling it over USB.

- The workflow registers the device and revokes development certificates
  left by earlier runs (`scripts/ios-device.mjs`), then archives and signs with
  the App Store Connect key.
- The `.ipa` is encrypted to the certificate in the
  `IOS_DEVICE_BUILD_RECIPIENT` secret before it becomes an artifact. The artifact is kept for one day.
- Only the holder of the matching private key can decrypt it:
  `openssl smime -decrypt -binary -inform DER -inkey recipient-key.pem -in Tandem-device.ipa.p7m -out Tandem-device.ipa`
- The device identifier lives only in the secret and is never printed.
