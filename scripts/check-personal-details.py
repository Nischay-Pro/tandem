#!/usr/bin/env python3
"""Reject personal hostnames, email addresses and phone numbers in tracked or staged text files."""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent

PUBLIC_HOSTS = {"tandem.nischay.pro"}

EMAIL_ALLOWLIST = {
    "ci@example.iam.gserviceaccount.com": "made-up service account in a store promotion test",
    "orders@lakesidebooks.co.uk": "fictional merchant in a receipt parsing test",
}

RESERVED_EMAIL_DOMAINS = re.compile(
    r"(^|\.)(example\.(com|org|net)|users\.noreply\.github\.com)$|\.(example|invalid|test|localhost)$"
)
NOREPLY_LOCAL_PART = re.compile(r"^no-?reply$")

HOSTNAME = re.compile(r"(?<![\w.-])((?:[\w-]+\.)*nischay\.pro)(?![\w-])", re.IGNORECASE)
EMAIL = re.compile(r"(?<![\w.%+-])([\w.%+-]+)@([A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,})(?![\w-])")
KOTLIN_LABEL = re.compile(r"^(this|super)$")
URL_USERINFO_PREFIX = re.compile(r"[A-Za-z][\w+.-]*://[^\s/@\"'<>]*$")
PHONE = re.compile(r"(?<![\w+/=.-])\+\d(?:[ -]?\d)*(?![\w.]|[ -]\d)")

LOCKFILE_NAMES = {"pnpm-lock.yaml", "package-lock.json", "yarn.lock", "Package.resolved", "Podfile.lock"}
LOCKFILE_SUFFIXES = (".lock", ".lockfile")
GENERATED_DIRS = {"build", "node_modules", "dist", ".gradle", ".docusaurus", "generated"}


def is_skipped(path: str) -> bool:
    parts = Path(path).parts
    name = parts[-1]
    return name in LOCKFILE_NAMES or name.endswith(LOCKFILE_SUFFIXES) or any(part in GENERATED_DIRS for part in parts)


def decode_text(data: bytes) -> str | None:
    if b"\0" in data[:8192]:
        return None
    try:
        return data.decode("utf-8")
    except UnicodeDecodeError:
        return None


def email_kind(local: str, domain: str, line: str, start: int) -> str | None:
    address = f"{local}@{domain}".lower()
    if KOTLIN_LABEL.match(local) and domain[:1].isupper():
        return None
    if URL_USERINFO_PREFIX.search(line[:start]):
        return None
    if address in EMAIL_ALLOWLIST or NOREPLY_LOCAL_PART.match(local.lower()):
        return None
    if RESERVED_EMAIL_DOMAINS.search(domain.lower()):
        return None
    return "email address"


def scan_text(text: str) -> list[tuple[int, str]]:
    findings: list[tuple[int, str]] = []
    for number, line in enumerate(text.splitlines(), start=1):
        for match in HOSTNAME.finditer(line):
            if match.group(1).lower() not in PUBLIC_HOSTS:
                findings.append((number, "personal hostname"))
        for match in EMAIL.finditer(line):
            kind = email_kind(match.group(1), match.group(2), line, match.start())
            if kind:
                findings.append((number, kind))
        for match in PHONE.finditer(line):
            if 8 <= sum(char.isdigit() for char in match.group()) <= 15:
                findings.append((number, "phone number"))
    return findings


def git(*args: str) -> bytes:
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True).stdout


def candidate_files(staged: bool) -> list[str]:
    if staged:
        output = git("diff", "--cached", "--name-only", "--diff-filter=ACMR", "-z")
    else:
        output = git("ls-files", "-z")
    return [name for name in output.decode("utf-8").split("\0") if name and not is_skipped(name)]


def read_file(path: str, staged: bool) -> bytes | None:
    if staged:
        return git("show", f":{path}")
    file = ROOT / path
    return file.read_bytes() if file.is_file() and not file.is_symlink() else None


def main(argv: list[str]) -> int:
    staged = "--staged" in argv
    failures: list[str] = []
    for path in candidate_files(staged):
        data = read_file(path, staged)
        text = decode_text(data) if data is not None else None
        if text is None:
            continue
        failures.extend(f"{path}:{line}: {kind}" for line, kind in scan_text(text))

    if failures:
        print("Personal details found. Remove them, or allowlist a false positive in scripts/check-personal-details.py:")
        print("\n".join(failures))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
