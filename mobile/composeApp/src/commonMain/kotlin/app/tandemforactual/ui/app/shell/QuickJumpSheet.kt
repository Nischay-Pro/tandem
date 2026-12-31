@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.navigationTabs
import app.tandemforactual.ui.core.CAT_GROUP_COLUMN
import app.tandemforactual.ui.core.GROUP_FIELD
import app.tandemforactual.ui.core.GROUP_ID_COLUMN
import app.tandemforactual.ui.core.HIDDEN_FIELD
import app.tandemforactual.ui.core.TOMBSTONE_FIELD
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.keyboard.ShortcutAction
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.sheets.SearchSheetCard
import app.tandemforactual.ui.design.sheets.SearchSheetFrame
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.rememberSyncedTextFieldState
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.feature.settings.SettingsResultKind
import app.tandemforactual.ui.feature.settings.SettingsSearchScope
import app.tandemforactual.ui.feature.settings.settingsIndex
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.quick_jump_kind_account
import app.tandemforactual.ui.generated.resources.quick_jump_kind_category
import app.tandemforactual.ui.generated.resources.quick_jump_kind_command
import app.tandemforactual.ui.generated.resources.quick_jump_kind_screen
import app.tandemforactual.ui.generated.resources.quick_jump_no_results
import app.tandemforactual.ui.generated.resources.quick_jump_search
import app.tandemforactual.ui.generated.resources.quick_jump_title
import com.composables.icons.lucide.Command
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** ⌘K: one search over commands, screens, accounts and categories, run from the keyboard. */
@Composable
internal fun QuickJumpSheet(ctx: ShellContext) {
    val state = ctx.state
    val tabs = navigationTabs(state.interfaceMode)
    val items = if (ctx.shell.showQuickJump) quickJumpItems(ctx, tabs) else emptyList()
    val close = { ctx.shell.showQuickJump = false }
    QuickJumpPanel(visible = ctx.shell.showQuickJump, items = items, onClose = close) { item ->
        close()
        ctx.runQuickJump(item.target, tabs.map { it.first })
    }
}

@Composable
private fun quickJumpItems(
    ctx: ShellContext,
    tabs: List<Pair<AppRoute, String>>,
): List<QuickJumpItem> {
    val state = ctx.state
    val shortcuts = shortcutTable(tabs.map { it.second })
    val commands =
        quickJumpCommands(shortcuts, state.readOnlyMode, state.isTrackingBudget, ctx.route).map { shortcut ->
            QuickJumpItem(
                shortcut.label.resolve(),
                QuickJumpKind.COMMAND,
                QuickJumpTarget.Command(shortcut),
                shortcut.keys.take(1).map(::shortcutKeyText),
            )
        }
    val screenRoutes =
        tabs +
            (AppRoute.SETTINGS to stringResource(AppRoute.SETTINGS.title)) +
            shortcuts.filter { it.action == ShortcutAction.OPEN }.mapNotNull { row -> row.route?.let { it to row.label.resolve() } } +
            settingsIndex(QUICK_JUMP_SETTINGS)
                .filter { it.kind == SettingsResultKind.PAGE }
                .distinctBy { it.route }
                .mapNotNull { entry -> entry.route?.let { it to stringResource(entry.title) } }
    val screens =
        screenRoutes.distinctBy { it.first }.map { (route, title) ->
            QuickJumpItem(title, QuickJumpKind.SCREEN, QuickJumpTarget.Screen(route))
        }
    val accounts =
        ctx.shell.liveAccounts
            .filterNot { it.closed }
            .map { QuickJumpItem(it.name, QuickJumpKind.ACCOUNT, QuickJumpTarget.Account(it.id)) }
    val categories =
        ctx.mobileSession.categoryRecords.mapNotNull { record ->
            val body = record.recordBody()
            val hidden = body?.booleanValue(HIDDEN_FIELD) == true || body?.booleanValue(TOMBSTONE_FIELD) == true
            if (record.localDeleted || record.remoteDeleted || hidden) return@mapNotNull null
            val group = body?.stringValue(GROUP_FIELD) ?: body?.stringValue(CAT_GROUP_COLUMN) ?: body?.stringValue(GROUP_ID_COLUMN)
            record.recordName()?.let {
                QuickJumpItem(it, QuickJumpKind.CATEGORY, QuickJumpTarget.Category(record.recordId, group.orEmpty()))
            }
        }
    return commands + screens + accounts + categories
}

private fun ShellContext.runQuickJump(
    target: QuickJumpTarget,
    tabs: List<AppRoute>,
) {
    when (target) {
        is QuickJumpTarget.Command -> {
            runShortcut(target.shortcut, tabs)
        }

        is QuickJumpTarget.Screen -> {
            if (target.route in tabs || target.route == AppRoute.SETTINGS) {
                navigation.selectTab(target.route)
            } else if (route != target.route) {
                navigation.open(target.route)
            }
        }

        is QuickJumpTarget.Account -> {
            state.selectedAccountId = target.id
            navigation.open(AppRoute.ACCOUNT_DETAIL)
        }

        is QuickJumpTarget.Category -> {
            state.selectedCategoryGroupId = target.groupId
            state.selectedCategoryId = target.id
            navigation.open(AppRoute.CATEGORY_DETAIL)
        }
    }
}

/** The search field and its results: arrow keys move the highlight, Enter runs it and Escape closes. */
@Composable
internal fun QuickJumpPanel(
    visible: Boolean,
    items: List<QuickJumpItem>,
    onClose: () -> Unit,
    onRun: (QuickJumpItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableIntStateOf(0) }
    val results = remember(items, query) { quickJumpResults(items, query) }
    val listState = rememberLazyListState()
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(results) { selected = 0 }
    LaunchedEffect(selected, results) { listState.reveal(selected, reduceMotion) }
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = onClose,
        onDismissed = {
            query = ""
            selected = 0
        },
    ) {
        SearchSheetCard(
            stringResource(Res.string.quick_jump_title),
            onClose,
            field = {
                QuickJumpField(query, onQueryChange = { query = it }) { key ->
                    when (key) {
                        Key.DirectionDown -> selected = quickJumpMove(selected, 1, results.size)
                        Key.DirectionUp -> selected = quickJumpMove(selected, -1, results.size)
                        Key.Escape -> onClose()
                        else -> results.getOrNull(selected)?.let(onRun)
                    }
                }
            },
            frame = SearchSheetFrame(spacing = TandemSpacing.medium),
        ) {
            if (results.isEmpty()) {
                Text(
                    stringResource(Res.string.quick_jump_no_results),
                    Modifier.fillMaxWidth().padding(vertical = TandemSpacing.medium),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.body,
                )
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(results, key = { index, item -> "${item.kind}-${item.title}-$index" }) { index, item ->
                        QuickJumpRow(item, index == selected, showNames = query.isNotBlank()) { onRun(item) }
                    }
                }
            }
        }
    }
}

/** Scrolls just far enough to show the highlighted row, or straight to it when it's off screen. */
private suspend fun LazyListState.reveal(
    index: Int,
    reduceMotion: Boolean,
) {
    val info = layoutInfo
    val row = info.visibleItemsInfo.firstOrNull { it.index == index }
    val start = info.viewportStartOffset
    val end = info.viewportEndOffset
    val delta =
        when {
            row == null -> null
            row.offset < start -> (row.offset - start).toFloat()
            row.offset + row.size > end -> (row.offset + row.size - end).toFloat()
            else -> return
        }
    when {
        delta == null -> scrollToItem(index)
        reduceMotion -> scrollBy(delta)
        else -> animateScrollBy(delta)
    }
}

@Composable
private fun QuickJumpField(
    query: String,
    onQueryChange: (String) -> Unit,
    onKey: (Key) -> Unit,
) {
    val palette = tandemPalette
    val focusRequester = remember { FocusRequester() }
    val label = stringResource(Res.string.quick_jump_search)
    val state = rememberSyncedTextFieldState(query, onQueryChange)
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    SurfaceCard {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).padding(horizontal = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
            BasicTextField(
                state = state,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            val handled = event.key in QUICK_JUMP_KEYS
                            if (handled && event.type == KeyEventType.KeyDown) onKey(event.key)
                            handled
                        }.semantics { contentDescription = label },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                onKeyboardAction = {
                    val current = state.text.toString()
                    if (current != query) onQueryChange(current)
                    onKey(Key.Enter)
                },
                textStyle = TextStyle(color = palette.text, fontSize = TandemTypography.body, lineHeight = TandemTypography.bodyLineHeight),
                cursorBrush = SolidColor(palette.accent),
                decorator = { inner ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (state.text.isEmpty()) {
                            Text(
                                label,
                                color = palette.muted,
                                fontSize = TandemTypography.body,
                                lineHeight = TandemTypography.bodyLineHeight,
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

private val QUICK_JUMP_SETTINGS =
    SettingsSearchScope(watch = false, budget = true, recoveryKey = false, receipts = true, resetPersonalization = false)

private val QUICK_JUMP_KEYS = setOf(Key.DirectionDown, Key.DirectionUp, Key.Enter, Key.NumPadEnter, Key.Escape)

@Composable
internal fun QuickJumpRow(
    item: QuickJumpItem,
    highlighted: Boolean,
    showNames: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    val kind = stringResource(item.kind.label)
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .then(if (highlighted) Modifier.background(palette.accentSurface, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = highlighted }
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(
            item.kind.icon,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium),
            tint = if (highlighted) palette.accent else palette.muted,
        )
        Column(Modifier.weight(1f)) {
            val named = !showNames && (item.kind == QuickJumpKind.ACCOUNT || item.kind == QuickJumpKind.CATEGORY)
            Text(if (named) maskedName(item.title) else item.title, color = palette.text, fontSize = TandemTypography.body)
            Text(kind, color = palette.muted, fontSize = TandemTypography.caption)
        }
        item.keys.forEach { KeyCap(it) }
    }
}

private val QuickJumpKind.label: StringResource
    get() =
        when (this) {
            QuickJumpKind.COMMAND -> Res.string.quick_jump_kind_command
            QuickJumpKind.SCREEN -> Res.string.quick_jump_kind_screen
            QuickJumpKind.ACCOUNT -> Res.string.quick_jump_kind_account
            QuickJumpKind.CATEGORY -> Res.string.quick_jump_kind_category
        }

private val QuickJumpKind.icon: ImageVector
    get() =
        when (this) {
            QuickJumpKind.COMMAND -> Lucide.Command
            QuickJumpKind.SCREEN -> Lucide.Compass
            QuickJumpKind.ACCOUNT -> ConceptIcons.account
            QuickJumpKind.CATEGORY -> ConceptIcons.category
        }
