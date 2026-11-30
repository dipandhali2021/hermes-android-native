package com.dipandhali.hermesnative.ui.files

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * The three hosts the workspace file explorer can be wrapped in, chosen in
 * Settings. The explorer's own screen is host-agnostic: it carries its own top
 * bar and its back arrow calls the host's `onDismiss`, so the same content works
 * whether it is a sheet, a drawer, or a page.
 *
 * Every host paints the same background as the screen itself, so the container
 * never shows through as a second shade behind the content — the explorer reads
 * as one surface that the sheet or drawer happens to reveal.
 *
 * [content] is handed a flag telling it whether to apply the window's safe-drawing
 * insets: true as a page, false inside a sheet or drawer that already accounts
 * for them, where a second inset would leave a band above the top bar.
 */
@Composable
fun ExplorerHost(
    presentation: ExplorerPresentation,
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    when (presentation) {
        ExplorerPresentation.SHEET -> ExplorerSheetHost(onDismiss, content)
        ExplorerPresentation.SIDE -> ExplorerSideHost(onDismiss, content)
        ExplorerPresentation.PAGE -> content(true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerSheetHost(
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    // Expanded, not partially: the explorer is a full browsing surface, and a
    // half-height sheet would clip the file list for no reason. The container
    // colour matches the screen's own background so the sheet edge is not a
    // lighter band above the content.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content(false)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerSideHost(
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // The caller only mounts this host while the explorer is open, so it opens on
    // composition. Crucially the dismiss listener must not fire for the *initial*
    // Closed state — that fired `onDismiss` before the open animation began and
    // unmounted the drawer immediately, which is why it appeared not to open.
    // A one-shot flag records that the open has begun, so only a close *after*
    // that dismisses.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(drawerState) {
        drawerState.open()
        opened = true
    }
    val isOpen = drawerState.isOpen
    LaunchedEffect(isOpen, opened) {
        if (opened && !isOpen) onDismiss()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.92f),
                drawerContainerColor = MaterialTheme.colorScheme.background,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    content(false)
                }
            }
        },
    ) {
        // The real screen is composed beneath; a plain surface is the correct
        // filler for the overlay layer rather than a second copy of anything.
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {}
    }
}
