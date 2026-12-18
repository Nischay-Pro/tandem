# Build Tandem from source

For contributors building the API or mobile app. The API uses Docker for its
local PostgreSQL service. Android builds need the Android SDK. iOS app builds
need macOS and Xcode.

## What you need

- The versions listed in the [toolchain reference](toolchain.md).
- Git, Docker Compose v2, Node.js, and pnpm for repository tasks.
- Java and the Android SDK for Android builds.
- macOS with Xcode for the iOS app target.

## Get the source and dependencies

1. **Clone the repository:**

   ```sh title="Clone repository"
   git clone https://github.com/Nischay-Pro/tandem.git
   cd tandem
   ```

   **Check:** `README.md` and `package.json` are in the current directory. If
   cloning fails, confirm Git can reach GitHub and retry.

2. **Install the pinned JavaScript dependencies:**

   ```sh title="Install API dependencies"
   pnpm install --frozen-lockfile
   ```

   **Check:** `node --version` and `pnpm --version` match the pinned versions.
   If they do not, install the versions in `mise.toml` and retry.

## Build the API

1. **Build and start the local API and PostgreSQL service:**

   ```sh title="Start development API"
   docker compose -f docker-compose.dev.yml up --build api
   ```

   **Check:** in another terminal, request the API contract:

   ```sh title="Check API capabilities"
   curl --fail http://localhost:19753/extension/v1/capabilities
   ```

   If the API does not start, inspect the Compose output and use the
   [server troubleshooting guide](../deploy/troubleshooting.md). To use Actual
   routes, set `ACTUAL_SERVER_URL` to the address reachable from the API
   container.

## Build the Android app

1. **Build the debug APK** from the `mobile/` directory:

   ```sh title="Assemble Android and Wear OS debug APKs"
   ./gradlew :androidApp:assembleDebug :wearApp:assembleDebug
   ```

   **Check:** Gradle reports success and creates
   `androidApp/build/outputs/apk/debug/androidApp-debug.apk` (and
   `wearApp/build/outputs/apk/debug/wearApp-debug.apk` for Wear OS). If the
   Android SDK is not found, set `ANDROID_HOME` to its installation path. See
   the [toolchain reference](toolchain.md).

2. **Install it on a connected Android device** if you need to inspect the UI:

   ```sh title="List connected devices"
   adb devices -l
   adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
   ```

   **Check:** `adb devices -l` lists the intended device and installation
   completes. If ADB is unavailable, install Android SDK Platform-Tools and
   reconnect the device.

## Reproduce a release APK

Release APKs are reproducible: a rebuild of the release tag gives the same
APK apart from the signature. Use the versions in the
[toolchain reference](toolchain.md).

1. **Build the unsigned release APKs** from a full clone (not shallow), with
   the release version and its version code:

   ```sh title="Check out release tag"
   git checkout <version>
   pnpm install --frozen-lockfile
   cd mobile
   ./gradlew :androidApp:assembleRelease :wearApp:assembleRelease \
     -PtandemVersionCode="$(../scripts/version.sh code release HEAD)" \
     -PtandemVersionName=<version>
   ```

2. **Compare them with the published APKs** using
   [apksigcopier](https://github.com/obfusk/apksigcopier):

   ```sh title="Compare APK builds"
   apksigcopier compare Tandem-<version>.apk \
     --unsigned androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk
   apksigcopier compare Tandem-<version>-wear.apk \
     --unsigned wearApp/build/outputs/apk/release/wearApp-release-unsigned.apk
   ```

   **Check:** both commands exit with status 0.

## Build the iOS app

1. **Bring in the merchant icon pack.** Rendering it takes hours on macOS, so
   Gradle on a Mac refuses to generate it. Generate it on Linux, as the
   `merchant_icon_pack` job in `.github/workflows/ci.yml` does, and copy it to
   the Mac:

   ```sh title="Generate icon pack"
   node scripts/generate-thesvg-icon-pack.mjs \
     --output mobile/composeApp/build/generated/thesvg-icon-pack/composeResources
   ```

   **Check:** `files/merchant-icon-catalog.json` exists in that folder on the
   Mac. macOS CI jobs must download it there and set
   `TANDEM_PREGENERATED_ICON_PACK=true`. `scripts/check-github-workflows.sh`
   fails any that don't.

2. **Build the simulator app** on a Mac with Xcode selected:

   ```sh title="Build iOS app with Xcode"
   xcodebuild \
     -project iosApp/TandemForActual.xcodeproj \
     -scheme TandemForActual \
     -destination 'generic/platform=iOS Simulator' \
     ARCHS=arm64 ONLY_ACTIVE_ARCH=YES \
     CODE_SIGNING_ALLOWED=NO \
     build
   ```

   Run from `mobile/`. The Xcode build phase builds and links the shared
   Compose framework. **Check:** Xcode ends with `BUILD SUCCEEDED`. If it cannot
   find Xcode or the simulator SDK, select a full Xcode installation with
   `xcode-select` and open the project once in Xcode.

For tests, use [Testing and CI](testing.md). For a verified test of the pinned
Actual release, use [Actual compatibility tests](actual-compatibility-tests.md).
