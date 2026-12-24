# Mobile UI parts

Every kind of element has one shared part under `mobile/composeApp/src/commonMain/kotlin/app/tandemforactual/ui/design/`.
Use it. If two screens need something new, add it to `design/` and use it in both. Words for buttons are in [UI wording](ui-writing.md).

| For                                                          | Use                                                                                             |
| ------------------------------------------------------------ | ----------------------------------------------------------------------------------------------- |
| Any button                                                   | `TandemActionButton` with the tone `PRIMARY`, `NEUTRAL` or `DESTRUCTIVE`                        |
| Buttons that belong together                                 | `ActionButtonRow`, or `SheetActions` in a sheet                                                 |
| A sheet or dialog title                                      | `TandemModalHeader`                                                                             |
| The footer of a sheet or dialog with a form                  | `SheetActions` with a `SheetSecondary` for Cancel                                               |
| A text action in a card header                               | `SectionCard(action = ...)`                                                                     |
| A text action with an icon in a header                       | `HeaderTextButton`                                                                              |
| The way to edit what a page shows                            | `HeaderEditButton`                                                                              |
| The icon of a payee, category, group, account or transaction | `ConceptIcons`                                                                                  |
| A titled group of rows                                       | `SectionCard`, with fields and buttons in `SectionCardBody`                                     |
| Notes, warnings and problems in a card                       | `InlineMessage`                                                                                 |
| A row that is waiting or needs attention                     | `RowStatusTag`, never an info box in the list                                                   |
| A confirmation with amounts                                  | `FigureConfirmationDialog`, amounts in rows, one short sentence                                 |
| Progress                                                     | `TandemLoadingIndicator`                                                                        |
| A small task with a field or two                             | `TandemTaskSheet` with `SheetCard`                                                              |
| One choice or one question                                   | `TandemChoiceDialog`                                                                            |
| Payee, category, account or other long list                  | The one shared tall sheet with search, recent and Create                                        |
| A number field                                               | `FormNumberField` under `ProvideNumberKeypad` or `NumberKeypadPage`, with the kind of the field |
| Where the number keypad sits                                 | `NumberKeypadPage` at a page's foot, `NumberKeypadSlot` in a sheet's buttons                    |
