package com.dipandhali.hermesnative.ui.files

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/**
 * The three hosts the workspace file explorer can be wrapped in, chosen in
 * Settings. The explorer's own screen is host-agnostic: it carries its own
 * top bar and its back arrow calls the host's `onDismiss`, so the same content
 * works whether it is a sheet, a drawer, or a page.
 */
@Composable
fun ExplorerHost(
    presentation: ExplorerPresentation,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (presentation) {
        ExplorerPresentation.SHEET -> ExplorerSheetHost(onDismiss, content)
        ExplorerPresentation.SIDE -> ExplorerSideHost(onDismiss, content)
        ExplorerPresentation.PAGE -> content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerSheetHost(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerSideHost(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val drawerState = androidx.compose.material3.rememberDrawerState(
        androidx.compose.material3.DrawerValue.Closed,
    )
    // The caller only mounts this host while the explorer is open, so it opens on
    // composition; a close by swipe, scrim tap, or back is what tells the caller
    // to unmount. The screen's own back arrow routes through the same `onDismiss`.
    LaunchedEffect(drawerState) { drawerState.open() }
    LaunchedEffect(drawerState.currentValue) {
        if (drawerState.currentValue == androidx.compose.material3.DrawerValue.Closed) {
            onDismiss()
        }
    }

    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            androidx.compose.material3.ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.95f),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
            ) {
                content()
            }
        },
    ) {
        // The real screen is composed beneath; a plain surface is the correct
        // filler for the overlay layer rather than a second copy of anything.
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {}
    }
}
