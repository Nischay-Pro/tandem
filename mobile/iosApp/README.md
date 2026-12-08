# iOS host app

Open `TandemForActual.xcodeproj` and select the shared `TandemForActual` scheme.
The Xcode build phase invokes the mobile Gradle wrapper to build and link the
`ComposeApp` framework.

To build a simulator app from the `mobile/` directory on macOS:

```sh
xcodebuild \
  -project iosApp/TandemForActual.xcodeproj \
  -scheme TandemForActual \
  -destination 'generic/platform=iOS Simulator' \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=YES \
  build
```

The scheme's build pre-action writes the git-ignored
`Configuration/Version.xcconfig` with the local version, such as
`2026.12.3-local`, through `scripts/version.sh`. Release scripts pin their own
version in that file, and `MARKETING_VERSION`, `CURRENT_PROJECT_VERSION` or
`TANDEM_VERSION` on the `xcodebuild` command line override it.

Running on a physical iPhone requires an Apple development team selected in
Xcode. Background refresh uses the identifier declared in `Info.plist`; the app
registers it at launch and schedules it only when the user enables background
sync and has selected a budget. iOS treats the six-hour date as an earliest
start and chooses whether and when to run the refresh.

The macOS mobile CI job builds this Xcode simulator target. This Linux
workspace cannot run Xcode locally. The build checks Swift, project wiring,
framework linking, and assets; scheduled-task behavior still requires a
simulator or device runtime check before it is treated as verified.

The `TandemShare` extension adds Tandem to the share sheet for text. It saves the
shared text to the `group.app.tandemforactual.ios` App Group, and the app turns
it into a prefilled transaction when it next becomes active. Signing for a device
needs that App Group enabled for both `app.tandemforactual.ios` and
`app.tandemforactual.ios.share` in the selected team.

The `TandemWidgets` extension (iOS 17 and later) adds "Left to spend", "Ready to
assign" and "Quick add" widgets. After each sync and whenever the app leaves the
screen, the app saves a small summary to the same App Group: this month's totals
and expense category balances, already formatted, or only the budget's name while
app lock, privacy mode or encryption protect it. The widgets read only that file
and never use the network. Signing for a device needs the App Group enabled for
`app.tandemforactual.ios.widgets` too.

The `TandemWatch` app (watchOS 10 and later) is embedded in the iPhone app and
installs only alongside it. It shows left to spend, pinned categories and the
next bills, and adds transactions typed on the watch. The iPhone sends it a
summary of at most 2 KB through WatchConnectivity's application context, and the
watch's additions come back as queued user info transfers, each with an id so a
repeat adds nothing. The iPhone adds them to the outbox like any automation app,
and Change History names the watch. Nothing on the watch signs in or reaches the
server. `TandemWatchComplications` reads the last summary from the watch's copy
of the App Group. Code in `Watch/Shared` is compiled into the iPhone app too, so
its tests run in the iPhone simulator job; the watch targets are built there as
part of the app. Signing for a device needs the App Group enabled for
`app.tandemforactual.ios.watchkitapp` and
`app.tandemforactual.ios.watchkitapp.complications`.

Each shipped bundle (the app, `TandemShare`, `TandemWidgets`, `TandemWatch` and
`TandemWatchComplications`) has a `PrivacyInfo.xcprivacy` in its Copy Bundle
Resources phase, which App Store Connect requires. They declare no tracking or
collected data, and the reason for every required-reason API the bundle uses,
including those linked in by Compose Multiplatform and the bundled SQLite. When
code starts using another required-reason API, add its reason to that bundle's
manifest.
