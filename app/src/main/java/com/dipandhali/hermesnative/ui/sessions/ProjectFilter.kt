package com.dipandhali.hermesnative.ui.sessions

import com.dipandhali.hermesnative.core.model.SessionRow

/**
 * The project grouping the All Sessions list is filtered to, mirroring the
 * WebUI's project chip bar (`All` · `Unassigned` · one chip per project).
 */
sealed interface ProjectFilter {
    fun matches(row: SessionRow): Boolean

    /** No project restriction. */
    data object All : ProjectFilter {
        override fun matches(row: SessionRow) = true
    }

    /** Rows the server left without a project (absent or blank id). */
    data object Unassigned : ProjectFilter {
        override fun matches(row: SessionRow) = row.projectId.isNullOrBlank()
    }

    /** One project's rows. */
    data class Project(val projectId: String) : ProjectFilter {
        override fun matches(row: SessionRow) = row.projectId == projectId
    }
}

/**
 * Maps a stored selection to a filter. `null` is "All"; an empty string is the
 * Unassigned sentinel the sheet writes; anything else is a project id.
 */
fun projectFilterFor(selected: String?): ProjectFilter = when {
    selected == null -> ProjectFilter.All
    selected.isEmpty() -> ProjectFilter.Unassigned
    else -> ProjectFilter.Project(selected)
}

/**
 * The colour hex the project filter button should tint by, or null when the
 * filter is not a specific project (All / Unassigned have no colour of their
 * own). Kept pure and here rather than in the composable so the rule — "only a
 * real project tints the control" — is unit-testable.
 */
fun projectFilterColor(
    filter: ProjectFilter,
    projects: List<com.dipandhali.hermesnative.core.model.ProjectDto>,
): String? {
    if (filter !is ProjectFilter.Project) return null
    return projects.firstOrNull { it.projectId == filter.projectId }?.color
}
