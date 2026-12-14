#!/usr/bin/env python3
"""Check, merge and narrow Gradle's dependency verification metadata.

guard    fails unless a metadata file and keyring only add to a base: the same settings, every recorded checksum, key
         and key scope kept unchanged, and every new trusted key scoped to exact groups.
merge    adds what a fresh regeneration recorded to the base files, narrowing Gradle's group regexes to the exact
         groups each key signed.
signers  lists the group and signing key of every signature file in a Gradle module cache.
verify   checks downloaded artifacts as Gradle would: against their recorded checksums, otherwise against a signature
         by a key the metadata trusts for them and doesn't ignore.
"""

from __future__ import annotations

import argparse
import base64
import copy
import hashlib
import os
import re
import subprocess
import sys
import tempfile
from dataclasses import dataclass, field
from pathlib import Path

HEADER = re.compile(
    r'<\?xml version="1\.0" encoding="UTF-8"\?>\n'
    r'<verification-metadata xmlns="https://schema\.gradle\.org/dependency-verification" '
    r'xmlns:xsi="http://www\.w3\.org/2001/XMLSchema-instance" '
    r'xsi:schemaLocation="https://schema\.gradle\.org/dependency-verification '
    r'https://schema\.gradle\.org/dependency-verification/dependency-verification-1\.[0-9]+\.xsd">'
)
FOOTER = "</verification-metadata>"
TAG = re.compile(r'<(/?)([a-z0-9-]+)((?:\s+[a-z-]+="[^"<>&]*")*)\s*(/?)>')
ATTRIBUTE = re.compile(r'([a-z-]+)="([^"<>&]*)"')
TEXT = {"verify-metadata": {"true", "false"}, "verify-signatures": {"true", "false"}, "keyring-format": {"armored", "binary"}}
CHECKSUM = ({"value"}, {"value", "origin", "reason"})
# parent: {child: (required attributes, allowed attributes)}
SCHEMA = {
    None: {"verification-metadata": (set(), set())},
    "verification-metadata": {"configuration": (set(), set()), "components": (set(), set())},
    "configuration": {
        "verify-metadata": (set(), set()),
        "verify-signatures": (set(), set()),
        "key-servers": ({"enabled"}, {"enabled"}),
        "keyring-format": (set(), set()),
        "trusted-artifacts": (set(), set()),
        "ignored-keys": (set(), set()),
        "trusted-keys": (set(), set()),
    },
    "trusted-artifacts": {"trust": (set(), {"group", "name", "version", "file", "regex"})},
    "ignored-keys": {"ignored-key": ({"id"}, {"id", "reason"})},
    "trusted-keys": {"trusted-key": ({"id"}, {"id", "group", "name", "version", "regex"})},
    "trusted-key": {"trusting": ({"group"}, {"group", "name", "version", "regex"})},
    "components": {"component": ({"group", "name", "version"}, {"group", "name", "version"})},
    "component": {"artifact": ({"name"}, {"name"})},
    "artifact": {"sha256": CHECKSUM, "sha512": CHECKSUM, "pgp": CHECKSUM, "ignored-keys": (set(), set())},
}
LITERAL = re.compile(r"[A-Za-z0-9_.+-]+")
REGEX_GROUP = re.compile(r"\^[A-Za-z0-9_-]+(\[\.\][A-Za-z0-9_-]+)+\(\$\|\(\[\.\]\.\*\)\)")
FINGERPRINT = re.compile(r"[0-9A-F]{40}")
KEY_ID = re.compile(r"[0-9A-F]{16}|[0-9A-F]{40}")
SCOPE_ORDER = ("group", "name", "version", "regex")
CHECKSUMS = ("sha256", "sha512")
KEY_BLOCK_END = "-----END PGP PUBLIC KEY BLOCK-----"


class MetadataError(Exception):
    pass


def fail(message):
    raise MetadataError(message)


@dataclass
class Node:
    tag: str
    attributes: list[tuple[str, str]] = field(default_factory=list)
    children: list[Node] = field(default_factory=list)
    text: str | None = None

    def get(self, name):
        return dict(self.attributes).get(name)

    def child(self, tag):
        return next((child for child in self.children if child.tag == tag), None)


@dataclass
class Metadata:
    header: str
    root: Node

    @property
    def configuration(self):
        return self.root.child("configuration")

    @property
    def components(self):
        return self.root.child("components")


def check_group(attributes, where):
    group = attributes.get("group")
    if group is None:
        fail(f"{where} has no group")
    if attributes.get("regex") == "true":
        if not REGEX_GROUP.fullmatch(group) or "name" in attributes or "version" in attributes:
            fail(f"{where} trusts {group!r}, which is not an anchored group prefix")
    elif not all(LITERAL.fullmatch(attributes[key]) for key in ("group", "name", "version") if key in attributes):
        fail(f"{where} is not scoped to a literal group")


def parse(raw):
    """Accepts only the exact structure Gradle writes, because Gradle reads it with a lenient parser."""
    if any(ord(char) > 127 for char in raw):
        fail("it contains non-ASCII characters")
    header = HEADER.match(raw)
    if not header or raw.rstrip("\n")[-len(FOOTER):] != FOOTER:
        fail("the root element is not the one Gradle writes")
    body = raw[header.end():raw.rstrip("\n").rindex(FOOTER)]
    if re.search(r"&|xmlns|<!|<\?", body):
        fail("it contains an entity, namespace, comment, DOCTYPE or processing instruction")
    root = Node("verification-metadata")
    stack = [root]
    position = 0
    for match in TAG.finditer(body):
        text = body[position:match.start()]
        position = match.end()
        closing, name, attribute_text, empty = match.groups()
        parent = stack[-1]
        if closing:
            if attribute_text or empty or name != parent.tag:
                fail(f"unexpected closing tag {name}")
            if name in TEXT:
                if text not in TEXT[name]:
                    fail(f"{name} must be exactly one of {sorted(TEXT[name])}")
                parent.text = text
            elif text.strip():
                fail(f"text inside {name}")
            if name == "trusted-key":
                if not parent.children:
                    fail(f"trusted key {parent.get('id')} has an empty trusting list")
                if len(parent.attributes) != 1:
                    fail(f"trusted key {parent.get('id')} has trusting entries and its own scope")
                for entry in parent.children:
                    check_group(dict(entry.attributes), f"trusted key {parent.get('id')}")
            stack.pop()
            continue
        if text.strip() or parent.tag in TEXT:
            fail(f"text or an element inside {parent.tag}")
        if name not in SCHEMA.get(parent.tag, {}):
            fail(f"{name} is not allowed inside {parent.tag}")
        required, allowed = SCHEMA[parent.tag][name]
        pairs = ATTRIBUTE.findall(attribute_text)
        attributes = dict(pairs)
        if len(attributes) != len(pairs) or not required <= set(attributes) <= allowed:
            fail(f"{name} has unexpected attributes {sorted(attributes)}")
        if "regex" in attributes and attributes["regex"] != "true":
            fail(f"{name} has regex={attributes['regex']!r}")
        if name == "key-servers" and attributes["enabled"] not in ("true", "false"):
            fail("key-servers enabled must be true or false")
        if name == "ignored-key" and not KEY_ID.fullmatch(attributes["id"].upper()):
            fail(f"ignored key {attributes['id']!r} is not a key id")
        if name == "trusted-key":
            if not FINGERPRINT.fullmatch(attributes["id"].upper()):
                fail(f"trusted key {attributes['id']!r} is not a full fingerprint")
            if empty:
                check_group(attributes, f"trusted key {attributes['id']}")
        node = Node(name, pairs)
        parent.children.append(node)
        if not empty:
            stack.append(node)
        elif name in TEXT:
            fail(f"{name} must have a value")
    if body[position:].strip() or stack != [root]:
        fail("the document is not well formed")
    if [child.tag for child in root.children] != ["configuration", "components"]:
        fail("it needs exactly one configuration followed by components")
    check_unique(root)
    return Metadata(header.group(0), root)


def check_unique(root):
    """Gradle merges repeated entries, so a duplicate could add a checksum or a key scope the guards never compare."""

    def once(values, what):
        seen = set()
        for value in values:
            if value in seen:
                fail(f"{what} {value} appears more than once")
            seen.add(value)

    configuration, components = root.children
    once((block.tag for block in configuration.children), "configuration block")
    for block in configuration.children:
        if block.tag == "trusted-keys":
            once((key.get("id").upper() for key in block.children), "trusted key")
    once((":".join(component_key(node)) for node in components.children), "component")
    for node in components.children:
        once((artifact.get("name") for artifact in node.children), f"in {':'.join(component_key(node))} artifact")


def render_node(node, depth, lines):
    indent = "   " * depth
    attributes = "".join(f' {name}="{value}"' for name, value in node.attributes)
    if node.text is not None:
        lines.append(f"{indent}<{node.tag}{attributes}>{node.text}</{node.tag}>")
    elif not node.children:
        lines.append(f"{indent}<{node.tag}{attributes}/>")
    else:
        lines.append(f"{indent}<{node.tag}{attributes}>")
        for child in node.children:
            render_node(child, depth + 1, lines)
        lines.append(f"{indent}</{node.tag}>")


def render(metadata):
    lines = [metadata.header]
    for child in metadata.root.children:
        render_node(child, 1, lines)
    lines.append(FOOTER)
    return "\n".join(lines) + "\n"


def settings(raw):
    block = re.search(r"<configuration>.*?</configuration>", raw, re.S).group(0)
    return re.sub(r"[ \t]*<(trusted-keys|ignored-keys)>.*?</\1>\n?", "", block, flags=re.S)


def scope(attributes):
    return tuple((name, value) for name, value in attributes if name != "id")


def scope_key(item):
    values = dict(item)
    return ("regex" in values, *(values.get(name, "") for name in SCOPE_ORDER[:3]))


def key_scopes(key):
    return [scope(entry.attributes) for entry in key.children] or [scope(key.attributes)]


def trusted_keys(metadata):
    keys = {}
    block = metadata.configuration.child("trusted-keys")
    for key in block.children if block else []:
        keys.setdefault(key.get("id").upper(), []).extend(key_scopes(key))
    return keys


def ignored_keys(node):
    block = node.child("ignored-keys") if node else None
    return [tuple(entry.attributes) for entry in block.children] if block else []


def component_key(node):
    return tuple(node.get(name) for name in ("group", "name", "version"))


def entry_key(node):
    return node.tag, node.get("value") or node.get("id")


def checksum_conflict(old, new):
    """A different checksum for an artifact already recorded means the published file changed."""
    for tag in CHECKSUMS:
        before = {node.get("value") for node in old.children if node.tag == tag}
        after = {node.get("value") for node in new.children if node.tag == tag}
        if before and after and before != after:
            return tag
    return None


def covers(existing, candidate):
    have = dict(existing)
    want = dict(candidate)
    if "regex" in want:
        return existing == candidate
    if have.get("regex") == "true":
        return "name" not in have and "version" not in have and re.fullmatch(have["group"], want["group"]) is not None
    return all(want.get(name) == have[name] for name in ("group", "name", "version") if name in have)


def check_additions(new, base):
    """Everything the base records stays exactly as it is; new trusted-key scopes name exact groups."""
    new_keys = trusted_keys(new)
    for key, scopes in trusted_keys(base).items():
        missing = [dict(item) for item in scopes if item not in new_keys.get(key, [])]
        if missing:
            fail(f"trusted key {key} no longer trusts {missing}")
    base_keys = trusted_keys(base)
    for key, scopes in new_keys.items():
        for item in scopes:
            if item not in base_keys.get(key, []) and dict(item).get("regex") == "true":
                fail(f"trusted key {key} gains the pattern {dict(item)['group']!r}; list the exact groups instead")
    kept = set(ignored_keys(new.configuration))
    for entry in ignored_keys(base.configuration):
        if entry not in kept:
            fail(f"ignored key {dict(entry)['id']} was removed or changed")
    components = {component_key(node): node for node in new.components.children}
    for old in base.components.children:
        where = ":".join(component_key(old))
        current = components.get(component_key(old))
        if current is None:
            fail(f"component {where} was removed")
        artifacts = {node.get("name"): node for node in current.children}
        for artifact in old.children:
            now = artifacts.get(artifact.get("name"))
            if now is None:
                fail(f"artifact {artifact.get('name')} of {where} was removed")
            tag = checksum_conflict(artifact, now)
            if tag:
                fail(f"the {tag} checksum of {artifact.get('name')} changed")
            entries = {entry_key(node) for node in now.children}
            for node in artifact.children:
                if entry_key(node) not in entries:
                    fail(f"{node.tag} of {artifact.get('name')} was removed or changed")
            old_ignored = set(ignored_keys(artifact))
            if not old_ignored <= set(ignored_keys(now)):
                fail(f"ignored keys of {artifact.get('name')} were removed or changed")


def key_blocks(text):
    blocks = []
    for chunk in text.split(KEY_BLOCK_END)[:-1]:
        chunk = chunk.strip("\n") + "\n" + KEY_BLOCK_END
        match = re.search(r"^pub\s+([0-9A-Fa-f]{16})\s*$", chunk, re.M)
        if not match or "-----BEGIN PGP PUBLIC KEY BLOCK-----" not in chunk:
            fail("the keyring has a block without a pub line or an armored key")
        blocks.append((match.group(1).upper(), chunk))
    if text.strip() and not text.rstrip().endswith(KEY_BLOCK_END):
        fail("the keyring has text after its last key")
    return blocks


def render_keyring(blocks):
    return "\n\n".join(chunk for _, chunk in blocks) + "\n"


def check_keyring(new_text, base_text):
    kept = {chunk for _, chunk in key_blocks(new_text)}
    for key, chunk in key_blocks(base_text):
        if chunk not in kept:
            fail(f"key {key} was removed from or changed in the keyring")


def guard(new_raw, base_raw, main_raw=None, new_keyring=None, base_keyring=None):
    new = parse(new_raw)
    base = parse(base_raw)
    for label, raw in (("the base", base_raw), ("main", main_raw)):
        if raw is not None and settings(new_raw) != settings(raw):
            fail(f"the verification settings differ from {label}'s")
    check_additions(new, base)
    if new_keyring is not None and base_keyring is not None:
        check_keyring(new_keyring, base_keyring)


def armored_packets(chunk):
    body = []
    for line in chunk.split("-----BEGIN PGP", 1)[1].splitlines()[1:]:
        if line.startswith("-----END"):
            break
        if line.strip() and ":" not in line and not line.startswith("="):
            body.append(line.strip())
    return packets(base64.b64decode("".join(body)))


def packets(data):
    position = 0
    while position < len(data):
        first = data[position]
        if not first & 0x80:
            fail("not an OpenPGP packet")
        if first & 0x40:
            tag = first & 0x3F
            octet = data[position + 1]
            if octet < 192:
                length, position = octet, position + 2
            elif octet < 224:
                length, position = ((octet - 192) << 8) + data[position + 2] + 192, position + 3
            elif octet == 255:
                length, position = int.from_bytes(data[position + 2:position + 6], "big"), position + 6
            else:
                fail("partial packet lengths are not supported")
        else:
            tag = (first >> 2) & 0x0F
            size = {0: 1, 1: 2, 2: 4}.get(first & 0x03)
            if size is None:
                fail("indeterminate packet lengths are not supported")
            length = int.from_bytes(data[position + 1:position + 1 + size], "big")
            position += 1 + size
        yield tag, data[position:position + length]
        position += length


def subpackets(data):
    position = 0
    while position < len(data):
        octet = data[position]
        if octet < 192:
            length, position = octet, position + 1
        elif octet < 255:
            length, position = ((octet - 192) << 8) + data[position + 1] + 192, position + 2
        else:
            length, position = int.from_bytes(data[position + 1:position + 5], "big"), position + 5
        yield data[position] & 0x7F, data[position + 1:position + length]
        position += length


def signature_issuer(body):
    """The fingerprint, or failing that the key id, of the key that made a signature."""
    if body[0] == 3:
        return body[7:15].hex().upper()
    if body[0] != 4:
        return None
    hashed_length = int.from_bytes(body[4:6], "big")
    hashed = body[6:6 + hashed_length]
    rest = body[6 + hashed_length:]
    unhashed = rest[2:2 + int.from_bytes(rest[:2], "big")]
    found = None
    for kind, value in [*subpackets(hashed), *subpackets(unhashed)]:
        if kind == 33 and value[:1] == b"\x04":
            return value[1:21].hex().upper()
        if kind == 16:
            found = value.hex().upper()
    return found


def keyring_primaries(text):
    """Maps every key and subkey fingerprint and key id in a keyring to its primary key's fingerprint."""
    primaries = {}
    for _, chunk in key_blocks(text):
        primary = None
        for tag, body in armored_packets(chunk):
            if tag not in (6, 14) or body[:1] != b"\x04":
                continue
            fingerprint = hashlib.sha1(b"\x99" + len(body).to_bytes(2, "big") + body).hexdigest().upper()
            if tag == 6:
                primary = fingerprint
            if primary:
                primaries[fingerprint] = primary
                primaries[fingerprint[-16:]] = primary
    return primaries


def signers(cache):
    found = set()
    for path in Path(cache).glob("*/*/*/*/*.asc"):
        group = path.relative_to(cache).parts[0]
        try:
            text = path.read_text(encoding="ascii")
            issuers = {signature_issuer(body) for tag, body in armored_packets(text) if tag == 2}
        except (MetadataError, ValueError, IndexError, UnicodeDecodeError):
            continue
        found.update((group, issuer) for issuer in issuers if issuer)
    return sorted(found)


def insert_sorted(items, item, key):
    position = next((index for index, existing in enumerate(items) if key(existing) > key(item)), len(items))
    items.insert(position, item)


def key_node(key, scopes):
    if len(scopes) == 1:
        return Node("trusted-key", [("id", key), *scopes[0]])
    return Node("trusted-key", [("id", key)], [Node("trusting", list(item)) for item in scopes])


SCOPE_ATTRIBUTES = {"group", "name", "version", "file", "regex"}
GPG_TIMEOUT_SECONDS = 60


def scope_covers(item, group, name, version, file):
    values = dict(item)
    if "group" not in values or not set(values) <= SCOPE_ATTRIBUTES:
        return False
    regex = values.get("regex") == "true"
    for key, actual in (("group", group), ("name", name), ("version", version), ("file", file)):
        pattern = values.get(key)
        if pattern is not None and not (re.fullmatch(pattern, actual) if regex else pattern == actual):
            return False
    return True


def find_artifact(metadata, group, name, version, file):
    for node in metadata.components.children:
        if component_key(node) == (group, name, version):
            return next((artifact for artifact in node.children if artifact.get("name") == file), None)
    return None


def checksums(metadata, group, name, version, file):
    artifact = find_artifact(metadata, group, name, version, file)
    return [node.get("value") for node in artifact.children if node.tag == "sha256"] if artifact else []


def trusted_signer(metadata, group, name, version, file, signatures):
    """The trusted key among (signing key, primary key) fingerprint pairs, or None."""
    artifact = find_artifact(metadata, group, name, version, file)
    ignored = [dict(entry)["id"].upper() for entry in ignored_keys(metadata.configuration) + ignored_keys(artifact)]
    keys = trusted_keys(metadata)
    for pair in signatures:
        pair = [fingerprint.upper() for fingerprint in pair]
        if not all(FINGERPRINT.fullmatch(fingerprint) for fingerprint in pair):
            continue
        if any(fingerprint.endswith(key) for fingerprint in pair for key in ignored):
            continue
        for fingerprint in pair:
            if any(scope_covers(item, group, name, version, file) for item in keys.get(fingerprint, [])):
                return fingerprint
    return None


def gpg_keyring(text):
    """The keyring as binary OpenPGP, each key given a placeholder user ID because gpg won't import keys without one."""
    output = bytearray()
    for key, chunk in key_blocks(text):
        found = False
        for tag, body in armored_packets(chunk):
            output += bytes([0xC0 | tag, 0xFF]) + len(body).to_bytes(4, "big") + body
            if tag == 6 and not found:
                output += bytes([0xC0 | 13, 1]) + b"x"
                found = True
        if not found:
            fail(f"key {key} has no primary key packet")
    return bytes(output)


def keyring_fingerprints(text):
    return sorted(set(keyring_primaries(text).values()))


def gpg(home, *arguments, data=None):
    try:
        return subprocess.run(
            ["gpg", "--homedir", home, "--batch", "--allow-non-selfsigned-uid", *arguments],
            input=data,
            capture_output=True,
            check=False,
            timeout=GPG_TIMEOUT_SECONDS,
        )
    except subprocess.TimeoutExpired:
        fail(f"gpg {' '.join(arguments)} took longer than {GPG_TIMEOUT_SECONDS} seconds")


def import_keyring(home, text):
    imported = gpg(home, "--import", data=gpg_keyring(text))
    if imported.returncode != 0:
        fail(f"gpg couldn't import the keyring: {imported.stderr.decode(errors='replace').strip()}")
    listed = gpg(home, "--with-colons", "--list-keys").stdout.decode().splitlines()
    primaries = sorted(
        {listed[index + 1].split(":")[9] for index, line in enumerate(listed[:-1]) if line.startswith("pub:")}
    )
    if primaries != keyring_fingerprints(text):
        fail("gpg didn't import exactly the keys in the keyring")


def signatures(home, path):
    result = gpg(home, "--status-fd", "1", "--verify", f"{path}.asc", path)
    return [
        (fields[2], fields[-1])
        for fields in (line.split() for line in result.stdout.decode(errors="replace").splitlines())
        if fields[:2] == ["[GNUPG:]", "VALIDSIG"]
    ]


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def verify(metadata, keyring_text, requests):
    """Returns the paths of (group, name, version, file, path) requests that fail verification."""
    with tempfile.TemporaryDirectory() as home:
        os.chmod(home, 0o700)
        try:
            import_keyring(home, keyring_text)
            return [path for *coordinates, path in requests if not verified(metadata, home, *coordinates, path)]
        finally:
            for command in (["--kill", "all"], ["--remove-socketdir"]):
                try:
                    subprocess.run(
                        ["gpgconf", "--homedir", home, *command],
                        capture_output=True,
                        check=False,
                        timeout=GPG_TIMEOUT_SECONDS,
                    )
                except subprocess.TimeoutExpired:
                    pass


def verified(metadata, home, group, name, version, file, path):
    recorded = checksums(metadata, group, name, version, file)
    if recorded:
        return sha256_of(path) in recorded
    if not os.path.exists(f"{path}.asc"):
        return False
    return trusted_signer(metadata, group, name, version, file, signatures(home, path)) is not None


def merge(base, generated, signed, primaries):
    """Adds the generated entries to the base, keeping every base entry and its order unchanged."""
    result = copy.deepcopy(base)
    configuration = result.configuration

    def normal(key):
        return primaries.get(key.upper(), key.upper())

    def signed_by(key):
        return {group for group, issuer in signed if normal(issuer) == normal(key) or key.upper().endswith(issuer)}

    keys = trusted_keys(result)
    for key, scopes in trusted_keys(generated).items():
        current = keys.setdefault(key, [])
        for item in scopes:
            values = dict(item)
            if values.get("regex") == "true" and item not in current:
                groups = sorted(group for group in signed_by(key) if re.fullmatch(values["group"], group))
                if not groups:
                    fail(f"no signature by {key} names a group matching {values['group']!r}")
                candidates = [(("group", group),) for group in groups]
            else:
                candidates = [item]
            for candidate in candidates:
                if not any(covers(existing, candidate) for existing in current):
                    insert_sorted(current, candidate, scope_key)
    block = configuration.child("trusted-keys")
    original = {node.get("id").upper(): node for node in block.children} if block else {}
    if block is None and keys:
        block = Node("trusted-keys")
        configuration.children.append(block)
    for key, scopes in keys.items():
        node = original.get(key)
        if node is not None and key_scopes(node) == scopes:
            continue
        replacement = key_node(node.get("id") if node is not None else key, scopes)
        if node is not None:
            block.children[block.children.index(node)] = replacement
        else:
            insert_sorted(block.children, replacement, lambda entry: entry.get("id").upper())

    added_ignored = [entry for entry in ignored_keys(generated.configuration) if entry not in ignored_keys(configuration)]
    if added_ignored:
        ignored = configuration.child("ignored-keys")
        if ignored is None:
            ignored = Node("ignored-keys")
            configuration.children.insert(configuration.children.index(block) if block else len(configuration.children), ignored)
        for entry in added_ignored:
            insert_sorted(ignored.children, Node("ignored-key", list(entry)), lambda node: node.get("id").upper())

    components = result.components
    existing = {component_key(node): node for node in components.children}
    for new in generated.components.children:
        current = existing.get(component_key(new))
        if current is None:
            insert_sorted(components.children, copy.deepcopy(new), component_key)
            continue
        artifacts = {node.get("name"): node for node in current.children}
        for artifact in new.children:
            old = artifacts.get(artifact.get("name"))
            if old is None:
                insert_sorted(current.children, copy.deepcopy(artifact), lambda node: node.get("name"))
                continue
            tag = checksum_conflict(old, artifact)
            if tag:
                fail(f"the {tag} checksum of {artifact.get('name')} differs from the one already recorded")
            entries = {entry_key(node) for node in old.children}
            for node in artifact.children:
                if node.tag == "ignored-keys":
                    target = old.child("ignored-keys")
                    if target is None:
                        old.children.append(copy.deepcopy(node))
                        continue
                    for entry in node.children:
                        if tuple(entry.attributes) not in ignored_keys(old):
                            target.children.append(copy.deepcopy(entry))
                elif entry_key(node) not in entries:
                    old.children.append(copy.deepcopy(node))
    return result


def merge_keyrings(base_text, generated_text):
    blocks = key_blocks(base_text)
    known = {key for key, _ in blocks}
    blocks += [(key, chunk) for key, chunk in key_blocks(generated_text) if key not in known]
    return render_keyring(blocks)


def read(path):
    return Path(path).read_text(encoding="utf-8")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    check = commands.add_parser("guard")
    check.add_argument("metadata")
    check.add_argument("--base", required=True)
    check.add_argument("--main")
    check.add_argument("--keyring")
    check.add_argument("--base-keyring")
    combine = commands.add_parser("merge")
    combine.add_argument("--base", required=True)
    combine.add_argument("--base-keyring", required=True)
    combine.add_argument("--generated", required=True)
    combine.add_argument("--generated-keyring", required=True)
    combine.add_argument("--signers", nargs="*", default=[])
    combine.add_argument("--output", required=True)
    combine.add_argument("--output-keyring", required=True)
    index = commands.add_parser("signers")
    index.add_argument("cache")
    check_artifacts = commands.add_parser("verify")
    check_artifacts.add_argument("metadata")
    check_artifacts.add_argument("keyring")
    args = parser.parse_args(argv)
    try:
        if args.command == "guard":
            guard(
                read(args.metadata),
                read(args.base),
                read(args.main) if args.main else None,
                read(args.keyring) if args.keyring else None,
                read(args.base_keyring) if args.base_keyring else None,
            )
            print("The metadata keeps every base entry and setting and scopes new trusted keys to exact groups.")
        elif args.command == "merge":
            base = parse(read(args.base))
            generated = parse(read(args.generated))
            keyring = merge_keyrings(read(args.base_keyring), read(args.generated_keyring))
            signed = set()
            for path in args.signers:
                for line in read(path).splitlines():
                    if line.strip():
                        group, issuer = line.split()
                        signed.add((group, issuer.upper()))
            merged = merge(base, generated, signed, keyring_primaries(keyring))
            text = render(merged)
            guard(text, read(args.base), new_keyring=keyring, base_keyring=read(args.base_keyring))
            Path(args.output).write_text(text, encoding="utf-8")
            Path(args.output_keyring).write_text(keyring, encoding="utf-8")
            print("Added the regenerated entries to the base metadata.")
        elif args.command == "verify":
            requests = []
            for line in sys.stdin.read().splitlines():
                if not line.strip():
                    continue
                fields = line.split()
                if len(fields) != 5:
                    fail(f"expected group, name, version, file and path, got {line!r}")
                requests.append(tuple(fields))
            failed = verify(parse(read(args.metadata)), read(args.keyring), requests)
            for path in failed:
                print(path)
            if failed:
                sys.exit(3)
        else:
            for group, issuer in signers(args.cache):
                print(group, issuer)
    except MetadataError as error:
        sys.exit(f"Verification metadata check failed: {error}")


if __name__ == "__main__":
    main()
