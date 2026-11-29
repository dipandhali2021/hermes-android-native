package com.dipandhali.hermesnative.ui.panels.scheduled

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.ui.theme.HermesMotion

/**
 * The Tasks panel: scheduled jobs with create, edit, run, pause and history.
 *
 * The layout follows the app's list conventions — one full-width surface per job,
 * a quiet metadata line, and a single overflow menu — rather than the WebUI's
 * three-pane split, which has no phone equivalent. Everything the WebUI exposes
 * is reachable: each row's ten actions are in the menu, the detail sheet carries
 * the full job and its run history, and the FAB opens the preset-first form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledJobsScreen(
    onBack: () -> Unit,
    viewModel: ScheduledJobsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<String?>(null) }
    var showPaused by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.load() }

    val toast = state.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            snackbar.showSnackbar(toast)
            viewModel.consumeToast()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Scheduled jobs") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.load(force = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openForm() },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New task") },
            )
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            PullToRefreshBox(
                isRefreshing = state.isLoading && state.jobs.isNotEmpty(),
                onRefresh = { viewModel.load(force = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.jobs.isEmpty() -> ScrollingState { Loading() }
                    state.error != null -> ScrollingState {
                        EmptyState(
                            title = "Couldn't load tasks",
                            reason = state.error!!,
                            retry = { viewModel.load(force = true) },
                        )
                    }
                    state.unavailable != null -> ScrollingState {
                        EmptyState(
                            title = "Tasks unavailable",
                            reason = state.unavailable!!,
                            retry = null,
                        )
                    }
                    state.jobs.isEmpty() -> ScrollingState {
                        EmptyState(
                            title = "No scheduled jobs",
                            reason = "Nothing is scheduled yet. Tap New task to create one.",
                            retry = null,
                        )
                    }
                    else -> {
                        val (active, paused) = partitionPaused(state.jobs)
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                            // Everything inside a group sits a hairline apart; the
                            // blank `spacer` items between sections are what keep the
                            // groups themselves apart.
                            verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
                        ) {
                            itemsIndexed(active, key = { _, job -> job.rowKey() }) { index, job ->
                                JobRow(
                                    job = job,
                                    corner = segmentCornerFor(index, active.size),
                                    menuFor = menuFor,
                                    onMenuFor = { m -> menuFor = m },
                                    viewModel = viewModel,
                                    context = context,
                                )
                            }

                            if (paused.isNotEmpty()) {
                                item(key = "paused-gap") { GroupSpacer() }
                                item(key = "paused-header") {
                                    PausedHeader(
                                        count = paused.size,
                                        expanded = showPaused,
                                        onToggle = { showPaused = !showPaused },
                                    )
                                }
                                if (showPaused) {
                                    itemsIndexed(paused, key = { _, job -> job.rowKey() }) { index, job ->
                                        JobRow(
                                            job = job,
                                            corner = segmentCornerFor(index, paused.size),
                                            menuFor = menuFor,
                                            onMenuFor = { m -> menuFor = m },
                                            viewModel = viewModel,
                                            context = context,
                                        )
                                    }
                                }
                            }

                            if (state.otherProfileCount > 0 || state.allProfiles) {
                                item(key = "profiles-gap") { GroupSpacer() }
                                item(key = "profiles-toggle") {
                                    OtherProfilesToggle(
                                        shown = state.allProfiles,
                                        count = state.otherProfileCount,
                                        onToggle = viewModel::toggleAllProfiles,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Detail is a sheet so the list stays one tap away, matching the app's
    // project/panel sheets rather than a second full screen.
    state.detail?.let { job ->
        JobDetailSheet(
            job = job,
            history = state.history,
            historyTotal = state.historyTotal,
            isHistoryLoading = state.isHistoryLoading,
            running = state.running,
            runningElapsed = state.runningElapsed,
            runDetail = state.runDetail,
            isRunLoading = state.isRunLoading,
            onDismiss = viewModel::closeDetail,
            onLoadMore = viewModel::loadMoreHistory,
            onOpenRun = viewModel::openRun,
            onCloseRun = viewModel::closeRun,
            onRun = { viewModel.run(job) },
            onToggleRunning = { viewModel.toggleRunning(job) },
            onEdit = { viewModel.closeDetail(); viewModel.openForm(job) },
            onDuplicate = { viewModel.closeDetail(); viewModel.duplicate(job) },
            onDelete = { viewModel.delete(job) },
        )
    }

    if (state.formOpen) {
        val draft = state.formDraft
        if (draft != null) {
            JobFormSheet(
                editing = state.formJob,
                initial = remember(state.formSession) { draft },
                loading = state.formLoading,
                saving = state.formSaving,
                error = state.formError,
                deliverOptions = state.deliverOptions,
                profiles = state.profiles,
                modelGroups = state.modelGroups,
                skills = state.skills,
                onDismiss = viewModel::closeForm,
                onSave = viewModel::saveForm,
            )
        }
    }
}

@Composable
private fun JobRow(
    job: CronJobDto,
    corner: SegmentCorner,
    menuFor: String?,
    onMenuFor: (String?) -> Unit,
    viewModel: ScheduledJobsViewModel,
    context: Context,
) {
    ScheduledJobCard(
        job = job,
        corner = corner,
        menuOpen = menuFor != null && menuFor == job.id,
        onMenuOpenChange = { open -> onMenuFor(if (open) job.id else null) },
        onOpen = {
            onMenuFor(null)
            viewModel.selected(job)
        },
        onToggleRunning = {
            onMenuFor(null)
            viewModel.toggleRunning(job)
        },
        onRun = { onMenuFor(null); viewModel.run(job) },
        onEdit = { onMenuFor(null); viewModel.openForm(job) },
        onDuplicate = { onMenuFor(null); viewModel.duplicate(job) },
        onDelete = { onMenuFor(null); viewModel.delete(job) },
        onCopyId = {
            onMenuFor(null)
            copyToClipboard(context, job.id.orEmpty(), "Job ID copied")
        },
        onCopyDiagnostics = {
            onMenuFor(null)
            copyToClipboard(context, job.diagnosticsJson(), "Diagnostics copied")
        },
    )
}

/** The blank space that separates one group of rows from the next. */
@Composable
private fun GroupSpacer() {
    Spacer(Modifier.height(12.dp))
}

/** The collapsed section header that keeps paused jobs out of the way. */
@Composable
private fun PausedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = HermesMotion.spatialFast(),
        label = "paused-chevron",
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Paused ($count)",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                modifier = Modifier.size(20.dp).rotate(rotation),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Show N from other profiles" / "Show active profile only". */
@Composable
private fun OtherProfilesToggle(shown: Boolean, count: Int, onToggle: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (shown) {
                "Show active profile only"
            } else {
                "Show $count from other profiles"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun ScheduledJobCard(
    job: CronJobDto,
    corner: SegmentCorner,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onToggleRunning: () -> Unit,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onCopyId: () -> Unit,
    onCopyDiagnostics: () -> Unit,
) {
    val status = cronStatusOf(job)
    val resumable = job.canResume()
    val live = job.isLive()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = segmentShape(corner),
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = job.label,
                    style = MaterialTheme.typography.titleSmall,
                    // Two lines rather than an ellipsis. A job's name is how you
                    // tell it apart from the others, and "weather in Kitakyushu
                    // weekday…" hides exactly the distinguishing half. The row
                    // grows to fit instead of cutting the name off.
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = job.scheduleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val secondary = job.runMetaLine(status)
                if (secondary != null) {
                    Text(
                        text = secondary,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == CronStatus.ERROR || status == CronStatus.NEEDS_ATTENTION) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // The alert marker stays outside the switch on purpose: the switch
            // answers "running or not", and a broken job can be running, so its
            // problem needs a mark the switch position cannot carry.
            if (job.hasAlert()) {
                AlertBadge(status) { onOpen() }
            }

            if (!job.readOnly) {
                LiveSwitch(live = live, onToggle = onToggleRunning)

                Box {
                    IconButton(onClick = { onMenuOpenChange(true) }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                        JobMenuItem("Run now", Icons.Rounded.PlayArrow, onRun)
                        JobMenuItem(
                            if (resumable) "Resume" else "Pause",
                            if (resumable) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            onToggleRunning,
                        )
                        JobMenuItem("Edit", Icons.Rounded.Edit, onEdit)
                        JobMenuItem("Duplicate", Icons.Rounded.ContentCopy, onDuplicate)
                        JobMenuItem("Copy ID", Icons.Rounded.Tag, onCopyId)
                        JobMenuItem("Copy diagnostics", Icons.Rounded.Description, onCopyDiagnostics)
                        JobMenuItem("Delete", Icons.Rounded.Delete, onDelete, destructive = true)
                    }
                }
            }
        }
    }
}

/**
 * The running-state control: an icon-only switch, play for live and pause for
 * paused.
 *
 * It replaces a bare play/pause icon button and the status dot that sat beside the
 * job name. Those were two marks for two halves of one idea, and the dot in
 * particular said nothing at a glance — a blue-grey speck does not read as "this
 * is running". A switch is a control you can act on *and* read: the track's colour
 * and the thumb's side carry the state, and the icon on the thumb names it, which
 * is what the user asked for over text labels.
 *
 * The thumb's colour is the state's `on-` partner rather than a fixed white, so it
 * stays legible on both the on- and off-track in either scheme.
 */
@Composable
private fun LiveSwitch(live: Boolean, onToggle: () -> Unit) {
    val container = if (live) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val onContainer = if (live) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = container,
        contentColor = onContainer,
        shape = CircleShape,
        onClick = onToggle,
        modifier = Modifier.size(width = 52.dp, height = 32.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            // The thumb slides to the side it is on, so the switch reads as a
            // switch and not as a button that happens to have an icon.
            horizontalArrangement = if (live) Arrangement.End else Arrangement.Start,
        ) {
            Surface(
                color = onContainer,
                contentColor = container,
                shape = CircleShape,
                modifier = Modifier.size(24.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (live) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (live) "Live — tap to pause" else "Paused — tap to resume",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * The error/attention marker, as a small badge in the danger colour.
 *
 * A distinct icon rather than the coloured dot it replaces: a dot needs its colour
 * to be decoded and its colour was the only information in it, so on a monochrome
 * or low-vision reading there was nothing left. A triangle-with-bang says "this
 * needs you" on its own, and the container gives the colour somewhere to live.
 */
@Composable
private fun AlertBadge(status: CronStatus, onClick: () -> Unit) {
    val container = if (status == CronStatus.ERROR) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val content = if (status == CronStatus.ERROR) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(
        color = container,
        contentColor = content,
        shape = CircleShape,
        onClick = onClick,
        modifier = Modifier.size(32.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = status.label(),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun JobMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = if (destructive) MaterialTheme.colorScheme.error else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (destructive) MaterialTheme.colorScheme.error else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        onClick = onClick,
    )
}

/**
 * Wraps a full-size state in a scroll container so pull-to-refresh has a nested
 * scroll to connect to. `PullToRefreshBox` is a nested-scroll consumer, and a
 * non-scrollable child means the gesture never reaches it — the empty and error
 * screens would silently ignore a pull.
 */
@Composable
private fun ScrollingState(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 480.dp)) { content() }
    }
}

/** A stable LazyColumn key even for a malformed job with no id. */
/**
 * A stable LazyColumn key. With `all_profiles` on, the same job id can appear
 * under two profiles, so the key folds in the owner — matching the WebUI's
 * `(owner_profile, id)`. An id-less row falls back to identity.
 */
private fun CronJobDto.rowKey(): String = id?.let { "$it@${ownerProfile.orEmpty()}" } ?: "job-${hashCode()}"

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyState(title: String, reason: String, retry: (() -> Unit)?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = when {
                    retry != null -> Icons.Rounded.ErrorOutline
                    title.startsWith("Tasks") -> Icons.Rounded.CalendarMonth
                    else -> Icons.Rounded.Inbox
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (retry != null) {
                androidx.compose.material3.TextButton(onClick = retry) { Text("Try again") }
            }
        }
    }
}

/** The one quiet metadata line under the schedule. */
private fun CronJobDto.runMetaLine(status: CronStatus): String? {
    if (readOnly) return "Read-only · ${ownerProfile ?: "another profile"}"
    if (status == CronStatus.ERROR && !lastError.isNullOrBlank()) return lastError
    if (status == CronStatus.PAUSED && !pausedReason.isNullOrBlank()) return pausedReason
    nextRunAt?.takeIf { it.isNotBlank() }?.let { return "Next run: ${it.shortStamp()}" }
    lastRunAt?.takeIf { it.isNotBlank() }?.let { return "Last run: ${it.shortStamp()}" }
    return repeat?.let { r ->
        when (r.times) {
            null -> "Repeats forever"
            1 -> "Runs once"
            else -> "${r.completed} of ${r.times} runs"
        }
    }
}

/**
 * A compact timestamp. The server sends ISO-8601; the full string is long and the
 * list only needs enough to orient. Anything unparseable is shown as-is rather
 * than dropped, so an unexpected format is visible instead of invisible.
 */
internal fun String.shortStamp(): String {
    val t = indexOf('T')
    if (t <= 0) return this
    val date = substring(0, t)
    val time = substring(t + 1).take(5)
    return "$date $time"
}

private fun CronJobDto.diagnosticsJson(): String = buildString {
    appendLine("{")
    appendLine("  \"id\": ${id.json()}")
    appendLine("  \"name\": ${name.json()}")
    appendLine("  \"schedule\": ${schedule?.expressionText.json()}")
    appendLine("  \"schedule_display\": ${scheduleDisplay.json()}")
    appendLine("  \"enabled\": $enabled")
    appendLine("  \"state\": ${state.json()}")
    appendLine("  \"next_run_at\": ${nextRunAt.json()}")
    appendLine("  \"last_run_at\": ${lastRunAt.json()}")
    appendLine("  \"last_status\": ${lastStatus.json()}")
    appendLine("  \"last_error\": ${lastError.json()}")
    appendLine("  \"last_delivery_error\": ${lastDeliveryError.json()}")
    appendLine("  \"deliver\": ${deliver.json()}")
    appendLine("  \"repeat\": ${repeat?.let { "{\"times\":${it.times},\"completed\":${it.completed}}" }}")
    append("}")
}

private fun String?.json(): String = this?.let { "\"${it.replace("\\", "\\\\").replace("\"", "\\\"")}\"" } ?: "null"

private fun copyToClipboard(context: Context, text: String, message: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Hermes task", text))
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}
