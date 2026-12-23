#!/usr/bin/env python3
"""List the app's user-facing surfaces by reading source text, without building anything.

Each surface has a stable id `kind:NAME`, its source file:line and, where the source names
one, the English label people see. docs/features.yml maps every id to its docs page.
"""

from __future__ import annotations

import argparse
import html
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
UI = "mobile/composeApp/src/commonMain/kotlin/app/tandemforactual/ui"
DATA = "mobile/data/src/commonMain/kotlin/app/tandemforactual/data"
COMPOSE_STRINGS = "mobile/composeApp/src/commonMain/composeResources/values"
ANDROID = "mobile/androidApp/src/main"
WEAR = "mobile/wearApp/src/main"
IOS = "mobile/iosApp"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
SKIPPED_DIRECTORIES = {"build", ".gradle", "generated", "Tests"}

SETTINGS_SOURCES = (
    f"{UI}/feature/settings",
    f"{UI}/feature/export",
    f"{UI}/core/ui/BackgroundSyncToggle.kt",
    f"{UI}/feature/budget/BudgetPreferenceScreen.kt",
    f"{UI}/feature/budget/WhatCountsSections.kt",
)
SETTING_CONTROLS = ("ToggleRow", "CheckBoxRow", "ChoiceRow", "ChoiceSettingRow")
MENU_CONTROLS = ("HeaderMenuAction", "HeaderMenuChoice")

# kind, file, enum, where its label comes from: "args" (a Res.string argument) or "mapping" (Enum.X -> Res.string.y)
LABELLED_ENUMS = (
    ("home-section", f"{UI}/core/state/Experience.kt", "HomeModule", "args"),
    ("report-kind", f"{UI}/core/state/ReportSelection.kt", "ReportKind", "args"),
    ("report-insight", f"{UI}/core/state/ReportSelection.kt", "ReportInsight", "args"),
    ("checkup-check", f"{DATA}/actual/ActualDataHealth.kt", "HealthIssueKind", "mapping"),
    ("goal-template", f"{UI}/feature/budget/GoalTemplateDraft.kt", "GoalTemplateKind", "args"),
    ("rule-action", f"{UI}/feature/rules/RuleDrafts.kt", "RuleActionKind", "args"),
    ("layout", f"{UI}/core/state/Workspace.kt", "WorkspaceLayout", "args"),
    ("theme", f"{UI}/design/theme/TandemTheme.kt", "ThemeMode", "mapping"),
)

TASKER_ACTIONS = (
    "com.twofortyfouram.locale.intent.action.EDIT_SETTING",
    "com.twofortyfouram.locale.intent.action.EDIT_CONDITION",
    "net.dinglisch.android.tasker.ACTION_EDIT_EVENT",
)


@dataclass
class Surface:
    kind: str
    name: str
    source: str
    label: str | None
    platform: str
    other_sources: list[str] = field(default_factory=list)

    @property
    def id(self) -> str:
        return f"{self.kind}:{self.name}"

    def as_json(self) -> dict:
        data = {"id": self.id, "kind": self.kind, "source": self.source, "label": self.label, "platform": self.platform}
        if self.other_sources:
            data["other_sources"] = self.other_sources
        return data


def line_of(text: str, index: int) -> int:
    return text.count("\n", 0, max(index, 0)) + 1


def strip_comments(text: str) -> str:
    """Blanks Kotlin and Swift comments, keeping offsets and string literals."""
    out = list(text)
    i, n = 0, len(text)
    while i < n:
        if text.startswith('"""', i):
            end = text.find('"""', i + 3)
            i = n if end < 0 else end + 3
        elif text[i] == '"':
            i += 1
            while i < n and text[i] != '"' and text[i] != "\n":
                i += 2 if text[i] == "\\" else 1
            i += 1
        elif text[i] == "'" and re.match(r"'(?:\\.|[^'\\])'", text[i : i + 4]):
            i += 4 if text[i + 1] == "\\" else 3
        elif text.startswith("//", i):
            end = text.find("\n", i)
            end = n if end < 0 else end
            out[i:end] = " " * (end - i)
            i = end
        elif text.startswith("/*", i):
            end = text.find("*/", i + 2)
            end = n if end < 0 else end + 2
            out[i:end] = [c if c == "\n" else " " for c in text[i:end]]
            i = end
        else:
            i += 1
    return "".join(out)


def call_arguments(text: str, open_paren: int) -> list[tuple[str | None, str]]:
    """Splits the arguments of the call whose `(` is at [open_paren] into (name, expression) pairs."""
    args, depth, start, i = [], 0, open_paren + 1, open_paren
    while i < len(text):
        c = text[i]
        if c == '"':
            i += 1
            while i < len(text) and text[i] != '"':
                i += 2 if text[i] == "\\" else 1
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                args.append(text[start:i])
                break
        elif c == "," and depth == 1:
            args.append(text[start:i])
            start = i + 1
        i += 1
    result = []
    for arg in args:
        named = re.match(r"\s*(\w+)\s*=(?!=)\s*(.*)$", arg, re.S)
        result.append((named.group(1), named.group(2).strip()) if named else (None, arg.strip()))
    return [arg for arg in result if arg[1]]


def argument(args: list[tuple[str | None, str]], name: str, position: int) -> str | None:
    for arg_name, expr in args:
        if arg_name == name:
            return expr
    positional = [expr for arg_name, expr in args if arg_name is None]
    return positional[position] if position < len(positional) else None


def enum_entries(text: str, enum: str) -> list[tuple[str, str, int]]:
    """Returns (ENTRY, constructor arguments, offset) for each entry of `enum class [enum]`."""
    match = re.search(r"enum class " + enum + r"\b[^{]*\{", text)
    if not match:
        return []
    body_start, depth, i = match.end(), 1, match.end()
    entries, start = [], body_start
    while i < len(text) and depth:
        c = text[i]
        if c == '"':
            i += 1
            while i < len(text) and text[i] != '"':
                i += 2 if text[i] == "\\" else 1
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        if depth == 1 and c in ",;" or depth == 0:
            part = text[start:i]
            entry = re.match(r"\s*(?:@\w+(?:\([^)]*\))?\s*)*([A-Z][A-Z0-9_]*)\s*(\(.*\))?\s*(?:\{.*\})?\s*$", part, re.S)
            if entry:
                entries.append((entry.group(1), entry.group(2) or "", start + entry.start(1)))
            if c == ";" or depth == 0:
                break
            start = i + 1
        i += 1
    return entries


class Extractor:
    def __init__(self, root: Path) -> None:
        self.root = root
        self.problems: list[str] = []
        self.surfaces: dict[str, Surface] = {}
        self.texts: dict[str, str] = {}
        self.compose_strings = self.load_strings(f"{COMPOSE_STRINGS}/strings.xml")
        self.android_strings = self.load_value_strings(f"{ANDROID}/res/values")
        self.wear_strings = self.load_value_strings(f"{WEAR}/res/values")

    # Files and strings

    def path(self, rel: str) -> Path:
        return self.root / rel

    def read(self, rel: str) -> str:
        if rel not in self.texts:
            try:
                raw = self.path(rel).read_text(encoding="utf-8")
            except OSError:
                self.problems.append(f"{rel}: missing")
                raw = ""
            self.texts[rel] = strip_comments(raw) if rel.endswith((".kt", ".swift")) else raw
        return self.texts[rel]

    def files(self, base: str, suffix: str) -> list[str]:
        start = self.path(base)
        if start.is_file():
            return [base]
        found = []
        for directory, names, filenames in os.walk(start):
            names[:] = sorted(n for n in names if n not in SKIPPED_DIRECTORIES and not re.search(r"[Tt]est", n))
            for filename in sorted(filenames):
                if filename.endswith(suffix):
                    found.append(Path(directory, filename).relative_to(self.root).as_posix())
        return found

    def load_strings(self, rel: str) -> dict[str, str]:
        strings: dict[str, str] = {}
        if not self.path(rel).exists():
            self.problems.append(f"{rel}: missing")
            return strings
        for element in ET.parse(self.path(rel)).getroot():
            name = element.get("name")
            if element.tag == "plurals" and name:
                items = {item.get("quantity"): "".join(item.itertext()) for item in element}
                text = items.get("other") or next(iter(items.values()), "")
            elif element.tag == "string" and name:
                text = "".join(element.itertext())
            else:
                continue
            text = html.unescape(text).replace("\\'", "'").replace('\\"', '"').replace("\\n", " ")
            text = re.sub(r"%(?:\d+\$)?[sd]", "", text)
            strings[name] = " ".join(text.split())
        return strings

    def load_value_strings(self, rel: str) -> dict[str, str]:
        strings: dict[str, str] = {}
        directory = self.path(rel)
        if not directory.is_dir():
            self.problems.append(f"{rel}: missing")
            return strings
        for file in sorted(directory.glob("*.xml")):
            strings.update(self.load_strings(file.relative_to(self.root).as_posix()))
        return strings

    def compose(self, key: str | None, where: str) -> str | None:
        if key is None:
            return None
        value = self.compose_strings.get(key)
        if value is None:
            self.problems.append(f"{where}: no English text for Res.string.{key}")
        return value

    def android_label(self, value: str | None, table: dict[str, str], where: str) -> str | None:
        if value and value.startswith("@string/"):
            key = value[len("@string/") :]
            if key not in table:
                self.problems.append(f"{where}: no English text for {value}")
            return table.get(key)
        return value

    def add(self, kind: str, name: str, rel: str, line: int, label: str | None, platform: str = "all") -> None:
        surface_id = f"{kind}:{name}"
        source = f"{rel}:{line}"
        existing = self.surfaces.get(surface_id)
        if existing:
            existing.other_sources.append(source)
            existing.label = existing.label or label
            return
        self.surfaces[surface_id] = Surface(kind, name, source, label, platform)

    def first_resource(self, expr: str | None) -> str | None:
        if expr is None:
            return None
        match = re.search(r"Res\.(?:string|plurals)\.(\w+)", expr)
        return match.group(1) if match else None

    # App screens and settings

    def routes(self) -> None:
        rel = f"{UI}/core/state/AppRoute.kt"
        text = self.read(rel)
        entries = enum_entries(text, "AppRoute")
        if not entries:
            self.problems.append(f"{rel}: enum AppRoute not found")
        for entry, args, offset in entries:
            key = self.first_resource(args)
            self.add("route", entry, rel, line_of(text, offset), self.compose(key, rel))

    def settings_index(self) -> None:
        base = f"{UI}/feature/settings"
        found = False
        for rel in self.files(base, ".kt"):
            text = self.read(rel)
            for match in re.finditer(r"\bSettingsEntry\(", text):
                if text[max(0, match.start() - 6) : match.start()].endswith("class "):
                    continue
                title = self.first_resource(argument(call_arguments(text, match.end() - 1), "title", 0))
                if title:
                    found = True
                    self.add("settings-entry", title, rel, line_of(text, match.start()), self.compose(title, rel))
        if not found:
            self.problems.append(f"{base}: no SettingsEntry found")

    def settings_rows(self) -> None:
        pattern = re.compile(r"(?<![\w.])(" + "|".join(SETTING_CONTROLS) + r")\(")
        for base in SETTINGS_SOURCES:
            for rel in self.files(base, ".kt"):
                text = self.read(rel)
                for match in pattern.finditer(text):
                    if re.search(r"\bfun\s+$", text[max(0, match.start() - 12) : match.start()]):
                        continue
                    args = call_arguments(text, match.end() - 1)
                    if match.group(1) == "ChoiceRow" and any(name == "selected" for name, _ in args):
                        continue
                    title = argument(args, "title", 0)
                    key = re.fullmatch(r"stringResource\(\s*Res\.string\.(\w+)\s*\)", title or "")
                    if key:
                        self.add("setting", key.group(1), rel, line_of(text, match.start()), self.compose(key.group(1), rel))

    def connections(self) -> None:
        rel = f"{UI}/core/ui/ExternalConnections.kt"
        text = self.read(rel)
        for match in re.finditer(r"\bExternalConnection\(\s*Res\.string\.(\w+)", text):
            self.add("connection", match.group(1), rel, line_of(text, match.start()), self.compose(match.group(1), rel))

    def header_menus(self) -> None:
        pattern = re.compile(r"(?<![\w.])(" + "|".join(MENU_CONTROLS) + r")\(")
        for rel in self.files(UI, ".kt"):
            text = self.read(rel)
            for match in pattern.finditer(text):
                if re.search(r"\bfun\s+$", text[max(0, match.start() - 12) : match.start()]):
                    continue
                key = self.first_resource(argument(call_arguments(text, match.end() - 1), "label", 1))
                if key:
                    self.add("menu-action", key, rel, line_of(text, match.start()), self.compose(key, rel))

    def keyboard_shortcuts(self) -> None:
        for rel in self.files(f"{UI}/core/keyboard", ".kt"):
            text = self.read(rel)
            for match in re.finditer(r'\b\w+\(\s*"([\w-]+)",\s*ShortcutAction\.\w+,\s*(?:uiText\()?Res\.string\.(\w+)', text):
                self.add("keyboard-shortcut", match.group(1), rel, line_of(text, match.start()), self.compose(match.group(2), rel))

    def labelled_enums(self) -> None:
        kotlin = None
        for kind, rel, enum, how in LABELLED_ENUMS:
            text = self.read(rel)
            entries = enum_entries(text, enum)
            if not entries:
                self.problems.append(f"{rel}: enum {enum} not found")
            for entry, args, offset in entries:
                key = self.first_resource(args) if how == "args" else None
                if key is None:
                    kotlin = kotlin or {path: self.read(path) for path in self.files(UI, ".kt")}
                    key = self.mapped_resource(kotlin, enum, entry)
                if key is None:
                    self.problems.append(f"{rel}: no label for {enum}.{entry}")
                self.add(kind, entry, rel, line_of(text, offset), self.compose(key, rel))

    @staticmethod
    def mapped_resource(kotlin: dict[str, str], enum: str, entry: str) -> str | None:
        pattern = re.compile(r"\b" + enum + r"\." + entry + r"\s*->\s*Res\.(?:string|plurals)\.(\w+)")
        for path in sorted(kotlin):
            match = pattern.search(kotlin[path])
            if match:
                return match.group(1)
        return None

    # Notifications and links

    def notifications(self) -> None:
        rel = f"{DATA}/store/NotificationPolicy.kt"
        text = self.read(rel)
        entries = enum_entries(text, "AlertKind")
        if not entries:
            self.problems.append(f"{rel}: enum AlertKind not found")
        for entry, _, offset in entries:
            self.add("notification", entry, rel, line_of(text, offset), None)
        for rel in self.files(ANDROID, ".kt"):
            text = self.read(rel)
            for match in re.finditer(r"R\.string\.notification_channel_(\w+)\b", text):
                name = match.group(1)
                if not name.endswith("_description"):
                    label = self.android_strings.get("notification_channel_" + name)
                    self.add("notification-channel", name, rel, line_of(text, match.start()), label, "android")
        for rel in self.files(IOS, ".swift"):
            text = self.read(rel)
            for match in re.finditer(r'identifier:\s*"(tandem-[\w-]+)",\s*title:\s*"([^"]+)"', text):
                self.add("ios-notification", match.group(1), rel, line_of(text, match.start()), match.group(2), "ios")

    def deep_links(self) -> None:
        rel = f"{UI}/app/QuickActionEvents.kt"
        text = self.read(rel)
        entries = enum_entries(text, "QuickAction")
        if not entries:
            self.problems.append(f"{rel}: enum QuickAction not found")
        for _, args, offset in entries:
            slug = re.search(r'"([\w-]+)"', args)
            if slug:
                self.add("deep-link", slug.group(1), rel, line_of(text, offset), f"app.tandemforactual://open/{slug.group(1)}")

    # Android

    def manifest(self, rel: str, strings: dict[str, str], platform: str) -> None:
        text = self.read(rel)
        if not text:
            return
        application = ET.fromstring(text).find("application")
        for component in application if application is not None else []:
            full_name = component.get(ANDROID_NS + "name", "")
            name = full_name.split(".")[-1]
            line = line_of(text, text.find(f'"{full_name}"'))
            label = self.android_label(component.get(ANDROID_NS + "label"), strings, rel)
            filters = component.findall("intent-filter")
            actions = {a.get(ANDROID_NS + "name") for f in filters for a in f.findall("action")}
            metadata = {m.get(ANDROID_NS + "name") for m in component.findall("meta-data")}
            if "android.appwidget.provider" in metadata:
                self.add("android-widget", name, rel, line, label, platform)
            if "android.service.quicksettings.action.QS_TILE" in actions:
                self.add("qs-tile", name, rel, line, label, platform)
            if "androidx.wear.tiles.action.BIND_TILE_PROVIDER" in actions:
                self.add("wear-tile", name, rel, line, label, platform)
            if "android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST" in actions:
                self.add("wear-complication", name, rel, line, label, platform)
            if actions & set(TASKER_ACTIONS):
                self.add("tasker-plugin", name, rel, line, label, platform)
            for intent_filter in filters:
                filter_actions = {a.get(ANDROID_NS + "name") for a in intent_filter.findall("action")}
                data = intent_filter.findall("data")
                mime_types = [d.get(ANDROID_NS + "mimeType") for d in data if d.get(ANDROID_NS + "mimeType")]
                if "android.intent.action.VIEW" in filter_actions:
                    for d in data:
                        scheme, host = d.get(ANDROID_NS + "scheme"), d.get(ANDROID_NS + "host")
                        if scheme and host:
                            link = f"{scheme}://{host}{d.get(ANDROID_NS + 'pathPrefix') or ''}"
                            self.add("url-scheme", link, rel, line_of(text, text.find(f'"{host}"')), link, platform)
                if mime_types and filter_actions & {"android.intent.action.VIEW", "android.intent.action.SEND"}:
                    verb = "android-open-with" if "android.intent.action.VIEW" in filter_actions else "android-share"
                    filter_label = self.android_label(intent_filter.get(ANDROID_NS + "label"), strings, rel)
                    self.add("share-target", verb, rel, line, filter_label, platform)

    def android_shortcuts(self) -> None:
        rel = f"{ANDROID}/res/xml/shortcuts.xml"
        text = self.read(rel)
        if not text:
            return
        root = ET.fromstring(text)
        for capability in root.findall("capability"):
            name = capability.get(ANDROID_NS + "name")
            self.add("app-action", name, rel, line_of(text, text.find(f'"{name}"')), None, "android")
        for shortcut in root.findall("shortcut"):
            name = shortcut.get(ANDROID_NS + "shortcutId")
            label = self.android_label(shortcut.get(ANDROID_NS + "shortcutShortLabel"), self.android_strings, rel)
            self.add("android-shortcut", name, rel, line_of(text, text.find(f'"{name}"')), label, "android")

    def app_functions(self) -> None:
        rel = f"{ANDROID}/kotlin/app/tandemforactual/android/assistant/AssistantFunctions.kt"
        text = self.read(rel)
        found = False
        for match in re.finditer(r"@AppFunction\w*\b[^\n]*\n(?:\s*@[^\n]*\n)*\s*(?:override\s+)?suspend fun (\w+)", text):
            found = True
            self.add("app-function", match.group(1), rel, line_of(text, match.start(1)), None, "android")
        if text and not found:
            self.problems.append(f"{rel}: no @AppFunction functions found")

    def wear_screens(self) -> None:
        rel = f"{WEAR}/kotlin/app/tandemforactual/wear/ui/TandemWearApp.kt"
        text = self.read(rel)
        for match in re.finditer(r"\bcomposable\(Routes\.(\w+)\)", text):
            self.add("wear-screen", match.group(1), rel, line_of(text, match.start()), None, "wearos")

    # Apple

    def ios(self) -> None:
        titles: dict[str, str] = {}
        shortcuts: list[tuple[str, str, int]] = []
        for rel in self.files(IOS, ".swift"):
            text = self.read(rel)
            for match in re.finditer(r"\bstruct (\w+)\s*:\s*[^{]*\bAppIntent\b[^{]*\{", text):
                title = re.search(r'static (?:let|var) title: LocalizedStringResource = "([^"]+)"', text[match.end() : match.end() + 600])
                if title:
                    titles[match.group(1)] = title.group(1)
                self.add("ios-intent", match.group(1), rel, line_of(text, match.start()), title.group(1) if title else None, "ios")
            for match in re.finditer(r"\bAppShortcut\(\s*intent:\s*(\w+)\(", text):
                shortcuts.append((match.group(1), rel, line_of(text, match.start())))
            for match in re.finditer(r"\bstruct (\w+)\s*:\s*(Widget|ControlWidget)\s*\{", text):
                body = text[match.end() : match.end() + 1500]
                name = re.search(r'\.(?:configurationDisplayName|displayName)\("([^"]+)"\)', body)
                label = name.group(1) if name else None
                if "/Watch/" in rel:
                    self.add("watch-complication", match.group(1), rel, line_of(text, match.start()), label, "watchos")
                elif match.group(2) == "ControlWidget":
                    self.add("ios-control", match.group(1), rel, line_of(text, match.start()), label, "ios")
                else:
                    self.add("ios-widget", match.group(1), rel, line_of(text, match.start()), label, "ios")
            if "/Watch/App/" in rel:
                for match in re.finditer(r"^struct (\w+)\s*:\s*View\b", text, re.M):
                    self.add("watch-screen", match.group(1), rel, line_of(text, match.start()), None, "watchos")
        for intent, rel, line in shortcuts:
            self.add("ios-app-shortcut", intent, rel, line, titles.get(intent), "ios")

        rel = f"{IOS}/Info.plist"
        text = self.read(rel)
        for match in re.finditer(
            r"<key>UIApplicationShortcutItemType</key>\s*<string>([^<]+)</string>\s*"
            r"<key>UIApplicationShortcutItemTitle</key>\s*<string>([^<]+)</string>",
            text,
        ):
            self.add("ios-quick-action", match.group(1), rel, line_of(text, match.start()), match.group(2), "ios")
        for match in re.finditer(r"<key>CFBundleURLSchemes</key>\s*<array>\s*<string>([^<]+)</string>", text):
            self.add("url-scheme", match.group(1), rel, line_of(text, match.start()), f"{match.group(1)}://", "ios")
        documents = text.find("<key>CFBundleDocumentTypes</key>")
        if documents >= 0:
            self.add("share-target", "ios-open-in", rel, line_of(text, documents), None, "ios")
        rel = f"{IOS}/ShareExtension/Info.plist"
        if self.path(rel).exists():
            text = self.read(rel)
            self.add("share-target", "ios-share-extension", rel, line_of(text, text.find("NSExtension")), None, "ios")

    def run(self) -> list[Surface]:
        self.routes()
        self.settings_index()
        self.settings_rows()
        self.connections()
        self.header_menus()
        self.keyboard_shortcuts()
        self.labelled_enums()
        self.notifications()
        self.deep_links()
        self.manifest(f"{ANDROID}/AndroidManifest.xml", self.android_strings, "android")
        self.manifest(f"{WEAR}/AndroidManifest.xml", self.wear_strings, "wearos")
        self.android_shortcuts()
        self.app_functions()
        self.wear_screens()
        self.ios()
        return sorted(self.surfaces.values(), key=lambda surface: surface.id)


def extract(root: Path = ROOT) -> tuple[list[Surface], list[str]]:
    extractor = Extractor(root)
    surfaces = extractor.run()
    return surfaces, extractor.problems


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT)
    parser.add_argument("--json", action="store_true", help="print JSON instead of one line per surface")
    options = parser.parse_args()
    surfaces, problems = extract(options.root)
    if options.json:
        json.dump({"surfaces": [s.as_json() for s in surfaces], "problems": problems}, sys.stdout, indent=1, ensure_ascii=False)
        print()
    else:
        for surface in surfaces:
            print(f"{surface.id}\t{surface.label or ''}\t{surface.source}")
    for problem in problems:
        print(f"problem: {problem}", file=sys.stderr)
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
