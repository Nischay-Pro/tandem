package app.tandemforactual.ui.app

import app.tandemforactual.ui.core.keyboard.Shortcut
import app.tandemforactual.ui.core.keyboard.ShortcutMenu
import app.tandemforactual.ui.core.keyboard.ShortcutScope

/**
 * The shortcut table for the platform lists: Android's Meta+/ helper and the iPad menu bar, in table order. [titles] holds
 * each row's label as read, and [group] names the section of a scope.
 */
internal fun keyboardCommands(
    shortcuts: List<Shortcut>,
    enabled: Boolean,
    titles: List<String>,
    group: (ShortcutScope) -> String,
): List<KeyboardCommand> =
    shortcuts.zip(titles) { shortcut, title ->
        val key = shortcut.keys.first()
        KeyboardCommand(
            commandId = shortcut.id,
            title = title,
            key = key.symbol,
            keyCode = key.key.keyCode,
            command = key.command,
            shift = key.shift,
            group = group(shortcut.scope),
            menu =
                when (shortcut.menu) {
                    ShortcutMenu.FILE -> KeyboardCommands.MENU_FILE
                    ShortcutMenu.GO -> KeyboardCommands.MENU_GO
                    ShortcutMenu.HELP -> KeyboardCommands.MENU_HELP
                    null -> ""
                },
            enabled = enabled || shortcut.scope == ShortcutScope.EDITOR || shortcut.scope == ShortcutScope.TEXT_FIELD,
        )
    }
