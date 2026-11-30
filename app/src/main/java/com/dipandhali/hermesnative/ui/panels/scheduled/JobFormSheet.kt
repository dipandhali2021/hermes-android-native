package com.dipandhali.hermesnative.ui.panels.scheduled

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dipandhali.hermesnative.core.model.CronJobDto
import com.dipandhali.hermesnative.core.model.DeliveryOptionDto
import com.dipandhali.hermesnative.core.model.ModelGroupDto
import com.dipandhali.hermesnative.core.model.ProfileDto
import com.dipandhali.hermesnative.core.model.SkillDto
import com.dipandhali.hermesnative.ui.theme.HermesMotion

/**
 * Create or edit a scheduled job.
 *
 * The schedule is preset-first: a plain user picks "Weekly" and a time, and the
 * form writes the cron expression for them; the expression stays visible so the
 * cron-literate can confirm it. "Custom" reveals the raw field, and the one-shot
 * warning fires while typing a bare duration like `30m`, which the server would
 * accept and then delete its job after — the single most surprising thing about
 * this API, and worth an inline warning rather than a silent surprise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobFormSheet(
    editing: CronJobDto?,
    initial: CronJobDraft,
    loading: Boolean,
    saving: Boolean,
    error: String?,
    deliverOptions: List<DeliveryOptionDto>,
    profiles: List<ProfileDto>,
    modelGroups: List<ModelGroupDto>,
    skills: List<SkillDto>,
    onDismiss: () -> Unit,
    onSave: (CronJobDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initial) { mutableStateOf(initial.name) }
    var schedule by remember(initial) { mutableStateOf(initial.schedule) }
    var prompt by remember(initial) { mutableStateOf(initial.prompt) }
    var deliver by remember(initial) { mutableStateOf(initial.deliver) }
    var profile by remember(initial) { mutableStateOf(initial.profile) }
    var model by remember(initial) { mutableStateOf(initial.model) }
    var provider by remember(initial) { mutableStateOf(initial.provider) }
    var toastNotifications by remember(initial) { mutableStateOf(initial.toastNotifications) }
    var badgeNotifications by remember(initial) { mutableStateOf(initial.badgeNotifications) }
    var selectedSkills by remember(initial) { mutableStateOf(initial.skills) }

    var preset by remember(initial) {
        mutableStateOf(SchedulePresets.presetIdFor(initial.schedule))
    }
    var values by remember(initial) {
        mutableStateOf(SchedulePresets.detect(initial.schedule).second ?: ScheduleValues())
    }
    var showTimePicker by remember { mutableStateOf(false) }

    // Keep the raw expression in step with the preset controls; editing a custom
    // expression leaves it alone.
    LaunchedEffect(preset, values) {
        if (preset != SchedulePreset.CUSTOM) {
            schedule = preset.expression(values)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // The heading and its actions stay put while the form scrolls under
        // them, so "Save" is always reachable without scrolling back up — the
        // form is long enough that a saving scroll-away was the common case.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp),
        ) {
            SheetHeader(
                title = if (editing != null) "Edit task" else "New task",
                saving = saving,
                onCancel = onDismiss,
                onSave = {
                    onSave(
                        CronJobDraft(
                            name = name,
                            schedule = schedule.trim(),
                            prompt = prompt.trim(),
                            deliver = deliver,
                            profile = profile,
                            skills = selectedSkills,
                            model = model,
                            provider = provider,
                            toastNotifications = toastNotifications,
                            badgeNotifications = badgeNotifications,
                            isScriptJob = editing?.isScriptJob == true,
                        ),
                    )
                },
            )

            // Under the heading, outside the scroll: a save that failed has to be
            // visible the moment it happens. Inside the scroll it sat at the very
            // bottom, so the error only existed for anyone who scrolled to the end
            // — which, after tapping Save at the top, is nobody.
            if (error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 4.dp),
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // The scroll region, with a fade at its top edge: the fields blend
            // into the pinned heading instead of being sliced by a hard line
            // when they pass beneath it. The scrim is drawn *over* the content
            // in the sheet's own container colour, so it reads as the heading
            // casting a soft edge rather than as a tinted band.
            val scrollState = rememberScrollState()
            // The blend fades in only once content is actually under the header.
            // At rest the form's top edge is a clean line, and a permanent scrim
            // there would just tint the first field.
            val scrolled by remember {
                derivedStateOf { scrollState.value > 0 }
            }
            val scrimAlpha by animateFloatAsState(
                targetValue = if (scrolled) 1f else 0f,
                animationSpec = HermesMotion.effects(),
                label = "form-top-scrim",
            )
            Box(Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp)
                        // Clears the top blend so the first field is whole at
                        // rest, not peeking through the fade.
                        .padding(top = 18.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (editing?.isScriptJob == true) {
                        ScriptBanner()
                    }

                    ScheduleEditor(
                        preset = preset,
                        onPresetChange = { preset = it },
                        values = values,
                        onValuesChange = { values = it },
                        schedule = schedule,
                        onScheduleChange = { schedule = it },
                        onPickTime = { showTimePicker = true },
                    )

                    if (editing?.isScriptJob != true) {
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("Prompt") },
                            placeholder = { Text("Must be self-contained") },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    DropdownField(
                        label = "Deliver output to",
                        value = deliver,
                        options = deliverOptions.map { it.value.orEmpty() to it.displayLabel },
                        onSelect = { deliver = it },
                    )

                    DropdownField(
                        label = "Profile",
                        value = profile.orEmpty(),
                        options = listOf("" to "Server default") +
                            profiles.map { p -> (p.name.orEmpty()) to p.label },
                        onSelect = { profile = it.ifBlank { null } },
                    )

                    ModelField(
                        model = model,
                        provider = provider,
                        groups = modelGroups,
                        enabled = editing?.isScriptJob != true,
                        onSelect = { m, p -> model = m; provider = p },
                    )

                    // Above the notification toggles: the skill list belongs with
                    // the other run configuration (model, deliver, profile), not
                    // with the two notification switches, which are about how the
                    // result is reported rather than what runs.
                    //
                    // Always present for an agent job, even before the skills load
                    // or when the server has none: it is a form field, not a
                    // conditional. A script job has no agent to invoke skills, so
                    // it is omitted.
                    if (skillsFieldVisible(editing?.isScriptJob == true)) {
                        SkillPicker(
                            all = skills,
                            selected = selectedSkills,
                            readOnly = !skillsEditable(editing?.id != null),
                            loading = loading,
                            onChange = { selectedSkills = it },
                        )
                    }

                    ToggleRow(
                        label = "Completion toasts",
                        hint = "Show a toast when this task finishes.",
                        checked = toastNotifications,
                        onChange = { toastNotifications = it },
                    )
                    ToggleRow(
                        label = "Tasks badge",
                        hint = "Count this job's completions in the Tasks badge. "
                            + "Turn off for high-frequency silent jobs.",
                        checked = badgeNotifications,
                        onChange = { badgeNotifications = it },
                    )
                }

                // The blend itself. Height is one field's worth, not a hairline:
                // a short scrim reads as a shadow, a tall one as haze, and this
                // sits between the two. Drawn last so it overlays the scroll.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(16.dp)
                        .alpha(scrimAlpha)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0f),
                                ),
                            ),
                        ),
                )
            }
        }
    }

    if (showTimePicker) {
        // Created fresh for each open so the picker always starts on the
        // current values rather than a state remembered from a previous open.
        val timeState = key(values.hour, values.minute) {
            rememberTimePickerState(
                initialHour = values.hour,
                initialMinute = values.minute,
                is24Hour = true,
            )
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    values = values.copy(hour = timeState.hour, minute = timeState.minute)
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = timeState) },
        )
    }
}

/**
 * The form's pinned heading: the title on the left, a Save/Cancel group on the
 * right.
 *
 * The two actions are a matched pair, so they are drawn as one group rather than
 * two loose icons. Cancel is a quiet, bordered dismiss — it is the escape hatch,
 * not a peer of the commit — and Save is the single filled, tinted action on the
 * screen, because there is exactly one thing to do here. Tinting both, or neither,
 * is what made the old pair read as decoration: a ✓ and a ✕ at equal weight say
 * nothing about which one finishes the task.
 *
 * While a save is in flight the group collapses to a spinner, so the buttons
 * cannot be double-tapped and a slow request has somewhere visible to wait.
 */
@Composable
private fun SheetHeader(
    title: String,
    saving: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (saving) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                )
            }
        } else {
            // Cancel: a quiet tonal icon button. Neutral by construction — its
            // container is the surface's own highest tone, so it never competes
            // with the commit beside it.
            FilledTonalIconButton(
                onClick = onCancel,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel",
                    modifier = Modifier.size(20.dp),
                )
            }

            // Save: the one filled primary action. On a dark sheet a filled
            // primary reads as the single strong, tinted target, which is what a
            // commit deserves and what the two flat icons never conveyed.
            FilledIconButton(
                onClick = onSave,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Save",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * The preset selector plus the controls it reveals, and the live expression.
 *
 * The expression line is always shown (custom or not) so the mapping from
 * "Weekly · Monday · 09:00" to `0 9 * * 1` is learnable rather than magic.
 */
@Composable
private fun ScheduleEditor(
    preset: SchedulePreset,
    onPresetChange: (SchedulePreset) -> Unit,
    values: ScheduleValues,
    onValuesChange: (ScheduleValues) -> Unit,
    schedule: String,
    onScheduleChange: (String) -> Unit,
    onPickTime: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DropdownField(
            label = "Schedule",
            value = preset.name,
            options = SchedulePreset.entries.map { it.name to it.label },
            onSelect = { id -> onPresetChange(SchedulePreset.valueOf(id)) },
        )

        val fields = preset.fields
        if (ScheduleField.WEEKDAY in fields) {
            DropdownField(
                label = "Day of week",
                value = values.weekday.toString(),
                options = WEEKDAYS.map { it.first.toString() to it.second },
                onSelect = { v -> onValuesChange(values.copy(weekday = v.toInt())) },
            )
        }
        if (ScheduleField.MONTH_DAY in fields) {
            DropdownField(
                label = "Day of month",
                value = values.monthDay.toString(),
                options = (1..31).map { it.toString() to it.toString() },
                onSelect = { v -> onValuesChange(values.copy(monthDay = v.toInt())) },
            )
        }
        val hasTime = ScheduleField.TIME in fields

        if (hasTime) {
            val label = "%02d:%02d".format(values.hour, values.minute)
            // The time picker and the expression share one row: the expression is
            // literally the time the user just chose, so putting it beside the
            // control that sets it makes the mapping visible instead of asking
            // them to connect two fields three lines apart. It is a chip, not a
            // field — same height and width as the time button so the row reads
            // as one unit, and a distinct container so it is not mistaken for a
            // third editable control.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    onClick = onPickTime,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Time",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                ScheduleExpressionChip(
                    schedule = schedule,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (ScheduleField.MINUTE in fields) {
            val minutes = (0 until 60 step 5).map { it.toString() to "%02d".format(it) }
            DropdownField(
                label = "Minute past the hour",
                value = values.minute.toString(),
                options = minutes,
                onSelect = { v -> onValuesChange(values.copy(minute = v.toInt())) },
            )
        }

        // With a time row the expression is already shown beside the picker, and
        // repeating it below would be noise. The one preset that still needs an
        // editable expression below is Custom, which has no time field.
        if (preset == SchedulePreset.CUSTOM) {
            OutlinedTextField(
                value = schedule,
                onValueChange = onScheduleChange,
                label = { Text("Cron expression") },
                placeholder = { Text("0 9 * * *  —  every 1h  —  @daily") },
                singleLine = true,
                supportingText = { Text("A cron expression or shorthand like 'every 1h'.") },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Hourly has no time row, so its computed expression needs a chip of its
        // own; the time-bearing presets already show it beside the picker.
        if (!hasTime && preset != SchedulePreset.CUSTOM) {
            ScheduleExpressionChip(schedule = schedule, modifier = Modifier.fillMaxWidth())
        }

        if (preset == SchedulePreset.CUSTOM && scheduleKindOf(schedule) == ScheduleKind.ONCE) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "This runs once and is removed after it fires. "
                        + "Use 'every 30m' to keep a recurring job.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (preset != SchedulePreset.CUSTOM) {
            Text(
                text = "Time is server time; tasks run server-side.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The cron expression the preset controls produced, as a read-only chip.
 *
 * Tinted with a distinct container so it reads as the value the app computed
 * rather than as another field the user is meant to fill in — it is the bridge
 * between "every weekday at 09:00" and `0 9 * * 1-5`, and a plain surface would
 * let it blend into the form and lose that job.
 */
@Composable
private fun ScheduleExpressionChip(
    schedule: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = schedule,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun ScriptBanner() {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Script task", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Runs a script on schedule — stdout is delivered to the target. "
                    + "No agent, prompt, or skills. The script is fixed and cannot be edited here.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A labelled read-only field that opens a menu; the M3 exposed-dropdown shape. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // When the stored value is not in the option list — skills or profiles not
    // loaded yet, a profile the server no longer reports — show it verbatim
    // rather than falling back to the first option. A control that displays
    // "Server default" while holding a different value is a lie the user only
    // discovers after saving.
    val optionsWithCurrent = remember(options, value) {
        if (options.any { it.first == value }) {
            options
        } else {
            options + (value to (value.ifBlank { "—" }))
        }
    }
    val selectedLabel = optionsWithCurrent.firstOrNull { it.first == value }?.second
        ?: optionsWithCurrent.firstOrNull()?.second.orEmpty()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            optionsWithCurrent.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** The grouped model picker, with "Default" to clear the pin. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelField(
    model: String?,
    provider: String?,
    groups: List<ModelGroupDto>,
    enabled: Boolean,
    onSelect: (String?, String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(groups) {
        buildList {
            add(ModelOption(null, null, "Default (use profile default)"))
            groups.forEach { group ->
                (group.models + group.extraModels).forEach { m ->
                    val id = m.id ?: return@forEach
                    add(ModelOption(id, group.providerId ?: m.provider, m.displayLabel))
                }
            }
        }
    }
    // A pinned model the catalog no longer lists must still display, not fall
    // back to "Default": the pin is what the server will use until it is
    // deliberately cleared, so showing "Default" here would misreport state.
    val optionsWithCurrent = remember(options, model) {
        if (model == null || options.any { it.id == model }) {
            options
        } else {
            options + ModelOption(model, provider, model)
        }
    }
    val selected = optionsWithCurrent.firstOrNull { it.id == model } ?: optionsWithCurrent.first()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
    ) {
        OutlinedTextField(
            value = if (model == null) selected.label else listOfNotNull(provider, selected.label).joinToString(" · "),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text("Model") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            optionsWithCurrent.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(option.id, option.provider)
                        expanded = false
                    },
                )
            }
        }
    }
}

private data class ModelOption(val id: String?, val provider: String?, val label: String)

/**
 * A searchable multi-select over the server's skills.
 *
 * The WebUI always renders this block for an agent job — it is part of the form,
 * not an optional extra — so an empty or failed `/api/skills` must still leave the
 * control in place with an explanation, never remove it. That list can legitimately
 * come back empty on an install with no skills directory, and a field that silently
 * disappears reads as a missing feature rather than as "nothing to pick".
 *
 * On edit the list is **read-only**, matching the WebUI: the server accepts
 * `skills` on update but cannot express clearing the list (its handler drops
 * nulls), so editing it there would let a user remove a skill the save cannot
 * commit. The selected names are still shown, with the WebUI's own hint.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillPicker(
    all: List<SkillDto>,
    selected: List<String>,
    readOnly: Boolean,
    loading: Boolean,
    onChange: (List<String>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (readOnly) {
            // The tags need a caption since there is no field label beside them.
            Text("Skills", style = MaterialTheme.typography.labelMedium)
        }

        if (selected.isNotEmpty()) {
            // Wrapping tags rather than a capped row: a job can carry more than
            // fit on one line, and a "+N" count hides which skills are set.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                selected.forEach { name ->
                    FilterChip(
                        selected = true,
                        onClick = { if (!readOnly) onChange(selected - name) },
                        label = { Text(name, maxLines = 1) },
                        trailingIcon = if (readOnly) {
                            null
                        } else {
                            { Icon(Icons.Rounded.Close, null, Modifier.size(14.dp)) }
                        },
                    )
                }
            }
        }

        if (readOnly) {
            Text(
                text = "Skill list is not editable after creation.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Skills") },
            singleLine = true,
            enabled = !loading,
            placeholder = { Text("Add skills (optional)…") },
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            loading -> {
                Text(
                    text = "Loading skills…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            all.isEmpty() -> {
                Text(
                    text = "No skills found on the server. Add them to the skills "
                        + "directory to choose them here.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                // Matches on name or category and labels with both, like the
                // WebUI's picker, so a skill is findable by either.
                val matches = remember(query, all, selected) {
                    if (query.isBlank()) {
                        emptyList()
                    } else {
                        all.filter { skill ->
                            val name = skill.name.orEmpty()
                            name.isNotBlank() && name !in selected && (
                                name.contains(query, ignoreCase = true) ||
                                    skill.category?.contains(query, ignoreCase = true) == true
                                )
                        }.take(8)
                    }
                }
                matches.forEach { skill ->
                    val name = skill.name.orEmpty()
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            onChange(selected + name)
                            query = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = skill.category?.takeIf { it.isNotBlank() }
                                ?.let { "$name ($it)" } ?: name,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private val WEEKDAYS = listOf(
    0 to "Sunday",
    1 to "Monday",
    2 to "Tuesday",
    3 to "Wednesday",
    4 to "Thursday",
    5 to "Friday",
    6 to "Saturday",
)
