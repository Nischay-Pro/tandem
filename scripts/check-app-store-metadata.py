#!/usr/bin/env python3
"""Check the App Store listing in fastlane/metadata/ios against App Store Connect's limits and rules.

Usage: check-app-store-metadata.py [metadata directory]
"""

from __future__ import annotations

import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
LIMITS = {
    "name.txt": 30,
    "subtitle.txt": 30,
    "description.txt": 4000,
    "keywords.txt": 100,
    "promotional_text.txt": 170,
    "support_url.txt": 255,
    "marketing_url.txt": 255,
    "privacy_url.txt": 255,
}
OPTIONAL_LIMITS = {"release_notes.txt": 4000}
NO_APPLE = ("name.txt", "subtitle.txt", "keywords.txt", "promotional_text.txt", "description.txt")
OTHER_PLATFORMS = re.compile(
    r"\b(android|google|wear ?os|samsung|play store|tasker|huawei)\b", re.IGNORECASE
)
PRICE = re.compile(r"[$€£¥₹]\s?\d|\b(free|discount|sale)\b", re.IGNORECASE)
CATEGORIES = {
    "BOOKS", "BUSINESS", "DEVELOPER_TOOLS", "EDUCATION", "ENTERTAINMENT", "FINANCE", "FOOD_AND_DRINK",
    "GAMES", "GRAPHICS_AND_DESIGN", "HEALTH_AND_FITNESS", "LIFESTYLE", "MAGAZINES_AND_NEWSPAPERS",
    "MEDICAL", "MUSIC", "NAVIGATION", "NEWS", "PHOTO_AND_VIDEO", "PRODUCTIVITY", "REFERENCE",
    "SHOPPING", "SOCIAL_NETWORKING", "SPORTS", "STICKERS", "TRAVEL", "UTILITIES", "WEATHER",
}
REVIEW_NOTES_LIMIT = 4000
SECRET_FILES = ("demo_user.txt", "demo_password.txt", "phone_number.txt", "email_address.txt")


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8").rstrip("\n")


def words(text: str) -> set[str]:
    return {word for word in re.split(r"[^a-z0-9]+", text.lower()) if word}


def check(metadata: Path) -> list[str]:
    problems = []
    locales = sorted(path for path in metadata.iterdir() if path.is_dir() and path.name != "review_information")
    if not locales:
        problems.append(f"{metadata} has no locale folders.")
    for locale in locales:
        values = {}
        for name, limit in {**LIMITS, **OPTIONAL_LIMITS}.items():
            path = locale / name
            if not path.exists():
                if name in LIMITS:
                    problems.append(f"{path} is missing.")
                continue
            value = values[name] = read(path)
            if not value.strip():
                problems.append(f"{path} is empty.")
            if len(value) > limit:
                problems.append(f"{path} has {len(value)} characters; App Store Connect allows {limit}.")
            if "\n" in value and name not in ("description.txt", "release_notes.txt"):
                problems.append(f"{path} must be one line.")
            if name.endswith("_url.txt") and not value.startswith("https://"):
                problems.append(f"{path} must be an https:// URL.")
        for name in NO_APPLE:
            if re.search("apple", values.get(name, ""), re.IGNORECASE):
                problems.append(f'{locale / name} contains "apple", which App Store Connect rejects in listing text.')
        for name in ("name.txt", "subtitle.txt", "keywords.txt", "promotional_text.txt", "description.txt"):
            text = values.get(name, "")
            if match := OTHER_PLATFORMS.search(text):
                problems.append(f'{locale / name} names another platform ("{match.group(0)}").')
            if match := PRICE.search(text):
                problems.append(f'{locale / name} mentions a price ("{match.group(0)}").')
        keywords = values.get("keywords.txt", "")
        if keywords:
            entries = keywords.split(",")
            if any(entry != entry.strip() or not entry for entry in entries):
                problems.append(f"{locale / 'keywords.txt'} must be comma-separated without spaces around commas.")
            lowered = [entry.strip().lower() for entry in entries]
            if len(set(lowered)) != len(lowered):
                problems.append(f"{locale / 'keywords.txt'} repeats a keyword.")
            repeated = sorted(words(keywords) & words(values.get("name.txt", "")))
            if repeated:
                problems.append(f"{locale / 'keywords.txt'} repeats words from the name: {', '.join(repeated)}.")
    for name in ("primary_category.txt", "secondary_category.txt"):
        path = metadata / name
        if not path.exists():
            problems.append(f"{path} is missing.")
        elif read(path) not in CATEGORIES:
            problems.append(f"{path} isn't an App Store category id.")
    copyright_path = metadata / "copyright.txt"
    if not copyright_path.exists() or not read(copyright_path).strip():
        problems.append(f"{copyright_path} is missing.")
    review = metadata / "review_information"
    notes = review / "notes.txt"
    if not notes.exists():
        problems.append(f"{notes} is missing.")
    elif len(read(notes)) > REVIEW_NOTES_LIMIT:
        problems.append(f"{notes} has {len(read(notes))} characters; App Store Connect allows {REVIEW_NOTES_LIMIT}.")
    for name in SECRET_FILES:
        if (review / name).exists():
            problems.append(f"{review / name} must not be committed; the upload reads it from secrets.")
    return problems


def main(argv: list[str]) -> int:
    if len(argv) > 2:
        raise SystemExit(__doc__.strip().splitlines()[-1])
    metadata = Path(argv[1]) if len(argv) == 2 else ROOT / "fastlane" / "metadata" / "ios"
    problems = check(metadata)
    if problems:
        print("The App Store listing breaks App Store Connect's rules:", *problems, sep="\n  ", file=sys.stderr)
        return 1
    print(f"The App Store listing in {metadata} fits App Store Connect's limits.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
