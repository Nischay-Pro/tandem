package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.keyboard.Shortcut
import app.tandemforactual.ui.core.keyboard.ShortcutMenu
import app.tandemforactual.ui.core.keyboard.ShortcutScope

/**
 * The shortcut table for the platform lists: Android's Meta+/ helper and the iPad menu bar, in table order. [titles] holds
 * each row's label as read, [group] names the section of a scope, and [available] says whether a row can run right now.
 */
internal fun keyboardCommands(
    shortcuts: List<Shortcut>,
    enabled: Boolean,
    titles: List<String>,
    group: (ShortcutScope) -> String,
    available: (Shortcut) -> Boolean = { true },
): List<KeyboardCommand> =
    shortcuts.zip(titles) { shortcut, title ->
        val key = shortcut.keys.firstOrNull()
        KeyboardCommand(
            commandId = shortcut.id,
            title = title,
            key = key?.symbol.orEmpty(),
            keyCode = key?.key?.keyCode ?: 0L,
            command = key?.command == true,
            shift = key?.shift == true,
            group = group(shortcut.scope),
            menu =
                when (shortcut.menu) {
                    ShortcutMenu.FILE -> KeyboardCommands.MENU_FILE
                    ShortcutMenu.GO -> KeyboardCommands.MENU_GO
                    ShortcutMenu.BUDGET -> KeyboardCommands.MENU_BUDGET
                    ShortcutMenu.HELP -> KeyboardCommands.MENU_HELP
                    null -> ""
                },
            enabled =
                (enabled && available(shortcut)) || shortcut.scope == ShortcutScope.EDITOR || shortcut.scope == ShortcutScope.TEXT_FIELD,
        )
    }
