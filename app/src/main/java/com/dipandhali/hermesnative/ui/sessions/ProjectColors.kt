package com.dipandhali.hermesnative.ui.sessions

/**
 * The WebUI's project palette, in its order.
 *
 * New projects take a colour by rotation — `palette[projectCount % size]` — so
 * two projects created in a row never share one until the palette wraps. This
 * mirrors `PROJECT_COLORS` in the WebUI's `sessions.js`; the hex values are the
 * server's own vocabulary and must not be reordered or recoloured, or a project
 * created here would not match the chip the WebUI draws for it.
 */
val ProjectColors: List<String> = listOf(
    "#7cb9ff",
    "#f5c542",
    "#e94560",
    "#50c878",
    "#c084fc",
    "#fb923c",
    "#67e8f9",
    "#f472b6",
)

/**
 * The colour a project created when [existingCount] projects already exist
 * should take. Deterministic and rotation-based, exactly as the WebUI does it.
 */
fun nextProjectColor(existingCount: Int): String =
    ProjectColors[existingCount.mod(ProjectColors.size)]
