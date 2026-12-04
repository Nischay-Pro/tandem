package app.tandemforactual.ui.core.keyboard

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shortcuts_back
import app.tandemforactual.ui.generated.resources.shortcuts_close_form
import app.tandemforactual.ui.generated.resources.shortcuts_confirm
import app.tandemforactual.ui.generated.resources.shortcuts_new_transaction
import app.tandemforactual.ui.generated.resources.shortcuts_save
import app.tandemforactual.ui.generated.resources.shortcuts_scope_anywhere
import app.tandemforactual.ui.generated.resources.shortcuts_scope_budget_grid
import app.tandemforactual.ui.generated.resources.shortcuts_scope_forms
import app.tandemforactual.ui.generated.resources.shortcuts_scope_lists
import app.tandemforactual.ui.generated.resources.shortcuts_search
import app.tandemforactual.ui.generated.resources.shortcuts_settings
import app.tandemforactual.ui.generated.resources.shortcuts_sync
import app.tandemforactual.ui.generated.resources.shortcuts_tab
import app.tandemforactual.ui.generated.resources.shortcuts_title
import org.jetbrains.compose.resources.StringResource

/**
 * Where a shortcut works. A [preview] scope sees the key before the focused control does. Only a scope that is quiet
 * [whileTyping] may use a bare letter or symbol, so typing into a field never runs a shortcut.
 */
internal enum class ShortcutScope(
    val title: StringResource,
    val preview: Boolean,
    val whileTyping: Boolean,
) {
    GLOBAL(Res.string.shortcuts_scope_anywhere, preview = true, whileTyping = true),
    LIST(Res.string.shortcuts_scope_lists, preview = false, whileTyping = false),
    EDITOR(Res.string.shortcuts_scope_forms, preview = false, whileTyping = true),
    TEXT_FIELD(Res.string.shortcuts_scope_forms, preview = true, whileTyping = true),
    GRID(Res.string.shortcuts_scope_budget_grid, preview = false, whileTyping = false),
}

internal enum class ShortcutMenu { FILE, GO, HELP }

internal enum class ShortcutAction {
    NEW_TRANSACTION,
    SEARCH,
    SYNC,
    BACK,
    ESCAPE_BACK,
    SETTINGS,
    TAB,
    SHORTCUTS,
    SAVE,
    SUBMIT,
    CLOSE,
    GRID_MOVE,
    GRID_EXTEND,
    GRID_NEXT,
    GRID_PREVIOUS,
    GRID_EDIT,
    GRID_TYPE,
    GRID_CANCEL,
    GRID_CLEAR,
    GRID_COPY_PREVIOUS,
    GRID_SET_SPENT,
    GRID_FILL_DOWN,
    GRID_FILL_RIGHT,
    GRID_COPY,
    GRID_PASTE,
    GRID_UNDO,
    GRID_REDO,
}

/** ⌘ on iPad and Mac keyboards, Ctrl elsewhere, when [command] is set. [symbol] is what the cheat sheet shows. */
internal data class ShortcutKey(
    val key: Key,
    val symbol: String,
    val command: Boolean = false,
    val shift: Boolean = false,
) {
    val printable: Boolean get() = symbol.length == 1 && symbol.single() !in KEY_GLYPHS

    fun matches(press: KeyPress): Boolean = press.key == key && press.command == command && press.shift == shift && !press.alt
}

private const val KEY_GLYPHS = "←↑→↓"

internal data class KeyPress(
    val key: Key,
    val command: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
)

internal fun KeyEvent.keyPress(): KeyPress? =
    if (type == KeyEventType.KeyDown) KeyPress(key, isMetaPressed || isCtrlPressed, isShiftPressed, isAltPressed) else null

/** One row of the table; the platforms list and the menu bar use the first of its [keys]. [tab] is a navigation index. */
internal data class Shortcut(
    val id: String,
    val action: ShortcutAction,
    val label: UiText,
    val scope: ShortcutScope,
    val keys: List<ShortcutKey>,
    val menu: ShortcutMenu? = null,
    val tab: Int? = null,
)

private fun command(
    key: Key,
    symbol: String,
) = ShortcutKey(key, symbol, command = true)

private fun global(
    id: String,
    action: ShortcutAction,
    label: StringResource,
    key: ShortcutKey,
    menu: ShortcutMenu,
) = Shortcut(id, action, uiText(label), ShortcutScope.GLOBAL, listOf(key), menu)

internal val TAB_KEYS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five)

/** Every shortcut in the app. Tab rows are named after the navigation tab they open; see [shortcutTable]. */
internal val SHORTCUTS: List<Shortcut> =
    listOf(
        global(
            "new-transaction",
            ShortcutAction.NEW_TRANSACTION,
            Res.string.shortcuts_new_transaction,
            command(Key.N, "n"),
            ShortcutMenu.FILE,
        ),
        global("search", ShortcutAction.SEARCH, Res.string.shortcuts_search, command(Key.F, "f"), ShortcutMenu.GO),
        global("sync", ShortcutAction.SYNC, Res.string.shortcuts_sync, command(Key.R, "r"), ShortcutMenu.GO),
        global("back", ShortcutAction.BACK, Res.string.shortcuts_back, command(Key.LeftBracket, "["), ShortcutMenu.GO),
        global("settings", ShortcutAction.SETTINGS, Res.string.shortcuts_settings, command(Key.Comma, ","), ShortcutMenu.GO),
    ) +
        TAB_KEYS.mapIndexed { index, key ->
            Shortcut(
                "tab-${index + 1}",
                ShortcutAction.TAB,
                uiText(Res.string.shortcuts_tab, index + 1),
                ShortcutScope.GLOBAL,
                listOf(command(key, "${index + 1}")),
                ShortcutMenu.GO,
                index,
            )
        } +
        listOf(
            global("shortcuts", ShortcutAction.SHORTCUTS, Res.string.shortcuts_title, command(Key.Slash, "/"), ShortcutMenu.HELP),
            Shortcut(
                "shortcuts-list",
                ShortcutAction.SHORTCUTS,
                uiText(Res.string.shortcuts_title),
                ShortcutScope.LIST,
                listOf(ShortcutKey(Key.Slash, "?", shift = true)),
            ),
            Shortcut(
                "escape-back",
                ShortcutAction.ESCAPE_BACK,
                uiText(Res.string.shortcuts_back),
                ShortcutScope.LIST,
                listOf(ShortcutKey(Key.Escape, "Esc")),
            ),
            Shortcut(
                "save",
                ShortcutAction.SAVE,
                uiText(Res.string.shortcuts_save),
                ShortcutScope.TEXT_FIELD,
                listOf(command(Key.S, "s"), command(Key.Enter, "Enter"), command(Key.NumPadEnter, "Enter")),
            ),
            Shortcut(
                "submit",
                ShortcutAction.SUBMIT,
                uiText(Res.string.shortcuts_confirm),
                ShortcutScope.EDITOR,
                listOf(ShortcutKey(Key.Enter, "Enter"), ShortcutKey(Key.NumPadEnter, "Enter")),
            ),
            Shortcut(
                "close",
                ShortcutAction.CLOSE,
                uiText(Res.string.shortcuts_close_form),
                ShortcutScope.EDITOR,
                listOf(ShortcutKey(Key.Escape, "Esc")),
            ),
        ) +
        GRID_SHORTCUTS

/** The table with each tab row named after [tabTitles], in navigation order; digits past the last tab are dropped. */
internal fun shortcutTable(tabTitles: List<String>): List<Shortcut> =
    SHORTCUTS.mapNotNull { shortcut ->
        val tab = shortcut.tab ?: return@mapNotNull shortcut
        tabTitles.getOrNull(tab)?.let { shortcut.copy(label = it.asUiText()) }
    }

internal fun List<Shortcut>.match(
    press: KeyPress?,
    scope: ShortcutScope,
): Shortcut? = press?.let { firstOrNull { row -> row.scope == scope && row.keys.any { it.matches(press) } } }
