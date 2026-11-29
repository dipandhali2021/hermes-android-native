package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Note
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.CronRunDetailResponse
import com.dipandhali.hermesnative.core.model.CronRunDto
import com.dipandhali.hermesnative.core.model.CronRunUsageDto
import com.dipandhali.hermesnative.ui.theme.HermesCustomShapes
import com.dipandhali.hermesnative.ui.theme.HermesCustomShapes.BadgeShape

/**
 * The full job, its controls, and its run history.
 *
 * A bottom sheet rather than a second screen: the detail is a read-mostly view
 * that always returns to the same list, and a sheet keeps that list one gesture
 * away. Long content (a prompt, a history) scrolls inside the sheet.
 *
 * The layout is deliberately not one flat table. A cron job carries a dozen
 * facts of very different weight, and a uniform label/value grid gives them all
 * the same emphasis, which is what made it read as clutter. So it is tiered:
 * an identity header, then the actions, then the facts grouped by what they are
 * about, each fact an M3 [ListItem] with real padding and typography rather than
 * a 90dp label column. Whatever a row would only repeat — the raw expression
 * shown twice, "Enabled: Yes" beside a Paused pill — is dropped rather than
 * restated.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JobDetailSheet(
    job: CronJobDto,
    history: List<CronRunDto>,
    historyTotal: Int,
    isHistoryLoading: Boolean,
    running: Boolean,
    runningElapsed: Double,
    runDetail: CronRunDetailResponse?,
    isRunLoading: Boolean,
    onDismiss: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenRun: (CronRunDto) -> Unit,
    onCloseRun: () -> Unit,
    onRun: () -> Unit,
    onToggleRunning: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val status = cronStatusOf(job)
    val resumable = job.canResume()
    var confirmDelete by remember { mutableStateOf(false) }

    // The sheet sits on a darker surface than its cards. A bottom sheet defaults
    // to `surface`, and this palette's `surfaceContainerLow` is only 1.04:1
    // against it in light mode — near-white on near-white — so the fact rows read
    // as bare text rather than as cards. Tinting the sheet down one step gives the
    // rows a ground to sit on.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // The identity of the job stays put while its details scroll under it.
            // Opening a task is usually to read one fact — the next run, the model
            // — and without this the title and status that say *which* task you are
            // reading scroll away first.
            stickyHeader(key = "header") {
                DetailHeader(job, status)
            }

            item(key = "body") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (running) {
                        RunningIndicator(runningElapsed)
                    }

                    val alert = job.lastError ?: job.lastDeliveryError
                    if (!alert.isNullOrBlank()) {
                        Notice(alert, isError = true)
                    }

                    if (job.readOnly) {
                        Notice(
                            "This task belongs to another profile and is read-only here. "
                                + "Switch to ${job.ownerProfile ?: "its profile"} to run or edit it.",
                        )
                    } else if (job.isScriptJob) {
                        Notice(
                            "Script task: runs the configured script on schedule and delivers "
                                + "its stdout. No agent, prompt, or skills are used.",
                        )
                    }

                    if (!job.readOnly) {
                        JobActions(
                            running = running,
                            resumable = resumable,
                            onRun = onRun,
                            onToggleRunning = onToggleRunning,
                            onEdit = onEdit,
                            onDuplicate = onDuplicate,
                            onDelete = { confirmDelete = true },
                        )
                    }

                    DetailFacts(job)

                    if (job.isScriptJob) {
                        if (!job.script.isNullOrBlank()) {
                            DetailBlock("Script") {
                                MonoBlock(job.script!!, mono = true)
                                job.workdir?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        text = "Working directory: $it",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else if (!job.prompt.isNullOrBlank()) {
                        DetailBlock("Prompt") { MonoBlock(job.prompt!!) }
                    }

                    if (job.allSkills.isNotEmpty()) {
                        DetailBlock("Skills") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                job.allSkills.forEach { skill ->
                                    AssistChip(onClick = {}, label = { Text(skill) })
                                }
                            }
                        }
                    }

                    RunHistory(
                        history = history,
                        historyTotal = historyTotal,
                        isLoading = isHistoryLoading,
                        onLoadMore = onLoadMore,
                        onOpenRun = onOpenRun,
                    )
                }
            }
        }
    }

    if (runDetail != null || isRunLoading) {
        RunDetailDialog(detail = runDetail, loading = isRunLoading, onDismiss = onCloseRun)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete task?") },
            text = { Text("\"${job.label}\" will be removed and stop running.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/**
 * The identity block: what this job is, whether it is healthy, and when it runs.
 *
 * The schedule summary is the human phrase the server derived ("every 1h",
 * "0 * * * *") rather than the raw expression repeated — the expression is a
 * fact about the job, not its name, and printing it here as well is the kind of
 * duplication that made the old sheet feel dense.
 *
 * This is the sheet's sticky header, so it paints the sheet's own colour. Without
 * a background the rows would scroll *through* the title rather than under it,
 * which is the one thing a sticky header must not do.
 */
@Composable
private fun DetailHeader(job: CronJobDto, status: CronStatus) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = job.label,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(status.label(), status)
                ScheduleChip(job.scheduleText)
            }
        }
    }
}

/** The schedule summary, as a quiet monospace chip beside the status. */
@Composable
private fun ScheduleChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The job's actions, in two tiers.
 *
 * "Run now" is the one filled action: it is what you open a task to do. Pause /
 * Resume is tonal — a real action, but not the primary one. Edit, Duplicate and
 * Delete are a quieter third tier, and Delete carries the error colour because
 * it is the only one that cannot be undone. Splitting a nine-button wall into
 * tiers is the difference between a toolbar and a decision.
 */
@Composable
private fun JobActions(
    running: Boolean,
    resumable: Boolean,
    onRun: () -> Unit,
    onToggleRunning: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRun, enabled = !running) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Run now", Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(onClick = onToggleRunning, enabled = !running) {
                Icon(
                    imageVector = if (resumable) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(if (resumable) "Resume" else "Pause", Modifier.padding(start = 8.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Edit", Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onDuplicate) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Duplicate", Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text("Delete", Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * The container/content pair a tone resolves to in the active scheme.
 *
 * Delegates to [pairIn] so the mapping the UI renders is the exact one
 * `ScheduledJobsTest` checks for contrast — there is no second copy to drift.
 */
@Composable
private fun RowTone.pair(): Pair<Color, Color> = pairIn(MaterialTheme.colorScheme)

/**
 * The job's facts, as three labelled groups of rows.
 *
 * Each group is one continuous container rather than a stack of separate cards:
 * the rows butt together with a hairline seam, only the first is rounded on top
 * and only the last on the bottom, so the group reads as a single object. Separate
 * spaced cards (the previous build) made every fact compete with every other and
 * broke the section into unrelated tiles.
 *
 * The facts are also tiered by weight rather than presented as one flat table:
 * three short sections let the eye stop at the one it wants, and rows that would
 * only restate something already shown above — the raw expression beside the
 * schedule, the enabled flag beside a Paused pill — are simply absent.
 */
@Composable
private fun DetailFacts(job: CronJobDto) {
    val repeat = job.repeat?.let { r ->
        when (r.times) {
            null -> "Repeats forever"
            1 -> "Runs once"
            else -> "${r.completed} of ${r.times} runs used"
        }
    }
    val modelLine = job.model?.takeIf { it.isNotBlank() }
        ?.let { model -> listOfNotNull(job.provider?.takeIf { it.isNotBlank() }, model).joinToString(" · ") }

    ListGroup(title = "Schedule") {
        Fact(Icons.Rounded.Schedule, "Schedule", job.scheduleText, RowTone.PRIMARY)
        job.nextRunAt?.takeIf { it.isNotBlank() }?.let {
            Fact(Icons.Rounded.AvTimer, "Next run", it.shortStamp(), RowTone.SECONDARY)
        }
        job.lastRunAt?.takeIf { it.isNotBlank() }?.let {
            Fact(Icons.Rounded.Update, "Last run", it.shortStamp(), RowTone.TERTIARY)
        }
        repeat?.let { Fact(Icons.Rounded.EventRepeat, "Repeat", it, RowTone.NEUTRAL) }
        job.schedule?.runAt?.takeIf { it.isNotBlank() }?.let {
            Fact(Icons.Rounded.Bolt, "Runs at", it, RowTone.PRIMARY)
        }
    }

    ListGroup(title = "Delivery") {
        Fact(
            Icons.Rounded.NearMe,
            "Deliver to",
            job.deliver?.takeIf { it.isNotBlank() } ?: "local",
            RowTone.SECONDARY,
        )
        Fact(Icons.Rounded.Person, "Profile", job.ownerProfile ?: "Server default", RowTone.TERTIARY)
        if (job.isScriptJob) {
            Fact(Icons.Rounded.Terminal, "Mode", "Script (no agent)", RowTone.NEUTRAL)
        } else {
            Fact(Icons.Rounded.Memory, "Model", modelLine ?: "Profile default", RowTone.NEUTRAL)
        }
    }

    ListGroup(title = "Notifications") {
        Fact(
            Icons.Rounded.NotificationsActive,
            "Completion toasts",
            if (job.toastNotifications) "On" else "Off",
            RowTone.SECONDARY,
        )
        Fact(
            Icons.Rounded.Badge,
            "Tasks badge",
            if (job.badgeNotifications) "On" else "Off",
            RowTone.TERTIARY,
        )
    }
}

/** One fact, collected by [ListGroup] before it is laid out. */
private data class FactSpec(
    val icon: ImageVector,
    val headline: String,
    val value: String,
    val tone: RowTone,
)

/**
 * Collects [Fact] calls into a list without composing them.
 *
 * The rows cannot be laid out as they are declared: each needs to know its index
 * and the group size to pick its corners, which is only known once all of them
 * are in. The receiver deliberately has no `@Composable` members, so the block
 * runs as plain code and the rows compose afterwards in [ListGroup].
 */
private class FactCollector {
    val specs = mutableListOf<FactSpec>()
    fun add(spec: FactSpec) {
        specs += spec
    }
}

/** Declares one fact in the enclosing [ListGroup]. */
@Suppress("NOTHING_TO_INLINE")
private inline fun FactCollector.Fact(
    icon: ImageVector,
    headline: String,
    value: String,
    tone: RowTone,
) = add(FactSpec(icon, headline, value, tone))

/**
 * A labelled group of facts, drawn as one segmented container.
 *
 * The label sits above the group at the same inset the rows use, so the text and
 * the cards share a left edge — the previous build insetted the cards 16dp further
 * than the heading, which made the cards look adrift from their own title.
 */
@Composable
private fun ListGroup(title: String, content: FactCollector.() -> Unit) {
    // Not remembered: the lambda identity changes on every recomposition, so a
    // `remember(content)` would never actually hit and would just be a lie in the
    // code. Collecting is a handful of allocations and several of these lists are
    // built per frame anyway, so the honest version is also the cheap one.
    val collector = FactCollector().apply(content)
    Column(
        modifier = Modifier.fillMaxWidth(),
        // A hairline between rows, not a gutter. Tight enough that the group still
        // reads as one container, wide enough that the seams are visible — flush
        // rows fused into a single slab with nothing to show where one fact ended.
        verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 12.dp),
        )
        collector.specs.forEachIndexed { index, spec ->
            DetailEntry(
                icon = spec.icon,
                headline = spec.headline,
                value = spec.value,
                tone = spec.tone,
                corner = segmentCornerFor(index, collector.specs.size),
            )
        }
    }
}


/**
 * One fact: a card holding a tinted badge, a label, and its value on the same line.
 *
 * The value sits in the trailing slot rather than stacked under the label. These
 * are all short facts — "Daily at 09:00", "On", "local" — and stacking each under
 * its label doubled the sheet's height for no extra information, since the two
 * are never read separately. It is also how the reference list and an ordinary
 * settings row are built.
 *
 * The card is the brighter of the scheme's extreme container roles, chosen by
 * [cardSurfaceFor] so it stays above the sheet in **both** themes. The sheet
 * behind it is deliberately one step down, which is what lets the rows read as
 * cards; against the default sheet surface a near-identical colour was invisible.
 *
 * [corner] decides which of the four corners are rounded, so the rows of a group
 * join into one container instead of floating apart as separate tiles.
 */
@Composable
private fun DetailEntry(
    icon: ImageVector,
    headline: String,
    value: String,
    tone: RowTone,
    corner: SegmentCorner,
) {
    val (badgeColor, badgeContent) = tone.pair()
    val badge = when (tone.badgeShape()) {
        BadgeShape.Circle -> HermesCustomShapes.CircleBadge
        BadgeShape.Flower -> HermesCustomShapes.FlowerBadge
        BadgeShape.Rosette -> HermesCustomShapes.RosetteBadge
    }
    val shape = segmentShape(corner)
    Surface(
        color = cardSurfaceFor(MaterialTheme.colorScheme, MaterialTheme.colorScheme.surfaceContainerHigh),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            leadingContent = {
                Surface(color = badgeColor, contentColor = badgeContent, shape = badge) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeContent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
            headlineContent = {
                Text(headline, style = MaterialTheme.typography.bodyLarge)
            },
            trailingContent = {
                Text(
                    text = value.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.heightIn(min = 64.dp),
        )
    }
}

/**
 * The rounded corners for a row at one position in a group.
 *
 * The outer edge of the group is rounded and the seams between its rows are not,
 * so the rows read as one container. `extraSmall` rather than zero for the inner
 * corners: a hairline radius keeps the seam from looking cut off, and it is what
 * lets the 2dp gap between rows read as a seam rather than as a gutter.
 */
@Composable
private fun segmentShape(corner: SegmentCorner): Shape {
    val outer = MaterialTheme.shapes.large
    val inner = MaterialTheme.shapes.extraSmall
    return when (corner) {
        SegmentCorner.Single -> outer
        SegmentCorner.Top -> outer.copy(bottomStart = inner.topStart, bottomEnd = inner.topStart)
        SegmentCorner.Bottom -> outer.copy(topStart = inner.topStart, topEnd = inner.topStart)
        SegmentCorner.Middle -> inner
    }
}

@Composable
private fun StatusPill(label: String, status: CronStatus) {
    val (container, content) = when (status) {
        CronStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer to
            MaterialTheme.colorScheme.onPrimaryContainer
        CronStatus.ERROR -> MaterialTheme.colorScheme.errorContainer to
            MaterialTheme.colorScheme.onErrorContainer
        CronStatus.NEEDS_ATTENTION, CronStatus.SCHEDULE_ERROR ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        CronStatus.PAUSED, CronStatus.OFF -> MaterialTheme.colorScheme.surfaceContainerHighest to
            MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = container, contentColor = content, shape = CircleShape) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/**
 * A titled block of free content (prompt, script), headed like a list section.
 *
 * The label carries the same 4dp inset as a group's section label, so every
 * heading on the sheet shares one left edge with the content under it.
 */
@Composable
private fun DetailBlock(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        content()
    }
}

/**
 * A prompt or script body, in the app's own typeface at reading size.
 *
 * Sized at `bodyMedium`, the same step as a fact row's value, rather than the
 * `bodySmall` it used to take. A prompt is the one thing on the sheet you actually
 * read through, and at `bodySmall` it sat a step below the labels around it, so the
 * most substantial content on the page was the smallest.
 *
 * Scripts stay monospaced — they are data, and the fixed pitch is what makes the
 * indentation legible — but a prompt is prose and takes the regular face like the
 * rest of the sheet. `mono` selects between them rather than having two components
 * that would otherwise drift apart.
 *
 * Filled with `secondaryContainer` rather than a surface role. Every surface step
 * sits within ~1.05–1.11 of the sheet and its cards, which is not enough to tell
 * the two apart: the prompt read as more of the same grey, exactly the opposite
 * of what a block of instructions should do. A container role carries a hue, so
 * it separates from the hueless surfaces in **both** schemes — and unlike
 * `primaryContainer`, secondary is the quiet member of the family, which suits a
 * body that can run to a paragraph. It also stays clear of `tertiaryContainer`,
 * which the form's schedule chip already uses.
 *
 * The text takes the container's `on-` partner: it is the role guaranteed to be
 * legible on this fill (10.0:1 light, 7.2:1 dark), and it keeps the block
 * readable under the field's own colour rather than the sheet's.
 */
@Composable
private fun MonoBlock(text: String, mono: Boolean = false) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (mono) FontFamily.Monospace else null,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
            modifier = Modifier.padding(12.dp),
        )
    }
}

/**
 * An informational aside or an error alert.
 *
 * The non-error variant is deliberately *neutral*: it used to be filled with
 * `secondaryContainer`, which is now the prompt block's colour, and two different
 * kinds of thing sharing one fill is exactly the confusion the prompt tint was
 * meant to end. An aside is chrome — it explains the sheet, it is not the content
 * — so it takes a plain surface step rather than a hue.
 */
@Composable
private fun Notice(text: String, isError: Boolean = false) {
    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun RunningIndicator(elapsed: Double) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Running", style = MaterialTheme.typography.bodySmall)
            Text(
                text = elapsed.formatElapsed(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The run history, as a segmented group of rows.
 *
 * Each run is one row: the log icon, the filename, the usage strip, and a chevron
 * because tapping opens the log. The rows share the fact groups' segmentation, so
 * the sheet has one list idiom rather than two.
 */
@Composable
private fun RunHistory(
    history: List<CronRunDto>,
    historyTotal: Int,
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    onOpenRun: (CronRunDto) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Run history",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (historyTotal > 0) {
                Text(
                    text = "${history.size} of $historyTotal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            isLoading && history.isEmpty() -> Box(
                Modifier.fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(Modifier.size(24.dp)) }

            history.isEmpty() -> Text(
                text = "No runs yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP)) {
                    history.forEachIndexed { index, run ->
                        RunRow(
                            run = run,
                            onClick = { onOpenRun(run) },
                            corner = segmentCornerFor(index, history.size),
                        )
                    }
                }
                if (history.size < historyTotal) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextButton(onClick = onLoadMore, enabled = !isLoading) {
                            if (isLoading) {
                                CircularProgressIndicator(Modifier.size(16.dp))
                            } else {
                                Text("Load more")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunRow(run: CronRunDto, onClick: () -> Unit, corner: SegmentCorner) {
    val strip = run.usage?.let { formatUsageStrip(it) }.orEmpty()
    Surface(
        color = cardSurfaceFor(MaterialTheme.colorScheme, MaterialTheme.colorScheme.surfaceContainerHigh),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = segmentShape(corner),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            leadingContent = {
                // History is a run of identical things, so it takes one plain disc
                // for every row: cycling the shapes here would imply each run is a
                // different kind, which is the one thing they are not.
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = HermesCustomShapes.CircleBadge,
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Note,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
            headlineContent = {
                Text(
                    text = run.filename.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (strip.isNotBlank()) {
                        Text(
                            text = strip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .heightIn(min = 64.dp)
                .clickable(onClick = onClick),
        )
    }
}

@Composable
private fun RunDetailDialog(
    detail: CronRunDetailResponse?,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(detail?.filename ?: "Loading run…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                else -> LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    detail?.usage?.let { usage ->
                        val strip = formatUsageStrip(usage)
                        if (strip.isNotBlank()) {
                            item {
                                Text(
                                    text = strip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            text = detail?.content.orEmpty().ifBlank { "(empty)" },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        },
    )
}

/** The token/cost/duration strip, mirroring the WebUI's usage line. */
internal fun formatUsageStrip(usage: CronRunUsageDto): String {
    val parts = mutableListOf<String>()
    val input = formatTokenCount(usage.inputTokens)
    val output = formatTokenCount(usage.outputTokens)
    if (input != null || output != null) {
        parts += "${input ?: "0"} in · ${output ?: "0"} out"
    } else {
        formatTokenCount(usage.totalTokens)?.let { parts += "$it tokens" }
    }
    formatCost(usage.estimatedCostUsd)?.let { parts += it }
    usage.durationSeconds?.let { parts += "${it.toInt()}s" }
    usage.model?.takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.joinToString(" · ")
}

internal fun Double.formatElapsed(): String {
    if (this < 60) return "${this.toInt()}s"
    val minutes = (this / 60).toInt()
    val seconds = (this % 60).toInt()
    return "${minutes}m ${seconds}s"
}
