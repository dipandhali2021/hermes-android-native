package com.dipandhali.hermesnative.ui.panels

/** Which panel is being shown. Drives both the loader and the screen's title. */
enum class PanelKind(val title: String) {
    SKILLS("Skills"),
    TASKS("Tasks"),
    KANBAN("Kanban"),
    MEMORY("Memory"),
    SPACES("Spaces"),
    PROFILES("Agent profiles"),
    TODOS("Current task list"),
    INSIGHTS("Insights"),
    LOGS("Logs"),
}
