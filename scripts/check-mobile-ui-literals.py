#!/usr/bin/env python3
"""Reject English written straight into mobile UI code; user-facing text belongs in values/strings.xml."""

from __future__ import annotations

import re
import sys
from functools import lru_cache
from pathlib import Path
from typing import NamedTuple


ROOT = Path(__file__).resolve().parent.parent
SOURCE_ROOT = ROOT / "mobile" / "composeApp" / "src" / "commonMain" / "kotlin"
UI_ROOT = SOURCE_ROOT / "app" / "tandemforactual" / "ui"
# Shared composables whose text parameters are also checked when a literal is passed by position.
COMPONENT_DIRECTORIES = ("design", "core")
# Code outside composables that builds text for the screens.
SENTENCE_DIRECTORIES = ("core", "feature")
TEXT_PARAMETERS = (
    "accessibilityLabel",
    "actionLabel",
    "confirmLabel",
    "contentDescription",
    "description",
    "detail",
    "dismissLabel",
    "label",
    "message",
    "onClickLabel",
    "onLongClickLabel",
    "placeholder",
    "stateDescription",
    "subtitle",
    "supportingText",
    "text",
    "title",
)
USER_TEXT = re.compile(
    r'(?:(?<![\w.])Text\(\s*|\b(' + "|".join(TEXT_PARAMETERS) + r')\s*=\s*)"((?:\\.|[^"\\])*)"'
)
# Words in a component parameter's name that say it holds text someone reads, such as `title` or `actionLabel`.
DISPLAY_WORDS = frozenset(
    {
        "action",
        "caption",
        "description",
        "detail",
        "label",
        "message",
        "name",
        "note",
        "paragraphs",
        "placeholder",
        "subtitle",
        "supporting",
        "text",
        "title",
        "trailing",
    }
)
CAMEL_WORD = re.compile(r"[a-z]+|[A-Z][a-z]*")
COMPOSABLE_FUNCTION = re.compile(
    r"@Composable\s+(?:(?:internal|private|public|inline)\s+)*fun\s+(?:<[^>]*>\s*)?([A-Z]\w*)\s*\("
)
PARAMETER = re.compile(r"\s*(?:@\w+\s+)*(?:vararg\s+)?(\w+)\s*:\s*([^=]+?)\s*(?:=.*)?$", re.DOTALL)
NAMED_ARGUMENT = re.compile(r"\s*(\w+)\s*=(?!=)")
SENTENCE = re.compile(r"^[A-Z][a-z']*\s+\S|\s\S.*[A-Za-z)][.?!…]$", re.DOTALL)
CODE_TOKEN = re.compile(r"[/'\"{}]")
CHARACTER = re.compile(r"'(?:\\.|[^'\\])*'")
TEMPLATE_NAME = re.compile(r"\$\w+")
WORD = re.compile(r"[A-Za-z]{2,}")
COMPOSABLE = "@Composable"
# Literals that read the same in every language, or that are stored data rather than text shown in the app's language.
ALLOWED_LITERALS = frozenset(
    {
        # Example addresses and header names shown as placeholders.
        "CF-Access-Client-Id: …",
        "budget.example.com",
        "http://192.168.1.10:19753",
        "https://cloud.example/remote.php/dav/files/sam/Tandem",
        # License identifiers.
        "AGPL-3.0",
        "Fair Use",
        "GNU AGPL-3.0-or-later",
        # Names Actual itself gives the starting balance payee and income category.
        "Starting Balance",
        "Starting Balances",
        # Notes and payees saved into the budget, so they match what other devices already wrote.
        "Balance adjustment",
        "Imported transaction",
        "Loan escrow",
        "Loan interest",
        "Loan payment",
        "Ref $reference",
        "Ref $reference · $notes",
        # Stored appearance choices; the screens show them through strings.xml.
        "Bills first",
        "Essentials first",
        "Soft gradient",
        "Solid surface",
    }
)
# Calls whose text never reaches the screen as written: failures for logs and crash reports (and any *Exception), and
# names that read the same in every language (languages in their own words, open-source library names).
UNSHOWN_CALLS = frozenset(
    {
        "AppLanguage",
        "OpenSourceLibrary",
        "check",
        "checkNotNull",
        "error",
        "println",
        "require",
        "requireNotNull",
    }
)
# Files whose sentences are data, not app text.
ALLOWED_FILES = {
    # Patterns for bank messages and anonymised real messages the tests read; built-in format names are never shown.
    "core/format/PaymentTextFormats.kt",
    # Crash reports go to the developer as written.
    "core/session/CrashReports.kt",
}


class Literal(NamedTuple):
    start: int
    end: int
    body: str


@lru_cache(maxsize=4)
def string_literals(content: str) -> tuple[Literal, ...]:
    """Every string literal outside comments, including those nested in templates; [start, end) spans the quotes."""
    found: list[Literal] = []
    _scan_code(content, 0, found, closing=None)
    return tuple(found)


def _scan_code(content: str, index: int, found: list[Literal], closing: str | None) -> int:
    depth = 0
    while index < len(content):
        next_token = CODE_TOKEN.search(content, index)
        if next_token is None:
            return len(content)
        index = next_token.start()
        if content.startswith("//", index):
            newline = content.find("\n", index)
            index = len(content) if newline < 0 else newline
        elif content.startswith("/*", index):
            close = content.find("*/", index + 2)
            index = len(content) if close < 0 else close + 2
        elif content[index] == "'":
            match = CHARACTER.match(content, index)
            index = match.end() if match else index + 1
        elif content[index] == '"':
            index = _scan_string(content, index, found)
        elif content[index] == "{":
            depth += 1
            index += 1
        elif content[index] == "}" and closing == "}" and depth == 0:
            return index + 1
        else:
            depth -= content[index] == "}"
            index += 1
    return index


def _scan_string(content: str, start: int, found: list[Literal]) -> int:
    raw = content.startswith('"""', start)
    quote = '"""' if raw else '"'
    index = start + len(quote)
    body_start = index
    while index < len(content):
        if not raw and content[index] == "\\":
            index += 2
        elif content.startswith("${", index):
            index = _scan_code(content, index + 2, found, closing="}")
        elif content.startswith(quote, index):
            while raw and content.startswith('""""', index):
                index += 1
            found.append(Literal(start, index + len(quote), content[body_start:index]))
            return index + len(quote)
        else:
            index += 1
    return index


def masked(content: str, literals: tuple[Literal, ...]) -> str:
    """The source with string literals blanked, so brackets and commas inside them don't count."""
    characters = list(content)
    for literal in literals:
        for index in range(literal.start + 1, literal.end - 1):
            if characters[index] != "\n":
                characters[index] = " "
    return "".join(characters)


def without_templates(literal: str) -> str:
    """The literal's own words, with every `${...}` and `$name` template removed."""
    kept: list[str] = []
    index = 0
    while index < len(literal):
        if literal.startswith("${", index):
            depth = 0
            for index in range(index + 1, len(literal)):
                depth += literal[index] == "{"
                depth -= literal[index] == "}"
                if depth == 0:
                    break
        else:
            kept.append(literal[index])
        index += 1
    return TEMPLATE_NAME.sub("", "".join(kept))


def is_user_text(parameter: str | None, literal: str) -> bool:
    """Whether a literal reads as words someone sees; animation labels and format-only text don't."""
    if literal in ALLOWED_LITERALS:
        return False
    text = without_templates(literal)
    if parameter == "label" and not any(character.isupper() for character in text):
        return False
    return WORD.search(text) is not None


def user_text_literals(content: str):
    """Yield (offset, literal) for each literal passed as user-visible text."""
    for match in USER_TEXT.finditer(content):
        if is_user_text(match.group(1), match.group(2)):
            yield match.start(2) - 1, match.group(2)


def closing_bracket(code: str, opening: int) -> int:
    """The index of the bracket that closes the one at [opening], in code whose literals are masked."""
    depth = 0
    for index in range(opening, len(code)):
        depth += code[index] in "([{"
        depth -= code[index] in ")]}"
        if depth == 0:
            return index
    return len(code)


def split_arguments(code: str, start: int, end: int, generics: bool = False) -> list[tuple[int, int]]:
    """The [start, end) span of each top-level argument between two brackets; [generics] also nests type arguments."""
    opening, closing = ("([{<", ")]}>") if generics else ("([{", ")]}")
    spans: list[tuple[int, int]] = []
    depth = 0
    begin = start
    for index in range(start, end):
        character = code[index]
        depth += character in opening
        depth -= character in closing and code[index - 1 : index + 1] != "->"
        if character == "," and depth == 0:
            spans.append((begin, index))
            begin = index + 1
    if code[begin:end].strip():
        spans.append((begin, end))
    return spans


def is_display_parameter(name: str, type_name: str) -> bool:
    text = type_name in ("String", "String?")
    return text and any(word.lower() in DISPLAY_WORDS for word in CAMEL_WORD.findall(name))


def component_text_parameters(sources: list[str]) -> dict[str, set[int | str]]:
    """For each shared composable, the positions and names of its String parameters that hold text someone reads."""
    parameters: dict[str, set[int | str]] = {}
    for content in sources:
        code = masked(content, string_literals(content))
        for match in COMPOSABLE_FUNCTION.finditer(code):
            opening = match.end() - 1
            spans = split_arguments(code, opening + 1, closing_bracket(code, opening), generics=True)
            for position, (begin, end) in enumerate(spans):
                parameter = PARAMETER.match(content[begin:end])
                if parameter and is_display_parameter(parameter.group(1), parameter.group(2)):
                    parameters.setdefault(match.group(1), set()).update({position, parameter.group(1)})
    return parameters


def component_text_literals(content: str, parameters: dict[str, set[int | str]]):
    """Yield (offset, literal) for each literal passed, by position or name, to a shared composable's text parameter."""
    if not parameters:
        return
    literals = string_literals(content)
    by_start = {literal.start: literal for literal in literals}
    code = masked(content, literals)
    call = re.compile(r"(?<![\w.])(" + "|".join(sorted(parameters)) + r")\s*\(")
    for match in call.finditer(code):
        if re.search(r"\bfun\s+(?:<[^>]*>\s*)?$", code[max(0, match.start() - 80) : match.start()]):
            continue
        opening = match.end() - 1
        for position, (begin, end) in enumerate(split_arguments(code, opening + 1, closing_bracket(code, opening))):
            named = NAMED_ARGUMENT.match(code, begin, end)
            key = named.group(1) if named else position
            value = named.end() if named else begin
            value += len(code[value:end]) - len(code[value:end].lstrip())
            literal = by_start.get(value)
            whole = literal is not None and not code[literal.end : end].strip()
            if key in parameters[match.group(1)] and whole and is_user_text(None, literal.body):
                yield literal.start, literal.body


def pair_label_literals(content: str):
    """Yield (offset, literal) for each capitalised label paired with a value, as option lists for pills and pickers."""
    for literal in string_literals(content):
        before = content[max(0, literal.start - 20) : literal.start]
        text = without_templates(literal.body)
        if re.search(r"\bto\s*$", before) and text[:1].isupper() and is_user_text(None, literal.body):
            yield literal.start, literal.body


def enclosing_call(code: str, offset: int) -> str:
    """The name of the call, or of the call a trailing lambda belongs to, whose brackets hold [offset]."""
    depth = 0
    for index in range(offset - 1, -1, -1):
        character = code[index]
        if character in ")]}":
            depth += 1
        elif character in "([{" and depth > 0:
            depth -= 1
        elif character in "([{":
            return call_name(code, index, lambda_owner=character == "{")
    return ""


def skip_space_back(code: str, index: int) -> int:
    while index > 0 and code[index - 1].isspace():
        index -= 1
    return index


def call_name(code: str, bracket: int, lambda_owner: bool) -> str:
    """The name just before [bracket]; for a lambda, skips the arguments of the call it trails."""
    end = skip_space_back(code, bracket)
    if lambda_owner and code[end - 1 : end] == ")":
        depth = 0
        for index in range(end - 1, -1, -1):
            depth += code[index] == ")"
            depth -= code[index] == "("
            if depth == 0:
                end = skip_space_back(code, index)
                break
    name = re.search(r"\w*$", code[max(0, end - 80) : end])
    return name.group(0) if name else ""


def sentence_literals(content: str):
    """Yield (offset, literal) for each English sentence or phrase built outside composables for the screens."""
    literals = string_literals(content)
    code = masked(content, literals)
    for literal in literals:
        text = without_templates(literal.body).strip()
        if not SENTENCE.search(text) or literal.body in ALLOWED_LITERALS:
            continue
        call = enclosing_call(code, literal.start)
        if call in UNSHOWN_CALLS or call.endswith("Exception"):
            continue
        yield literal.start, literal.body


def ui_files() -> list[Path]:
    return sorted(UI_ROOT.rglob("*.kt"))


def failures_in(path: Path, content: str, parameters: dict[str, set[int | str]]) -> list[tuple[int, str]]:
    relative = path.relative_to(UI_ROOT).as_posix()
    found: dict[int, str] = {}
    if COMPOSABLE in content:
        found.update(user_text_literals(content))
        found.update(component_text_literals(content, parameters))
        found.update(pair_label_literals(content))
    if relative.split("/", 1)[0] in SENTENCE_DIRECTORIES and relative not in ALLOWED_FILES:
        found.update(sentence_literals(content))
    return sorted(found.items())


def main() -> int:
    files = ui_files()
    contents = {path: path.read_text(encoding="utf-8") for path in files}
    components = [
        content
        for path, content in contents.items()
        if path.relative_to(UI_ROOT).parts[0] in COMPONENT_DIRECTORIES
    ]
    parameters = component_text_parameters(components)
    failures: list[str] = []
    for path, content in contents.items():
        for offset, literal in failures_in(path, content, parameters):
            line = content.count("\n", 0, offset) + 1
            failures.append(f"{path.relative_to(ROOT)}:{line}: move “{literal}” into values/strings.xml")

    if failures:
        print("English text written straight into mobile UI code:", file=sys.stderr)
        print("\n".join(failures), file=sys.stderr)
        return 1

    print("mobile-ui-literals: passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
