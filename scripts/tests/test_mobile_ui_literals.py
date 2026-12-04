#!/usr/bin/env python3
"""Exercise the guard against English literals written straight into mobile UI code."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


CHECKER = Path(__file__).resolve().parents[1] / "check-mobile-ui-literals.py"
SPEC = importlib.util.spec_from_file_location("check_mobile_ui_literals", CHECKER)
assert SPEC is not None and SPEC.loader is not None
LITERALS = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(LITERALS)


def flagged(source: str) -> list[str]:
    return [literal for _, literal in LITERALS.user_text_literals(source)]


class UserTextLiteralTests(unittest.TestCase):
    def test_flags_text_and_display_parameters(self) -> None:
        source = "\n".join(
            [
                'Text("Add transaction", color = palette.text)',
                "Text(",
                '    "Synced ${count} times",',
                ")",
                'Icon(Lucide.X, contentDescription = "Close")',
                'TextFieldCard(label, value, onChange, TextFieldOptions(placeholder = "Bank name"))',
                'Modifier.clickable(onClickLabel = "Choose month") {}',
                'DestructiveConfirmationDialog(title = "Delete group?", confirmLabel = "Delete")',
            ]
        )
        self.assertEqual(
            flagged(source),
            ["Add transaction", "Synced ${count} times", "Close", "Bank name", "Choose month", "Delete group?", "Delete"],
        )

    def test_allows_resources_animation_labels_and_format_only_text(self) -> None:
        source = "\n".join(
            [
                "Text(stringResource(Res.string.menu_pinned))",
                'animateFloatAsState(target, label = "toggle-thumb-position")',
                'rememberInfiniteTransition(label = "$colorLabel-scale")',
                'Text("•••")',
                'Text("${amount} · ${date}")',
                'Text("$count%")',
                'TextFieldOptions(placeholder = "budget.example.com")',
                'TextFieldOptions(placeholder = "CF-Access-Client-Id: …")',
                'Modifier.testTag("amount-keypad")',
                'AnimatedContent(step, label = "bank-link-step")',
            ]
        )
        self.assertEqual(flagged(source), [])

    def test_a_capitalised_label_is_user_text(self) -> None:
        self.assertEqual(flagged('FloatingAction(label = "Sync")'), ["Sync"])

    def test_only_composable_files_are_checked(self) -> None:
        self.assertTrue(LITERALS.COMPOSABLE in "@Composable\nfun Row() {}")


COMPONENTS = """
@Composable
internal fun Row(
    title: String,
    count: Int,
    transactionType: String,
    accessibilityLabel: String? = null,
    onClick: () -> Unit,
) {}

@Composable
internal fun <T> Pills(
    options: List<Pair<T, String>>,
    emptyLabel: String,
) {}
"""
PARAMETERS = LITERALS.component_text_parameters([COMPONENTS])


def component_flagged(source: str) -> list[str]:
    return [literal for _, literal in LITERALS.component_text_literals(source, PARAMETERS)]


def sentences(source: str) -> list[str]:
    return [literal for _, literal in LITERALS.sentence_literals(source)]


class ComponentTextTests(unittest.TestCase):
    def test_text_parameters_come_from_the_components_own_names(self) -> None:
        self.assertEqual({"Row": {0, "title", 3, "accessibilityLabel"}, "Pills": {1, "emptyLabel"}}, PARAMETERS)

    def test_flags_text_passed_by_position_or_by_name(self) -> None:
        source = "\n".join(
            [
                'Row("Bank accounts", 2, "spending")',
                'Row(title, 2, kind, "Open the account") {}',
                'Row(title, 2, kind, accessibilityLabel = "Open ${name}")',
                'Pills(options, "No choices")',
            ]
        )
        self.assertEqual(component_flagged(source), ["Bank accounts", "Open the account", "Open ${name}", "No choices"])

    def test_allows_resources_data_and_format_only_text(self) -> None:
        source = "\n".join(
            [
                "Row(stringResource(Res.string.accounts_title), 2, kind)",
                'Row(title, 2, "Neutral")',
                'Row(title, count = 2, transactionType = "Spending")',
                'Row("${amount} · ${date}", 2, kind)',
                'Row("•••", 2, kind)',
                'Row("AGPL-3.0", 2, kind)',
                'Row(if (a < b) "Up" else "Down", 2, kind)',
                'fun Row(title: String = "Fallback") {}',
            ]
        )
        self.assertEqual(component_flagged(source), [])

    def test_flags_capitalised_labels_paired_with_values(self) -> None:
        source = 'FilterPills(listOf(Kind.A to "Monthly", Kind.B to stringResource(Res.string.yearly)), kind, {})'
        self.assertEqual([literal for _, literal in LITERALS.pair_label_literals(source)], ["Monthly"])

    def test_allows_lowercase_and_format_only_pairs(self) -> None:
        source = 'mapOf("chk" to "checking", range to "$year-12-31", key to "${count} days")'
        self.assertEqual([literal for _, literal in LITERALS.pair_label_literals(source)], [])


class SentenceTests(unittest.TestCase):
    def test_flags_sentences_built_for_the_screens(self) -> None:
        source = "\n".join(
            [
                'internal fun bankMessage(reason: String) = "Last sync failed because $reason."',
                'internal val label = if (closed) "Closed accounts" else name',
                'enum class Rule(val label: String) { COVER("Cover overspending") }',
            ]
        )
        self.assertEqual(
            sentences(source),
            ["Last sync failed because $reason.", "Closed accounts", "Cover overspending"],
        )

    def test_allows_failures_stored_values_and_names(self) -> None:
        source = "\n".join(
            [
                'error("Not a structure edit: ${request.kind}")',
                'throw IllegalStateException("A saved reorder could not be read.")',
                'require(budgetId.isNotBlank()) { "Open a budget first." }',
                'val payee = row.payee.ifBlank { "Imported transaction" }',
                'val header = "Column $index"',
                'val key = "budget-type"',
                'val host = address.removePrefix("www.")',
                'AppLanguage("en-GB", "English (UK)", Res.string.language_name_en_gb)',
                "// Words in a comment. Are fine here.",
                "/* So are these. */",
                'val title = "Sync"',
            ]
        )
        self.assertEqual(sentences(source), [])

    def test_some_files_hold_data_not_app_text(self) -> None:
        sample = 'val example = "Paid ₹149 to Swiggy using UPI"'
        allowed = LITERALS.UI_ROOT / "core" / "format" / "PaymentTextFormats.kt"
        checked = LITERALS.UI_ROOT / "core" / "format" / "Other.kt"
        outside = LITERALS.UI_ROOT / "app" / "Other.kt"
        self.assertEqual(LITERALS.failures_in(allowed, sample, {}), [])
        flagged_here = [literal for _, literal in LITERALS.failures_in(checked, sample, {})]
        self.assertEqual(flagged_here, ["Paid ₹149 to Swiggy using UPI"])
        self.assertEqual(LITERALS.failures_in(outside, sample, {}), [])


class ScannerTests(unittest.TestCase):
    def test_reads_literals_inside_templates_and_raw_strings_but_not_comments(self) -> None:
        source = '\n'.join(
            [
                'val a = "x ${f("Inner text")} y"',
                'val b = """Raw "quoted" text."""',
                "val c = '\"'",
                '// "Not a literal"',
            ]
        )
        bodies = [literal.body for literal in LITERALS.string_literals(source)]
        self.assertEqual(sorted(bodies), sorted(['x ${f("Inner text")} y', "Inner text", 'Raw "quoted" text.']))


if __name__ == "__main__":
    unittest.main()
