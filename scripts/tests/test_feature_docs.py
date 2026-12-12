#!/usr/bin/env python3
"""Exercise the app surface extractor and the docs/features.yml check on small fixture trees."""

from __future__ import annotations

import importlib.util
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path


SCRIPTS = Path(__file__).resolve().parents[1]


def load(name: str, file: str):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / file)
    assert spec is not None and spec.loader is not None
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


SURFACES = load("feature_surfaces_under_test", "feature-surfaces.py")
CHECK = load("check_feature_docs_under_test", "check-feature-docs.py")

UI = SURFACES.UI
ANDROID = SURFACES.ANDROID
IOS = SURFACES.IOS

STRINGS = """<resources>
    <string name="route_home">Home</string>
    <string name="route_tags">Tags</string>
    <string name="settings_tags">Tags</string>
    <string name="settings_section">Budget &amp; sync</string>
    <string name="lock_editing">Lock editing</string>
    <string name="off">Off</string>
    <string name="menu_switch">Switch budget</string>
    <string name="shortcut_sync">Sync now</string>
    <string name="home_bills">Upcoming bills</string>
    <string name="connection_logos">Show bank logos</string>
    <plurals name="checkup_duplicates">
        <item quantity="one">%1$d possible duplicate</item>
        <item quantity="other">%1$d possible duplicates</item>
    </plurals>
    <string name="theme_dark">Dark</string>
</resources>
"""

MANIFEST = """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <application>
    <activity android:name=".MainActivity">
      <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <data android:scheme="app.tandemforactual" android:host="open" />
      </intent-filter>
      <intent-filter android:label="Import into Tandem">
        <action android:name="android.intent.action.VIEW" />
        <data android:mimeType="text/csv" />
      </intent-filter>
    </activity>
    <receiver android:name=".widget.BudgetWidget" android:label="@string/widget_budget">
      <meta-data android:name="android.appwidget.provider" android:resource="@xml/budget" />
    </receiver>
    <activity android:name=".tasker.TaskerAddActivity" android:label="@string/tasker_add">
      <intent-filter>
        <action android:name="com.twofortyfouram.locale.intent.action.EDIT_SETTING" />
      </intent-filter>
    </activity>
  </application>
</manifest>
"""

FIXTURE = {
    f"{SURFACES.COMPOSE_STRINGS}/strings.xml": STRINGS,
    f"{ANDROID}/res/values/strings.xml": '<resources><string name="widget_budget">Budget</string></resources>',
    f"{ANDROID}/res/values/tasker.xml": '<resources><string name="tasker_add">Add transaction</string></resources>',
    f"{SURFACES.WEAR}/res/values/strings.xml": "<resources />",
    f"{ANDROID}/AndroidManifest.xml": MANIFEST,
    f"{SURFACES.WEAR}/AndroidManifest.xml": '<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application /></manifest>',
    f"{ANDROID}/res/xml/shortcuts.xml": """<shortcuts xmlns:android="http://schemas.android.com/apk/res/android">
  <capability android:name="actions.intent.OPEN_APP_FEATURE" />
  <shortcut android:shortcutId="new-transaction" android:shortcutShortLabel="@string/tasker_add" />
</shortcuts>
""",
    f"{UI}/core/state/AppRoute.kt": """
enum class AppRoute(val title: StringResource) {
    HOME(Res.string.route_home),
    // OLD(Res.string.route_old),
    TAGS(Res.string.route_tags),
    ;
}
""",
    f"{UI}/feature/settings/SettingsSearch.kt": """
internal class SettingsEntry(val title: StringResource, val section: StringResource)
fun index() = listOf(
    SettingsEntry(Res.string.settings_tags, Res.string.settings_section, Lucide.Hash, AppRoute.TAGS),
)
""",
    f"{UI}/feature/settings/SecurityScreen.kt": """
ToggleRow(
    title = stringResource(Res.string.lock_editing),
    subtitle = stringResource(Res.string.lock_editing_detail),
) { }
ChoiceRow(stringResource(Res.string.off), selected = true) { }
ListRow(stringResource(Res.string.route_home), "detail")
/* ToggleRow(stringResource(Res.string.missing_key)) */
""",
    f"{UI}/feature/export/ExportScreen.kt": "",
    f"{UI}/feature/budget/BudgetPreferenceScreen.kt": """
ToggleRow(stringResource(Res.string.lock_editing), "again") { }
""",
    f"{UI}/core/ui/ExternalConnections.kt": """
val all = listOf(ExternalConnection(Res.string.connection_logos, Res.string.connection_logos_detail))
""",
    f"{UI}/app/AppHeaderMenus.kt": """
HeaderMenuAction(Lucide.ArrowLeftRight, stringResource(Res.string.menu_switch), onClick = onSwitch)
internal fun HeaderMenuAction(icon: ImageVector, label: String) {}
""",
    f"{UI}/core/keyboard/Shortcuts.kt": """
global("sync", ShortcutAction.SYNC, Res.string.shortcut_sync, command(Key.R, "r"), ShortcutMenu.GO),
""",
    f"{UI}/core/state/Experience.kt": "enum class HomeModule(val title: StringResource) { UPCOMING_BILLS(Res.string.home_bills) }",
    f"{UI}/core/state/ReportSelection.kt": """
        enum class ReportKind(val title: StringResource) { NET(Res.string.home_bills) }
        enum class ReportInsight(val title: StringResource) { AGE(Res.string.home_bills) }
    """,
    f"{SURFACES.DATA}/actual/ActualDataHealth.kt": "enum class HealthIssueKind {\n    POSSIBLE_DUPLICATES,\n}",
    f"{UI}/feature/checkup/DataHealthScreen.kt": """
fun title(kind: HealthIssueKind) = when (kind) {
    HealthIssueKind.POSSIBLE_DUPLICATES -> Res.plurals.checkup_duplicates
}
""",
    f"{UI}/feature/budget/GoalTemplateDraft.kt": "enum class GoalTemplateKind(val t: StringResource) { FIXED(Res.string.home_bills) }",
    f"{UI}/feature/rules/RuleDrafts.kt": "enum class RuleActionKind(val t: StringResource) { SET_NOTES(Res.string.home_bills) }",
    f"{UI}/core/state/Workspace.kt": "enum class WorkspaceLayout(val t: StringResource) { SINGLE(Res.string.home_bills) }",
    f"{UI}/design/theme/TandemTheme.kt": """
enum class ThemeMode { DARK }
val ThemeMode.labelRes get() = when (this) { ThemeMode.DARK -> Res.string.theme_dark }
""",
    f"{SURFACES.DATA}/store/NotificationPolicy.kt": 'enum class AlertKind(val preference: String) { SYNC_FAILURE("syncReminders") }',
    f"{UI}/app/QuickActionEvents.kt": 'enum class QuickAction(val slug: String) { SCAN_RECEIPT("scan-receipt"), ; }',
    f"{ANDROID}/kotlin/app/tandemforactual/android/assistant/AssistantFunctions.kt": """
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun leftToSpend(category: String): Double = 0.0
""",
    f"{ANDROID}/kotlin/app/tandemforactual/android/Channels.kt": "val name = getString(R.string.notification_channel_budget)",
    f"{SURFACES.WEAR}/kotlin/app/tandemforactual/wear/ui/TandemWearApp.kt": "composable(Routes.GLANCE) { }",
    f"{IOS}/TandemAppIntents.swift": """
struct LeftToSpendIntent: AppIntent {
    static let title: LocalizedStringResource = "Left to spend"
}
struct TandemAppShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: LeftToSpendIntent(), phrases: ["Left in \\(.applicationName)"])
    }
}
""",
    f"{IOS}/Widgets/TandemWidgets.swift": """
struct QuickAddControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "add") { }
        .displayName("Add transaction")
    }
}
struct NetWorthWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "net") { }
        .configurationDisplayName("Net worth")
    }
}
""",
    f"{IOS}/Watch/Complications/TandemComplications.swift": """
struct ToBudgetComplication: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tb") { }
        .configurationDisplayName("To budget")
    }
}
""",
    f"{IOS}/Watch/App/GlanceView.swift": "struct GlanceView: View {\n    var body: some View { Text(\"x\") }\n}\n",
    f"{IOS}/Tests/FakeTests.swift": "struct FakeIntent: AppIntent {}",
    f"{IOS}/IosBudgetNotifications.swift": 'post(identifier: "tandem-sync-failed", title: "Budget sync needs attention", body: "")',
    f"{IOS}/Info.plist": """<plist><dict>
  <key>CFBundleDocumentTypes</key><array><dict><key>CFBundleTypeName</key><string>Bank statement</string></dict></array>
  <key>CFBundleURLTypes</key><array><dict><key>CFBundleURLSchemes</key>
  <array>
    <string>app.tandemforactual</string>
  </array></dict></array>
  <key>UIApplicationShortcutItems</key><array><dict>
    <key>UIApplicationShortcutItemType</key>
    <string>app.add</string>
    <key>UIApplicationShortcutItemTitle</key>
    <string>Add transaction</string>
  </dict></array>
</dict></plist>
""",
}


def write_tree(root: Path, files: dict[str, str]) -> None:
    for rel, content in files.items():
        path = root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(textwrap.dedent(content), encoding="utf-8")


class ExtractorTests(unittest.TestCase):
    def extract(self, overrides: dict[str, str] | None = None):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_tree(root, {**FIXTURE, **(overrides or {})})
            surfaces, problems = SURFACES.extract(root)
        return {surface.id: surface for surface in surfaces}, problems

    def test_lists_every_kind_with_its_english_label(self) -> None:
        surfaces, problems = self.extract()
        self.assertEqual(problems, [])
        labels = {surface_id: surface.label for surface_id, surface in surfaces.items()}
        self.assertEqual(
            labels,
            {
                "android-shortcut:new-transaction": "Add transaction",
                "android-widget:BudgetWidget": "Budget",
                "app-action:actions.intent.OPEN_APP_FEATURE": None,
                "app-function:leftToSpend": None,
                "checkup-check:POSSIBLE_DUPLICATES": "possible duplicates",
                "connection:connection_logos": "Show bank logos",
                "deep-link:scan-receipt": "app.tandemforactual://open/scan-receipt",
                "goal-template:FIXED": "Upcoming bills",
                "home-section:UPCOMING_BILLS": "Upcoming bills",
                "ios-app-shortcut:LeftToSpendIntent": "Left to spend",
                "ios-control:QuickAddControl": "Add transaction",
                "ios-intent:LeftToSpendIntent": "Left to spend",
                "ios-notification:tandem-sync-failed": "Budget sync needs attention",
                "ios-quick-action:app.add": "Add transaction",
                "ios-widget:NetWorthWidget": "Net worth",
                "keyboard-shortcut:sync": "Sync now",
                "layout:SINGLE": "Upcoming bills",
                "menu-action:menu_switch": "Switch budget",
                "notification-channel:budget": None,
                "notification:SYNC_FAILURE": None,
                "report-insight:AGE": "Upcoming bills",
                "report-kind:NET": "Upcoming bills",
                "route:HOME": "Home",
                "route:TAGS": "Tags",
                "rule-action:SET_NOTES": "Upcoming bills",
                "setting:lock_editing": "Lock editing",
                "settings-entry:settings_tags": "Tags",
                "share-target:android-open-with": "Import into Tandem",
                "share-target:ios-open-in": None,
                "tasker-plugin:TaskerAddActivity": "Add transaction",
                "theme:DARK": "Dark",
                "url-scheme:app.tandemforactual": "app.tandemforactual://",
                "url-scheme:app.tandemforactual://open": "app.tandemforactual://open",
                "watch-complication:ToBudgetComplication": "To budget",
                "watch-screen:GlanceView": None,
                "wear-screen:GLANCE": None,
            },
        )

    def test_records_where_each_surface_lives(self) -> None:
        surfaces, _ = self.extract()
        self.assertEqual(surfaces["route:TAGS"].source, f"{UI}/core/state/AppRoute.kt:5")
        self.assertEqual(surfaces["setting:lock_editing"].source, f"{UI}/feature/settings/SecurityScreen.kt:2")
        self.assertEqual(surfaces["setting:lock_editing"].other_sources, [f"{UI}/feature/budget/BudgetPreferenceScreen.kt:2"])

    def test_skips_options_list_rows_comments_and_tests(self) -> None:
        surfaces, _ = self.extract()
        self.assertNotIn("setting:off", surfaces)
        self.assertNotIn("setting:route_home", surfaces)
        self.assertNotIn("setting:missing_key", surfaces)
        self.assertNotIn("route:OLD", surfaces)
        self.assertNotIn("ios-intent:FakeIntent", surfaces)

    def test_reports_missing_strings_and_sources(self) -> None:
        _, problems = self.extract(
            {
                f"{UI}/core/state/AppRoute.kt": "enum class AppRoute(val t: StringResource) { GONE(Res.string.route_gone) }",
                f"{UI}/core/state/Workspace.kt": "class Workspace",
            }
        )
        self.assertIn(f"{UI}/core/state/AppRoute.kt: no English text for Res.string.route_gone", problems)
        self.assertIn(f"{UI}/core/state/Workspace.kt: enum WorkspaceLayout not found", problems)


PAGE = """# Widgets & watches

## Android widget catalog

- **Budget**: what's left to budget.
- **Left to spend**: the categories you pick.

## Local / LAN address

## AppFunctions (`OPEN_APP_FEATURE`)

Uses `leftToSpend`.
"""


def surface(surface_id: str, label: str | None) -> object:
    kind, name = surface_id.split(":", 1)
    return SURFACES.Surface(kind, name, "mobile/App.kt:1", label, "all")


class CheckTests(unittest.TestCase):
    SURFACES = [
        surface("android-widget:BudgetWidget", "Budget"),
        surface("android-widget:CategoryWidget", "Left to spend"),
        surface("app-function:leftToSpend", None),
        surface("route:STARTUP", "Tandem"),
    ]

    def check(self, manifest: str, surfaces=None) -> list[str]:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_tree(root, {"docs/using/widgets.md": PAGE})
            (root / "docs/features.yml").write_text(manifest, encoding="utf-8")
            original, original_pages = CHECK.SURFACES.extract, CHECK.check_pages
            CHECK.SURFACES.extract = lambda _: (self.SURFACES if surfaces is None else surfaces, [])
            CHECK.check_pages = lambda *_: None
            try:
                return CHECK.check(root)
            finally:
                CHECK.SURFACES.extract, CHECK.check_pages = original, original_pages

    VALID = textwrap.dedent(
        """\
        version: 1
        surfaces:
          android-widget:*:
            docs: using/widgets.md#android-widget-catalog
          app-function:leftToSpend:
            docs: using/widgets.md#appfunctions-open_app_feature
          route:STARTUP:
            internal: Splash screen while the app starts.
        """
    )

    def test_accepts_a_complete_manifest(self) -> None:
        self.assertEqual(self.check(self.VALID), [])

    def test_a_new_surface_needs_an_entry(self) -> None:
        errors = self.check(self.VALID, self.SURFACES + [surface("route:TAGS", "Tags")])
        self.assertEqual(len(errors), 1)
        self.assertIn("new surface route:TAGS (Tags)", errors[0])

    def test_an_entry_must_match_a_surface(self) -> None:
        errors = self.check(self.VALID + "  route:GONE:\n    internal: Removed.\n")
        self.assertEqual(errors, ["docs/features.yml:9: route:GONE matches no surface; remove or rename it"])

    def test_pages_and_anchors_must_exist(self) -> None:
        errors = self.check(
            self.VALID.replace("using/widgets.md#appfunctions-open_app_feature", "using/missing.md").replace(
                "#android-widget-catalog", "#android-widget-catalogue"
            )
        )
        self.assertEqual(
            errors,
            [
                "docs/features.yml:3 android-widget:BudgetWidget: docs/using/widgets.md has no heading #android-widget-catalogue",
                "docs/features.yml:3 android-widget:CategoryWidget: docs/using/widgets.md has no heading #android-widget-catalogue",
                "docs/features.yml:5 app-function:leftToSpend: docs/using/missing.md doesn't exist",
            ],
        )

    def test_anchors_keep_a_dash_for_every_space(self) -> None:
        self.assertEqual(self.check(self.VALID.replace("#android-widget-catalog", "#local--lan-address")), [])
        errors = self.check(self.VALID.replace("#android-widget-catalog", "#local-lan-address"))
        self.assertEqual(len(errors), 2)

    def test_the_page_must_mention_each_label(self) -> None:
        surfaces = self.SURFACES + [surface("android-widget:NetWorthWidget", "Net worth")]
        errors = self.check(self.VALID, surfaces)
        self.assertEqual(len(errors), 1)
        self.assertIn("docs/using/widgets.md doesn't mention 'Net worth'", errors[0])

    def test_labels_match_case_quotes_and_markup_loosely(self) -> None:
        surfaces = self.SURFACES + [surface("android-widget:Budget2", "WHAT’S LEFT to budget")]
        self.assertEqual(self.check(self.VALID, surfaces), [])

    def test_a_label_override_replaces_the_source_label(self) -> None:
        manifest = self.VALID + "  route:TAGS:\n    docs: using/widgets.md\n    label: the categories you pick\n"
        self.assertEqual(self.check(manifest, self.SURFACES + [surface("route:TAGS", "Tags")]), [])

    def test_rejects_malformed_entries(self) -> None:
        manifest = (
            self.VALID.replace("internal: Splash screen while the app starts.", "internal:")
            + "  route:STARTUP:\n    docs: using/widgets.md\n"
            + "  route:A*:\n    docs: using/widgets.md\n    internal: Both.\n    label: Tandem\n    note: x\n"
        )
        errors = self.check(manifest)
        self.assertIn("docs/features.yml:9: duplicate entry route:STARTUP", errors)
        self.assertIn("docs/features.yml:15: unknown key 'note' (use docs, internal or label)", errors)
        self.assertIn("docs/features.yml:7 route:STARTUP: 'internal' needs a reason", errors)
        self.assertIn("docs/features.yml:11 route:A*: give exactly one of 'docs' or 'internal'", errors)
        self.assertIn("docs/features.yml:11 route:A*: 'label' only fits a single surface with 'docs'", errors)

    def test_extractor_problems_fail_the_check(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            original = CHECK.SURFACES.extract
            CHECK.SURFACES.extract = lambda _: ([], ["mobile/App.kt: missing"])
            try:
                errors = CHECK.check(Path(directory))
            finally:
                CHECK.SURFACES.extract = original
        self.assertEqual(errors, ["surface extractor: mobile/App.kt: missing", "docs/features.yml is missing."])


SCRIPT = """\
    when (screenshotScript.screen) {
        "budget" -> {
        "account-detail" -> {
    }
    mapOf(
        "rules" to AppRoute.BUDGET_RULES,
    )
"""

ROUTES = """\
enum class AppRoute(
    val title: StringResource,
) {
    BUDGET(Res.string.route_budget),
    SYNC_CENTER(Res.string.route_sync_center),
}
"""

SITE_IMAGES = """\
{
  "layouts": {},
  "images": {
    "hero-{mode}": { "layout": "hero", "shots": [] },
    "watch-showcase": { "layout": "apple-watch", "shots": [] },
    "plain": { "layout": "phone", "shots": [] }
  }
}
"""

SHOT = "../images/screenshots/pages/page-{}-light.webp"


class PageTests(unittest.TestCase):
    def check(self, pages: str, files: dict[str, str], images: list[str]) -> list[str]:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            tree = {
                CHECK.SCRIPT_SOURCE: SCRIPT,
                CHECK.ROUTE_SOURCE: ROUTES,
                CHECK.SITE_IMAGES: SITE_IMAGES,
                "docs/features.yml": "version: 1\nsurfaces:\npages:\n" + textwrap.indent(textwrap.dedent(pages), "  "),
                **files,
            }
            write_tree(root, tree)
            for image in images:
                (root / CHECK.SCREENSHOTS / image).parent.mkdir(parents=True, exist_ok=True)
                (root / CHECK.SCREENSHOTS / image).write_bytes(b"")
            original = CHECK.SURFACES.extract
            CHECK.SURFACES.extract = lambda _: ([], [])
            try:
                return CHECK.check(root)
            finally:
                CHECK.SURFACES.extract = original

    PAGES = """\
          using/sync.md:
            screens: sync-center, account-detail:Everyday checking
          using/budget.md:
            images: hero-{mode}, watch-showcase
          using/privacy.md:
            exempt: Policy text.
        """
    FILES = {
        "docs/using/sync.md": "# Sync\n\n![The Sync Center]("
        + SHOT.format("sync-center")
        + ")\n\n![An account](<"
        + SHOT.format("account-detail-everyday-checking")
        + ">)\n",
        "docs/using/budget.md": "# Budget\n\n![Budget](../images/screenshots/hero-light.webp)\n"
        "![Watch](../images/screenshots/watch-showcase.webp)\n",
        "docs/using/privacy.md": "# Privacy\n",
    }
    IMAGES = [
        "pages/page-sync-center-light.webp",
        "pages/page-sync-center-dark.webp",
        "pages/page-account-detail-everyday-checking-light.webp",
        "pages/page-account-detail-everyday-checking-dark.webp",
        "hero-light.webp",
        "hero-dark.webp",
        "watch-showcase.webp",
    ]

    def test_accepts_pages_that_show_their_screens(self) -> None:
        self.assertEqual(self.check(self.PAGES, self.FILES, self.IMAGES), [])

    def test_every_page_needs_an_entry(self) -> None:
        files = {**self.FILES, "docs/using/new.md": "# New\n"}
        errors = self.check(self.PAGES, files, self.IMAGES)
        self.assertEqual(errors, ["docs/using/new.md: add its screenshots under 'pages:' in docs/features.yml, or 'exempt: <reason>'"])

    def test_declared_images_must_exist_in_both_modes(self) -> None:
        errors = self.check(self.PAGES, self.FILES, [i for i in self.IMAGES if not i.endswith("sync-center-dark.webp")])
        self.assertEqual(len(errors), 1)
        self.assertIn("docs/images/screenshots/pages/page-sync-center-dark.webp is missing", errors[0])

    def test_the_page_must_show_each_image_with_alt_text(self) -> None:
        files = {**self.FILES, "docs/using/sync.md": "# Sync\n\n![](" + SHOT.format("sync-center") + ")\n"}
        errors = self.check(self.PAGES, files, self.IMAGES)
        self.assertEqual(
            errors,
            [
                "docs/features.yml:4 using/sync.md: docs/using/sync.md shows pages/page-sync-center-light.webp without alt text",
                "docs/features.yml:4 using/sync.md: docs/using/sync.md doesn't show "
                "docs/images/screenshots/pages/page-account-detail-everyday-checking-light.webp",
            ],
        )

    def test_rejects_unknown_screens_images_and_bad_entries(self) -> None:
        pages = """\
          using/sync.md:
            screens: nowhere
          using/budget.md:
            images: missing-{mode}, plain
          using/privacy.md:
            exempt:
          using/gone.md:
            exempt: Removed.
          using/empty.md:
            note: x
        """
        files = {**self.FILES, "docs/using/empty.md": "# Empty\n"}
        errors = self.check(pages, files, self.IMAGES)
        self.assertIn(
            f"docs/features.yml:4 using/sync.md: the screenshot script can't open screen 'nowhere'; see {CHECK.SCRIPT_SOURCE}",
            errors,
        )
        self.assertIn(f"docs/features.yml:6 using/budget.md: image 'missing-{{mode}}' isn't in {CHECK.SITE_IMAGES}", errors)
        self.assertIn(
            "docs/features.yml:6 using/budget.md: image 'plain' needs light and dark versions ('{mode}' in its name)", errors
        )
        self.assertIn("docs/features.yml:8 using/privacy.md: 'exempt' needs a reason", errors)
        self.assertIn("docs/features.yml:10 using/gone.md: not a page under docs/using", errors)
        self.assertIn("docs/features.yml:13: unknown key 'note' (use exempt, images or screens)", errors)
        self.assertIn("docs/features.yml:12 using/empty.md: declare 'screens' or 'images', or 'exempt: <reason>'", errors)

    def test_specs_name_their_captures(self) -> None:
        self.assertEqual(CHECK.capture_id("account-detail:Car loan@end"), "account-detail-car-loan-end")
        self.assertEqual(CHECK.capture_id("sync-center"), "sync-center")
        pages = self.PAGES.replace("sync-center, account", "sync-center@top, account")
        errors = self.check(pages, self.FILES, self.IMAGES)
        self.assertIn("docs/features.yml:4 using/sync.md: 'sync-center@top' can only scroll to '@end'", errors)

    def test_routes_and_script_names_are_screens(self) -> None:
        errors: list[str] = []
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            write_tree(root, {CHECK.SCRIPT_SOURCE: SCRIPT, CHECK.ROUTE_SOURCE: ROUTES})
            screens = CHECK.scripted_screens(root, errors)
            self.assertEqual(CHECK.scripted_screens(root / "missing", errors), set())
        self.assertEqual(screens, {"budget", "account-detail", "rules", "sync-center"})
        self.assertEqual(len(errors), 1)


if __name__ == "__main__":
    unittest.main()
