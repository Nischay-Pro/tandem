# Toolchain and Kotlin API client

`mobile/api-client` is a handwritten Kotlin Multiplatform Ktor client module. It
contains `DirectBudgetSyncRemote` for direct sync with your Actual Budget
server (sign-in, budget catalog, and `/sync/sync` protocol calls) and
`ExtensionSyncClient` for the optional Tandem Extension Sync service. The
checked-in [`docs/api/openapi-v1.json`](../api/openapi-v1.json) OpenAPI contract
remains the source-of-truth gate for extension sync route changes.

The Compose app calls these APIs to sign in, list available budgets, perform
local-first sync with Actual, and optionally sync sealed planning records. The
persistence and sync lifecycle are documented in
[offline sync and conflict handling](../using/offline-sync-and-conflicts.md).

For a source build, see [Build Tandem from source](build-from-source.md). For
the test commands and platform coverage, see [Test Tandem](testing.md).

The module targets Android (compileSdk 37.1, minSdk 26) and iOS (device ARM64 and
Apple Silicon simulator). iOS framework compilation and Xcode integration run on
macOS, because a Linux build cannot validate Apple toolchains.

## Pinned toolchain

- Node.js 26.15.0
- pnpm 12.16.1
- PostgreSQL 19.0
- Kotlin Multiplatform Gradle plugin: 2.4.21
- Android Gradle plugin: 9.5.3
- Gradle wrapper: 9.9.4
- OpenAPI KMP Gen: 1.6.0 (remains pinned in `mobile/gradle/libs.versions.toml`, though `:api-client` no longer applies the generator plugin)
- ktlint Gradle plugin: 15.0.1
- Kover: 0.9.11
- JVM runtime: Java 25
- Android compile SDK: 37.1, minSdk: 26
- Xcode 27 with the iOS 27 SDK (GitHub `xcode-27` runner, which App Store uploads need from April 2027)

These are the versions used by the build and CI. The documentation check compares
them with the package manifests, Dockerfiles, Compose files, version catalog,
Gradle wrapper, Android build files, and CI setup. Update them in one tested
toolchain change.

## Build and lint

The fast GitHub Actions syntax and expression check is pinned to actionlint
1.7.12, followed by the zizmor 1.33.1 security audit (configured in
`.github/zizmor.yml`, and set `GH_TOKEN` to include its online checks). Run both
from the repository root with:

```sh title="Check GitHub workflows"
./scripts/check-github-workflows.sh
```

From `mobile/`:

```sh title="Verify data module"
./gradlew :data:jvmTest :data:koverVerify :data:ktlintCheck \
  :api-client:compileAndroidMain :api-client:compileCommonMainKotlinMetadata \
  :api-client:jvmTest :api-client:koverVerify :api-client:ktlintCheck
```

This verifies Android, JVM behavior, coverage, and lint across `:data` and
`:api-client`. The app targets and Android host can be compiled with:

```sh title="Verify Android compose module"
./gradlew :composeApp:compileAndroidMain :composeApp:ktlintCheck :androidApp:assembleDebug
```

Warnings fail the build: Kotlin, Gradle build scripts, Swift, Android lint, and ESLint treat them as errors.

CI also compiles both iOS ARM64 targets on macOS with Xcode installed. To run
those tasks locally, use:

```sh title="Verify iOS API client targets"
./gradlew :api-client:compileKotlinIosArm64 :api-client:compileKotlinIosSimulatorArm64
```

Kover enforces JVM line coverage across `:api-client` (common and JVM source
sets), and contract tests check routes, methods, and headers against the
extension sync API. iOS simulator tests run separately.

When changing extension sync routes or schemas, update the Fastify schemas,
regenerate `docs/api/openapi-v1.json` with `pnpm api:openapi:generate`, and
update `ExtensionSyncClient` and its tests to match.
