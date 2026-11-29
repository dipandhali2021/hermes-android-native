package com.dipandhali.hermesnative.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewKanban
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.ui.components.FabMenu
import com.dipandhali.hermesnative.ui.components.FabMenuAction
import com.dipandhali.hermesnative.ui.panels.PanelKind
import com.dipandhali.hermesnative.ui.theme.HermesMotion

private val FAB_SIZE = 56.dp
private val FAB_END_PADDING = 16.dp
private val CHIP_GAP = 8.dp
private val CHIP_SIZE = 48.dp
private val ROW_HEIGHT = 56.dp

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
    onTogglePin: (PanelKind) -> Unit,
    onOpenPanel: (PanelKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        PinnedPanelRow(
            pinned = pinned,
            onOpen = onOpenPanel,
            onUnpin = onTogglePin,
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
                    onClick = { onTogglePin(kind) },
                )
            },
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            header = "Pin a destination",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FAB_END_PADDING, bottom = 8.dp),
        )
    }
}

@Composable
private fun PinnedPanelRow(
    pinned: List<PanelKind>,
    onOpen: (PanelKind) -> Unit,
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
                    onOpen = { onOpen(kind) },
                    onUnpin = { onUnpin(kind) },
                )
            }
        }
    }
}

@Composable
private fun PinnedPanelChip(
    kind: PanelKind,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    AnimatedVisibility(
        visible = shown,
        enter = scaleIn(
            animationSpec = HermesMotion.spatialFast(),
            transformOrigin = TransformOrigin(1f, 1f),
        ) + fadeIn(),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(CHIP_SIZE)
                    .shadow(2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = MaterialTheme.colorScheme.onSecondaryContainer),
                        role = Role.Button,
                        onClickLabel = "Open ${kind.title}",
                        onLongClickLabel = "Unpin ${kind.title}",
                        onClick = onOpen,
                        onLongClick = { menuOpen = true },
                    )
                    .semantics {
                        contentDescription = kind.title
                        customActions = listOf(
                            CustomAccessibilityAction("Unpin ${kind.title}") {
                                onUnpin()
                                true
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = panelIcon(kind),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Unpin") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onUnpin()
                    },
                )
            }
        }
    }
}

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
