package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.CronRunDetailResponse
import com.dipandhali.hermesnative.core.model.CronRunDto

/**
 * The full job, its controls, and its run history.
 *
 * A bottom sheet rather than a second screen: the detail is a read-mostly view
 * that always returns to the same list, and a sheet keeps that list one gesture
 * away. Long content (a prompt, a history) scrolls inside the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(job.label, style = MaterialTheme.typography.titleLarge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill(status.label(), status)
                        Text(
                            text = job.scheduleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (running) {
                RunningIndicator(runningElapsed)
            }

            if (job.readOnly) {
                Notice("This task belongs to another profile and is read-only here.")
            }

            if (job.isScriptJob) {
                Notice(
                    "Script task: runs the configured script on schedule and delivers its " +
                        "stdout. No agent, prompt, or skills are used.",
                )
            }

            if (!job.readOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRun, enabled = !running) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Run now", Modifier.padding(start = 8.dp))
                    }
                    TextButton(onClick = onToggleRunning) {
                        Icon(
                            imageVector = if (resumable) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(if (resumable) "Resume" else "Pause", Modifier.padding(start = 8.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Edit", Modifier.padding(start = 8.dp))
                    }
                    TextButton(onClick = onDuplicate) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Duplicate", Modifier.padding(start = 8.dp))
                    }
                    TextButton(onClick = { confirmDelete = true }) {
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DetailSection("Schedule") {
                DetailRow("Expression", job.schedule?.expressionText ?: job.scheduleDisplay.orEmpty())
                job.schedule?.runAt?.takeIf { it.isNotBlank() }?.let { DetailRow("Runs at", it) }
                DetailRow("Enabled", if (job.enabled) "Yes" else "No")
                job.nextRunAt?.takeIf { it.isNotBlank() }?.let { DetailRow("Next run", it.shortStamp()) }
                job.lastRunAt?.takeIf { it.isNotBlank() }?.let { DetailRow("Last run", it.shortStamp()) }
                job.repeat?.let { repeat ->
                    DetailRow(
                        "Repeat",
                        when (repeat.times) {
                            null -> "Forever"
                            1 -> "Once"
                            else -> "${repeat.completed} of ${repeat.times}"
                        },
                    )
                }
                job.deliver?.takeIf { it.isNotBlank() }?.let { DetailRow("Deliver to", it) }
                DetailRow("Profile", job.ownerProfile ?: "Server default")
                DetailRow("Completion toasts", if (job.toastNotifications) "On" else "Off")
                DetailRow("Tasks badge", if (job.badgeNotifications) "On" else "Off")
                job.model?.takeIf { it.isNotBlank() }?.let {
                    DetailRow("Model", listOfNotNull(job.provider, it).joinToString(" · "))
                }
            }

            if (job.isScriptJob) {
                if (!job.script.isNullOrBlank()) {
                    DetailSection("Script") {
                        MonoBlock(job.script!!)
                        job.workdir?.takeIf { it.isNotBlank() }?.let { DetailRow("Working dir", it) }
                    }
                }
            } else if (!job.prompt.isNullOrBlank()) {
                DetailSection("Prompt") {
                    MonoBlock(job.prompt!!)
                }
            }

            if (job.allSkills.isNotEmpty()) {
                DetailSection("Skills") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        job.allSkills.forEach { skill ->
                            AssistChip(onClick = {}, label = { Text(skill) })
                        }
                    }
                }
            }

            val error = job.lastError ?: job.lastDeliveryError
            if (!error.isNullOrBlank()) {
                Notice(error, isError = true)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Run history", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (historyTotal > 0) {
                    Text(
                        text = "${history.size} of $historyTotal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when {
                isHistoryLoading && history.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(Modifier.size(24.dp)) }

                history.isEmpty() -> Text(
                    text = "No runs yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    history.forEach { run ->
                        RunRow(run = run, onClick = { onOpenRun(run) })
                    }
                    if (history.size < historyTotal) {
                        TextButton(
                            onClick = onLoadMore,
                            enabled = !isHistoryLoading,
                        ) {
                            if (isHistoryLoading) {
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

@Composable
private fun DetailSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(90.dp),
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A prompt or script body, monospaced so it reads as data, not prose. */
@Composable
private fun MonoBlock(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun Notice(text: String, isError: Boolean = false) {
    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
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

@Composable
private fun RunRow(run: CronRunDto, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Article,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = run.filename.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                run.usage?.let { usage ->
                    val strip = formatUsageStrip(usage)
                    if (strip.isNotBlank()) {
                        Text(
                            text = strip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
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
internal fun formatUsageStrip(usage: com.dipandhali.hermesnative.core.model.CronRunUsageDto): String {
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
