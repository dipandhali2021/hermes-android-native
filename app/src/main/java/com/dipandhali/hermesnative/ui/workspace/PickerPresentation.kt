package com.dipandhali.hermesnative.ui.workspace

/**
 * How a workspace (and file) picker opens.
 *
 * One preference governs every entry point — home top bar, chat top bar, and the
 * Spaces panel — so the app behaves the same wherever the picker is summoned.
 * The picker body is presentation-agnostic; each of these is a host that wraps
 * the same content.
 */
enum class PickerPresentation(val label: String, val hint: String) {
    /** A modal bottom sheet filling most of the screen. */
    SHEET("Bottom sheet", "Slides up over the screen"),

    /** A sheet anchored to the trailing edge, full height. */
    SIDE("Side sheet", "Slides in from the side"),

    /** A full screen of its own, with a back arrow. */
    PAGE("Full page", "Opens as its own screen"),
}

/** Unknown or absent values fall back to the sheet, the lightest default. */
fun decodePickerPresentation(name: String?): PickerPresentation =
    PickerPresentation.entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        ?: PickerPresentation.SHEET
