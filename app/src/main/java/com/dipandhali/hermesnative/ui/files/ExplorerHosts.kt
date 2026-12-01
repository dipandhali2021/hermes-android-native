package com.dipandhali.hermesnative.ui.files

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.ui.theme.HermesMotion

/**
 * The explorer as a floating surface over the screen that opened it, for the two
 * overlay presentations. The full page is not here — it is a destination, and the
 * caller navigates to it — because a page *replaces* the screen while a sheet and
 * a drawer sit on top of it.
 *
 * That distinction is the whole point: mounted inside the opening screen's own
 * layout, the scrim darkens that screen and the panel slides over it. Pushed as a
 * route it would have nothing behind it but its own background, which is exactly
 * the "looks like a new page" bug this replaces.
 *
 * [visible] drives the enter and exit animation, so the caller keeps this mounted
 * and flips the flag rather than mounting and unmounting.
 */
@Composable
fun ExplorerOverlay(
    presentation: ExplorerPresentation,
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    when (presentation) {
        ExplorerPresentation.SHEET -> SheetOverlay(visible, onDismiss, content)
        ExplorerPresentation.SIDE -> SideOverlay(visible, onDismiss, content)
        // A page is a route, not an overlay; the caller handles it by navigating.
        ExplorerPresentation.PAGE -> Unit
    }
}

/** True when the presentation floats over the screen rather than replacing it. */
fun ExplorerPresentation.isOverlay(): Boolean = this != ExplorerPresentation.PAGE

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    if (!visible) return

    // The sheet fills most of the height but stops short of the top, so the
    // screen underneath stays visible above it and the sheet reads as raised over
    // that screen rather than as a page in its own right. The fraction is the
    // screen height, taken from the window, because the sheet's own column is
    // unbounded and would otherwise wrap to the content.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(screenHeight * 0.92f)
                // The sheet is anchored to the bottom; only the status bar needs
                // clearing at the top of this box.
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            content(false)
        }
    }
}

/**
 * The trailing-edge sheet.
 *
 * Built by hand rather than with `ModalNavigationDrawer`, which in material3
 * 1.4.0 only opens from the leading edge — it has no direction parameter, and the
 * scrim-plus-slide it draws is the whole behaviour wanted. Doing it here gets the
 * right edge the user asked for and keeps the motion on the shared springs.
 */
@Composable
private fun SideOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (applyWindowInsets: Boolean) -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim: dims the screen behind and swallows taps, so a tap outside the
        // sheet is what dismisses it. Rendered only with the sheet, so the screen
        // underneath is fully interactive whenever the explorer is closed.
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = HermesMotion.effects()),
            exit = fadeOut(animationSpec = HermesMotion.effects()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClickLabel = "Close files",
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(
                animationSpec = HermesMotion.spatial(),
                // Starts fully off the right edge: the panel's own width is not
                // known here, so it slides from beyond the full screen width.
                initialOffsetX = { full -> full },
            ),
            exit = slideOutHorizontally(
                animationSpec = HermesMotion.spatial(),
                targetOffsetX = { full -> full },
            ),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.92f)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                content(false)
            }
        }
    }
}
