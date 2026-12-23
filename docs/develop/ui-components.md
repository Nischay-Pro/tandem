# Mobile UI parts

For contributors adding or changing a mobile screen. Every kind of element has
one shared part under `mobile/composeApp/src/commonMain/kotlin/app/tandemforactual/ui/design/`.
Use it. If two screens need something that does not exist yet, add it to
`design/` and use it in both. Do not build a second version next to a shared
one, and do not draw a design part again inside a feature.

## Which part for what

| For                                                          | Use                                                                      |
| ------------------------------------------------------------ | ------------------------------------------------------------------------ |
| Any button                                                   | `TandemActionButton` with the tone `PRIMARY`, `NEUTRAL` or `DESTRUCTIVE` |
| Buttons that belong together                                 | `ActionButtonRow`, or `SheetActions` in a sheet                          |
| A text action in a card header                               | `SectionCard(action = ...)`                                              |
| The way to edit what a page shows                            | `HeaderEditButton`                                                       |
| A sheet or dialog title                                      | `TandemModalHeader`                                                      |
| The footer of a sheet or dialog with a form                  | `SheetActions`                                                           |
| The icon of a payee, category, group, account or transaction | `ConceptIcons`                                                           |
| A titled group of rows                                       | `SectionCard`, with fields and buttons inside it in `SectionCardBody`    |
| Notes, warnings and problems in a card                       | `InlineMessage`                                                          |

Do not use Material's `DropdownMenu`, `TextButton` or `CircularProgressIndicator`
in a feature. Pick a row menu, a choice sheet or `TandemLoadingIndicator`
instead. An architecture test fails the build when a feature does.

## Page, sheet or dialog

- A **page** is something with its own state or more than about six fields, such
  as Add transaction or the rule editor.
- A **sheet** (`TandemTaskSheet` with `SheetCard`) is one small task with a field
  or two, such as renaming an account or setting an amount.
- A **dialog** (`TandemChoiceDialog`) is one choice or one question. A form with
  a text or number field belongs in a sheet, not a dialog.

## Choosing a payee, category, account or other long list

Longer lists are chosen in one shared tall sheet over the form, never on a page
of their own and never in a small dialog. It has a search field, recent
choices, the list, a "Create ..." row where the person can make a new one, and
one "no matches" text. Its title is the same `TandemModalHeader` as every other
sheet. A very short choice stays a menu. Do not build another picker.

## Row states

A row that is waiting or needs attention shows the small status tag
(`RowStatusTag`, or `TransactionSyncChip` for a change that has not synced), as
Activity does. Do not put an info box in the middle of a list for it.

## Confirmations with figures

A confirmation that shows money uses `FigureConfirmationDialog`: a title with the
X, rows with the label on the left and the amount on the right, a line, the
result row in its own color, one short sentence, and Cancel with the action in
the shared footer. Amounts never sit inside a paragraph. A label and its amount
read as one item to TalkBack, hidden amounts stay hidden, and at large text the
amount goes under its label.

## Less text

Show a title, the figures as rows and at most one short sentence of about 12
words in a dialog, card or notice. Explanations belong in the docs or behind an
info button. A warning about lost data stays complete, but short.

## Sheets

Every sheet looks the same.

- The title is `TandemModalHeader`. It has one size, no icon, and the close
  button on the right. Do not pass a size or an icon.
- The footer is `SheetActions`. The one primary action sits on the right and
  fills the width when the sheet has no secondary action. Give a
  `SheetSecondary` for Cancel, Not now or Clear, and it sits on the left.
- A sheet with unsaved changes asks before it closes, through the discard guard.
- The primary action shows its busy state with `loading` and turns off with
  `enabled`. Never swap the button for something else while it works.

## Words for buttons

The full word table is in [UI wording](ui-writing.md). For actions:

| Say                | When                                                                             |
| ------------------ | -------------------------------------------------------------------------------- |
| Save               | Saving what the sheet or page edited. Not Save rule or Save fee.                 |
| Add _thing_        | Adding something. The sheet it opens is titled New _thing_.                      |
| Create             | Only for something Tandem makes from nothing, such as a payee typed in a picker. |
| Edit               | Changing the content of what a page or card shows.                               |
| Change             | Switching to another existing value, such as the language or a server.           |
| Delete             | Destroying data in Actual, such as a transaction, rule, schedule or category.    |
| Remove             | Taking something off a list or this device without deleting the data.            |
| Done               | Closing a sheet where choices apply at once. Never for saving.                   |
| Cancel and Discard | Cancel closes without saving. Discard only appears in the discard question.      |
| Try again          | After a failure.                                                                 |

## Numbers

Numeric fields use Tandem's own keypad, the one of Add transaction, and never the
phone's number keyboard. Decide the kind of each field and keep its stored unit:
money in the currency's own decimals, a percentage or rate as typed, a quantity
as plain decimals, and whole numbers and years without a decimal key.
