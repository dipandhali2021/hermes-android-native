package com.dipandhali.hermesnative.ui.files

/**
 * How the workspace file explorer opens.
 *
 * One preference governs the explorer wherever it is summoned — from a chat's
 * top bar, from home, or from Spaces — so it behaves the same at every entry
 * point. The explorer's content is presentation-agnostic; each of these is a
 * host that wraps the same screen.
 *
 * The default is the full page: the explorer is a browsing surface with a
 * breadcrumb trail and per-entry actions, and it is the shape the app already
 * shipped before this choice existed, so nobody's habit breaks by default.
 */
enum class ExplorerPresentation(val label: String, val hint: String) {
    /** A modal bottom sheet filling most of the screen. */
    SHEET("Bottom sheet", "Slides up over the screen"),

    /** A sheet anchored to the trailing edge, full height. */
    SIDE("Side sheet", "Slides in from the side"),

    /** A full screen of its own, with a back arrow. */
    PAGE("Full page", "Opens as its own screen"),
}

/** Unknown or absent values fall back to the full page, the app's original shape. */
fun decodeExplorerPresentation(name: String?): ExplorerPresentation =
    ExplorerPresentation.entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        ?: ExplorerPresentation.PAGE
