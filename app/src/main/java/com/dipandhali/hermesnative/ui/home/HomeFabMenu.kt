package com.dipandhali.hermesnative.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewKanban
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.ui.components.FabMenu
import com.dipandhali.hermesnative.ui.components.FabMenuAction
import com.dipandhali.hermesnative.ui.panels.PanelKind

private val FAB_SIZE = 56.dp
private val FAB_END_PADDING = 16.dp
private val CHIP_GAP = 8.dp
private val CHIP_SIZE = 48.dp
private val ROW_HEIGHT = 56.dp

/**
 * The unpin badge. A circle this size straddling the chip's top-right corner
 * reads like an app's notification dot; 20dp keeps a 48dp chip's whole glyph
 * tappable. It is not a Motion token because it is a dimension, not a duration.
 */
private val REMOVE_BADGE_SIZE = 20.dp
private val REMOVE_GLYPH_SIZE = 14.dp

private val PANEL_MENU_ORDER = listOf(
    PanelKind.TASKS to Icons.Rounded.CalendarMonth,
    PanelKind.KANBAN to Icons.Rounded.ViewKanban,
    PanelKind.SKILLS to Icons.Rounded.Psychology,
    PanelKind.MEMORY to Icons.Rounded.Dashboard,
    PanelKind.SPACES to Icons.Rounded.Folder,
    PanelKind.PROFILES to Icons.Rounded.Person,
    PanelKind.TODOS to Icons.Rounded.Checklist,
    PanelKind.INSIGHTS to Icons.Rounded.Insights,
    PanelKind.LOGS to Icons.Rounded.Terminal,
)

@Composable
fun HomeFabMenu(
    pinned: List<PanelKind>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onTogglePin: (PanelKind) -> Unit,
    onOpenPanel: (PanelKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        // Tapping anywhere that is not a chip leaves edit mode. Declared first
        // so the chips and the FAB menu sit above it and keep their own taps —
        // a full-size sibling added later would swallow every chip tap.
        if (editing) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onEditingChange(false) },
                    ),
            )
        }
        PinnedPanelRow(
            pinned = pinned,
            editing = editing,
            onOpen = onOpenPanel,
            onStartEditing = { onEditingChange(true) },
            onUnpin = { kind ->
                onEditingChange(false)
                onTogglePin(kind)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FAB_END_PADDING + FAB_SIZE + CHIP_GAP, bottom = 8.dp)
                .height(ROW_HEIGHT),
        )
        FabMenu(
            actions = PANEL_MENU_ORDER.map { (kind, icon) ->
                FabMenuAction(
                    label = kind.title,
                    icon = icon,
                    pinned = kind in pinned,
                    // A tap opens the destination; a hold pins it. Tapping used
                    // to pin, which meant you could not visit a panel from here
                    // without leaving a shortcut behind.
                    onClick = { onOpenPanel(kind) },
                    onLongClick = { onTogglePin(kind) },
                )
            },
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            header = "Tap to open · hold to pin",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FAB_END_PADDING, bottom = 8.dp),
        )
    }
}

@Composable
private fun PinnedPanelRow(
    pinned: List<PanelKind>,
    editing: Boolean,
    onOpen: (PanelKind) -> Unit,
    onStartEditing: () -> Unit,
    onUnpin: (PanelKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pinned.isEmpty()) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CHIP_GAP),
    ) {
        pinned.forEach { kind ->
            key(kind) {
                PinnedPanelChip(
                    kind = kind,
                    editing = editing,
                    onOpen = { onOpen(kind) },
                    onStartEditing = onStartEditing,
                    onUnpin = { onUnpin(kind) },
                )
            }
        }
    }
}

@Composable
private fun PinnedPanelChip(
    kind: PanelKind,
    editing: Boolean,
    onOpen: () -> Unit,
    onStartEditing: () -> Unit,
    onUnpin: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    Box(
        modifier = Modifier
            .chipAppear(shown = shown)
            .size(CHIP_SIZE)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = MaterialTheme.colorScheme.onSecondaryContainer),
                enabled = true,
                role = Role.Button,
                onClickLabel = if (editing) "Unpin ${kind.title}" else "Open ${kind.title}",
                onLongClickLabel = if (editing) null else "Unpin ${kind.title}",
                // Edit mode makes the whole chip the unpin target; the × is a
                // hint of what a tap on the chip does, not the only hit area.
                onClick = { if (editing) onUnpin() else onOpen() },
                onLongClick = if (editing) null else onStartEditing,
            )
            .semantics {
                contentDescription = kind.title
                // Pin never exposed a plain long-press to TalkBack; the action
                // is what assistive tech can actually reach, and it is the same
                // affordance either way.
                customActions = listOf(
                    CustomAccessibilityAction("Unpin ${kind.title}") {
                        onUnpin()
                        true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.size(CHIP_SIZE),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = panelIcon(kind),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (editing) {
            // Decorative: the chip itself owns the unpin tap, so this badge must
            // not steal or duplicate it. Merging into the chip's node keeps
            // TalkBack reading one control.
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = REMOVE_BADGE_OVERHANG, y = -REMOVE_BADGE_OVERHANG)
                    .size(REMOVE_BADGE_SIZE)
                    .clearAndSetSemantics {},
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(REMOVE_GLYPH_SIZE),
                    )
                }
            }
        }
    }
}

/** Fade-scale entrance for a chip. */
private fun Modifier.chipAppear(shown: Boolean): Modifier =
    graphicsLayer {
        alpha = if (shown) 1f else 0f
        scaleX = if (shown) 1f else 0.6f
        scaleY = if (shown) 1f else 0.6f
        transformOrigin = TransformOrigin(1f, 1f)
    }

private val REMOVE_BADGE_OVERHANG = 6.dp

private fun panelIcon(kind: PanelKind): ImageVector = when (kind) {
    PanelKind.TASKS -> Icons.Rounded.CalendarMonth
    PanelKind.KANBAN -> Icons.Rounded.ViewKanban
    PanelKind.SKILLS -> Icons.Rounded.Psychology
    PanelKind.MEMORY -> Icons.Rounded.Dashboard
    PanelKind.SPACES -> Icons.Rounded.Folder
    PanelKind.PROFILES -> Icons.Rounded.Person
    PanelKind.TODOS -> Icons.Rounded.Checklist
    PanelKind.INSIGHTS -> Icons.Rounded.Insights
    PanelKind.LOGS -> Icons.Rounded.Terminal
}
