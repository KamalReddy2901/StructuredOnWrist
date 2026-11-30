package app.structuredonwrist

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d")
private val clockLabel = DateTimeFormatter.ofPattern("HH:mm")

@Composable
internal fun PlannerScreen(
    schedule: DaySchedule?, previousDay: DaySchedule?, selected: LocalDate?, detail: ScheduledTask?,
    picker: Boolean, settings: Boolean, nowNext: Boolean, connected: Boolean, busy: Boolean, cached: Boolean,
    message: String, privateTiles: Boolean,
    options: WatchOptions, onOptions: (WatchOptions) -> Unit,
    edit: TaskEdit?, editingStatus: String?, detailNeedsRefresh: Boolean,
    onReview: (TaskAction) -> Unit, onApply: () -> Unit, onCancelEdit: () -> Unit, onRefreshDetail: () -> Unit, onCreateTask: (String) -> Unit,
    onSymbols: suspend (String) -> List<String>, onCreateScheduled: (ScheduledDraft) -> Unit,
    onConnect: (Boolean) -> Unit, onDay: (LocalDate?) -> Unit, onPicker: () -> Unit,
    onTask: (ScheduledTask) -> Unit, onSettings: () -> Unit, onNow: () -> Unit, onBack: () -> Unit,
    onRefresh: (Boolean) -> Unit, onSignOut: () -> Unit, onHideTiles: () -> Unit,
) {
    var prompt by remember { mutableStateOf<TextPrompt?>(null) }
    var repeating by remember { mutableStateOf<ScheduledDraft?>(null) }
    BackHandler(enabled = prompt != null || repeating != null) {
        if (prompt != null) prompt = null else repeating = null
    }
    val openText: (TextPrompt) -> Unit = { prompt = it }
    val listState = key(selected) { rememberScalingLazyListState(initialCenterItemIndex = 0) }
    var positioned by remember(selected) { mutableStateOf(false) }
    WristTheme {
        when {
            prompt != null -> TextEditor(requireNotNull(prompt)) { prompt = null }
            repeating != null -> ScheduleEditor(requireNotNull(repeating), update = { repeating = it },
                create = { draft -> repeating = null; onCreateScheduled(draft) }, back = { repeating = null })
            edit != null -> ReviewEdit(edit, onApply, onCancelEdit)
            detail != null -> Detail(detail, schedule?.zone ?: ZoneId.systemDefault(), editingStatus, busy,
                detailNeedsRefresh, onReview, onRefreshDetail, onBack, openText, onSymbols)
            picker -> ChooseDate(selected ?: LocalDate.now(), onDay, onBack)
            settings -> Settings(schedule, message, busy, privateTiles, options, onOptions, onRefresh, onSignOut, onHideTiles, onBack)
            schedule == null && !connected -> Welcome(message, busy, onConnect)
            nowNext -> NowNext(schedule, previousDay, cached, onTask, onBack, onDay)
            else -> Timeline(schedule, selected, connected, busy, cached, message, listState,
                positioned, { positioned = true }, onDay, onPicker, onTask, onSettings, onNow, onRefresh, onConnect, onCreateTask, openText, { day, pattern ->
                    val titlePrompt = if (pattern == null) "New scheduled task" else "New repeating task"
                    prompt = TextPrompt(titlePrompt, "", false) { title ->
                        val now = LocalDateTime.now().withSecond(0).withNano(0)
                        repeating = ScheduledDraft(title, day.atTime(now.toLocalTime()), pattern,
                            endDay = pattern?.let { day.plusWeeks(4) })
                    }
                })
        }
    }
}

@Composable
private fun Welcome(message: String, busy: Boolean, onConnect: (Boolean) -> Unit) {
    Page("Structured on Wrist", message) {
        if (!busy) {
            item { WristButton(primary = true, onClick = { onConnect(true) }) { Text("Connect Structured") } }
            item { WristButton(onClick = { onConnect(false) }) { Text("Use watch browser") } }
        }
    }
}

@Composable
private fun Timeline(
    schedule: DaySchedule?, selected: LocalDate?, connected: Boolean, busy: Boolean, cached: Boolean,
    message: String, state: ScalingLazyListState, positioned: Boolean, onPositioned: () -> Unit,
    onDay: (LocalDate?) -> Unit, onPicker: () -> Unit, onTask: (ScheduledTask) -> Unit,
    onSettings: () -> Unit, onNow: () -> Unit, onRefresh: (Boolean) -> Unit, onConnect: (Boolean) -> Unit, onCreateTask: (String) -> Unit,
    openText: (TextPrompt) -> Unit, onScheduleTask: (LocalDate, RepeatPattern?) -> Unit
) {
    val currentOnDay by rememberUpdatedState(onDay)
    val today = LocalDate.now()
    val jobs = rememberCoroutineScope()
    val tasks = schedule?.tasks.orEmpty()
    val zone = schedule?.zone ?: ZoneId.systemDefault()
    val now = rememberClock(30_000)
    val rows = remember(tasks, zone, selected, today, now) { timelineRows(tasks, zone, now, selected == today) }
    fun nextIndex(): Int {
        val marker = rows.indexOfFirst { it is TimelineRow.Marker }
        return if (marker < 0) 0 else marker + 3
    }
    LaunchedEffect(selected, schedule?.day, tasks.isNotEmpty()) {
        if (selected == today && tasks.isNotEmpty() && !positioned) {
            state.scrollToItem(nextIndex())
            onPositioned()
        }
    }
    val label = when (selected) {
        null -> "Inbox"
        today -> "Today"
        else -> selected.format(DateTimeFormatter.ofPattern("EEEE"))
    }
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(ink).swipeDates(selected?.takeUnless { busy }) { day ->
            currentOnDay(day)
        },
        state = state,
        scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = 0.92f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(label, if (selected == today) today.format(shortDate) else null)
                val sync = when {
                    cached -> "Cached · ${message.takeUnless { busy } ?: "refreshing"}"
                    message == "Connected" -> null
                    else -> message
                }
                sync?.let { Text(it, textAlign = TextAlign.Center, color = fog,
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp)) }
            }
        }
        if (selected != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    DayButton("‹", "Previous day", !busy) { onDay(selected.minusDays(1)) }
                    WristButton(enabled = !busy, onClick = onPicker, compact = true, modifier = Modifier.semantics { contentDescription = "Choose date" }) {
                        Text(selected.format(DateTimeFormatter.ofPattern("MMM d")))
                    }
                    DayButton("›", "Next day", !busy) { onDay(selected.plusDays(1)) }
                }
            }
            item { Spacer(Modifier.heightIn(min = 6.dp)) }
        }
        rows.forEachIndexed { index, row ->
            item(key = row.key) {
                val lead = selected != null && index > 0
                val trail = selected != null && index < rows.lastIndex
                when (row) {
                    is TimelineRow.Task -> TaskCard(row.value, zone, onTask, now.takeIf { selected == today }, lead, trail)
                    is TimelineRow.Gap -> TimelineAnnotation("Free time · ${row.minutes} min", lead, trail)
                    is TimelineRow.Marker -> TimelineAnnotation("Now · ${clockLabel.format(now.atZone(zone))}", lead, trail, true)
                }
            }
        }
        if (schedule != null && tasks.isEmpty()) {
            item {
                Text(if (selected == null) "Inbox is empty" else "Nothing scheduled",
                    color = fog, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
        if (connected) item {
            WristButton(primary = true, enabled = !busy, onClick = {
                if (selected == null) openText(TextPrompt("New Inbox task", "", false, onCreateTask))
                else onScheduleTask(selected, null)
            }) { Text(if (selected == null) "+  New task" else "+  New timed task") }
        }
        item { Spacer(Modifier.heightIn(min = 8.dp)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                WristButton(compact = true, enabled = !busy,
                    onClick = { onDay(if (selected == null) today else null) }) {
                    Text(if (selected == null) "Today" else "Inbox")
                }
                WristButton(compact = true, enabled = !busy, onClick = onNow) { Text("Now & Next") }
            }
        }
        if (selected != null && selected != today) {
            item { WristButton(enabled = !busy, onClick = { onDay(today) }) { Text("Today") } }
        }
        if (selected == today && tasks.isNotEmpty()) {
            item { WristButton(onClick = { jobs.launch { state.scrollToItem(nextIndex()) } }) { Text("Jump to now") } }
        }
        if (selected != null && connected) {
            item {
                WristButton(enabled = !busy, onClick = { onScheduleTask(selected, RepeatPattern.WEEKLY) }) {
                    Text("New repeating task")
                }
            }
        }
        item {
            WristButton(enabled = !busy, onClick = { if (connected) onRefresh(false) else onConnect(true) }) {
                Text(if (connected) "Refresh" else "Reconnect")
            }
        }
        item { WristButton(enabled = !busy, onClick = onSettings) { Text("Settings") } }
    }
}

private fun Modifier.swipeDates(selected: LocalDate?, onDay: (LocalDate) -> Unit): Modifier {
    if (selected == null) return this
    return pointerInput(selected) {
        val edge = 24.dp.toPx()
        val threshold = 38.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // Leave edge gestures to Wear OS and vertical drags to the list.
            if (down.position.x < edge || down.position.x > size.width - edge) return@awaitEachGesture
            var distance = 0f
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                distance = overSlop
                change.consume()
            } ?: return@awaitEachGesture
            val finished = horizontalDrag(drag.id) { change ->
                distance += change.positionChange().x
                change.consume()
            }
            if (finished && distance <= -threshold) onDay(selected.plusDays(1))
            if (finished && distance >= threshold) onDay(selected.minusDays(1))
        }
    }
}

@Composable
private fun DayButton(label: String, description: String, enabled: Boolean, click: () -> Unit) {
    WristButton(onClick = click, enabled = enabled, compact = true, modifier = Modifier.semantics { contentDescription = description }) {
        Text(label)
    }
}

@Composable
private fun TaskCard(
    task: ScheduledTask, zone: ZoneId, edit: (ScheduledTask) -> Unit, now: Instant? = null,
    lead: Boolean = false, trail: Boolean = false
) {
    val accent = taskColor(task.color)
    val done = task.completedAt != null
    val start = task.startIn(zone)
    val end = task.endIn(zone)
    val active = !done && now != null && start != null && end != null && now >= start && now < end
    val progress = if (active) TimedActivity(task, requireNotNull(start), requireNotNull(end)).progress(requireNotNull(now)) else null
    TimelineTrack(lead, trail) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp)
                .clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { edit(task) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            TaskMedallion(taskIcon(task.symbol), accent, progress = progress, done = done)
            Spacer(Modifier.width(6.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                    .background(lerp(ink, accent, if (active) 0.28f else if (done) 0.09f else 0.17f))
                    .heightIn(min = 49.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center
            ) {
                val meta = if (active) "${countdown(requireNotNull(now), requireNotNull(end))} left"
                    else timeLabel(task, zone) + if (!done && task.recurring) "  ↻" else ""
                Text(meta, color = if (done) fog else accent, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(task.title, color = if (done) fog else paper, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None)
            }
        }
    }
}

@Composable
private fun TimelineTrack(lead: Boolean, trail: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(0.87f)) {
        if (lead || trail) Canvas(Modifier.matchParentSize()) {
            val x = 17.dp.toPx()
            drawLine(rail, Offset(x, if (lead) 0f else size.height / 2),
                Offset(x, if (trail) size.height else size.height / 2), strokeWidth = 2.dp.toPx())
        }
        content()
    }
}

@Composable
private fun TimelineAnnotation(label: String, lead: Boolean, trail: Boolean, current: Boolean = false) {
    TimelineTrack(lead, trail) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp, 21.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (current) 9.dp else 5.dp).background(if (current) blush else rail, CircleShape))
            }
            if (current) {
                Spacer(Modifier.width(6.dp).heightIn(min = 2.dp).background(blush))
            } else Spacer(Modifier.width(6.dp))
            Text(label, color = if (current) blush else fog,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun NowNext(
    schedule: DaySchedule?, previous: DaySchedule?, cached: Boolean, open: (ScheduledTask) -> Unit,
    back: () -> Unit, showDay: (LocalDate?) -> Unit
) {
    val now = rememberClock(1000)
    val zone = schedule?.zone ?: ZoneId.systemDefault()
    val date = now.atZone(zone).toLocalDate()
    LaunchedEffect(date, schedule?.day) {
        if (schedule?.day != null && schedule.day != date) showDay(date)
    }
    val tasks = (previous?.tasks.orEmpty().filter { it.endIn(zone)?.isAfter(now) == true }
        + schedule?.tasks.orEmpty()).distinctBy { it.identity ?: it }
    val overview = clockOverview(tasks, zone, now)
    val current = overview.active.firstOrNull()
    val next = overview.upcoming.firstOrNull()
    val status = when {
        schedule == null -> "Loading schedule"
        cached -> "Cached schedule"
        current != null -> "In progress"
        next != null -> "Free time"
        tasks.isEmpty() -> "Nothing scheduled"
        else -> "Schedule finished"
    }
    Page("Now & Next", status) {
        if (current != null) {
            item {
                Text(countdown(now, current.end), style = MaterialTheme.typography.displayMedium, color = blush)
            }
            item {
                LinearProgressIndicator(progress = { current.progress(now) }, modifier = Modifier.fillMaxWidth(0.60f))
            }
            item { TaskCard(current.task, zone, open) }
            if (overview.active.size > 1) {
                item { Text("${overview.active.size - 1} also ongoing", color = fog) }
                overview.active.drop(1).forEach { activity -> item { TaskCard(activity.task, zone, open) } }
            }
        } else if (next != null) {
            item { Text(countdown(now, next.start), style = MaterialTheme.typography.displayMedium, color = blush) }
        }
        if (next != null) {
            item {
                Text(if (current == null) "Up next" else "Up next in ${countdown(now, next.start)}", color = fog)
            }
            item { TaskCard(next.task, zone, open) }
        } else if (current != null) item { Text("Nothing after this", color = fog) }
        item { WristButton(onClick = back) { Text("Today") } }
    }
}

@Composable
private fun Detail(
    task: ScheduledTask, zone: ZoneId, status: String?, busy: Boolean, needsRefresh: Boolean,
    review: (TaskAction) -> Unit, refresh: () -> Unit, onBack: () -> Unit, openText: (TextPrompt) -> Unit, onSymbols: suspend (String) -> List<String>
) {
    var symbols by remember(task.identity) { mutableStateOf(false) }
    if (symbols) {
        SymbolPicker(onSymbols, { symbols = false; review(TaskAction.Symbol(it)) }, { symbols = false })
        return
    }
    var scheduling by remember(task.identity) { mutableStateOf(false) }
    var adjusting by remember(task.identity) { mutableStateOf(false) }
    var colors by remember(task.identity) { mutableStateOf(false) }
    BackHandler(enabled = scheduling || adjusting || colors) {
        scheduling = false
        adjusting = false
        colors = false
    }
    if (colors) {
        Page("Task colour", null) {
            for (color in listOf("day", "dawn", "sunshine", "nature", "night", "forest", "twilight", "midnight")) item {
                WristButton(onClick = { colors = false; review(TaskAction.Color(color)) }) {
                    Box(Modifier.size(16.dp).background(taskColor(color), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(color.replaceFirstChar(Char::uppercase))
                }
            }
            item { WristButton(onClick = { colors = false }) { Text("Cancel") } }
        }
        return
    }
    val clock = LocalDateTime.now(zone)
    val initial = (task.startIn(zone)?.atZone(zone)?.toLocalDateTime() ?: clock).withSecond(0).withNano(0)
    if (scheduling) {
        EditDateTime(initial, { scheduling = false; review(TaskAction.Schedule(it)) }, { scheduling = false })
        return
    }
    if (adjusting) {
        AdjustTime(task.duration, { adjusting = false; review(it) }, { adjusting = false })
        return
    }
    val editable = task.canEdit() && !needsRefresh
    val occurrenceEditable = task.canEditOccurrence(zone) && !needsRefresh
    val accent = taskColor(task.color)
    Page(task.title, timeLabel(task, zone), accent = accent, emblem = {
        TaskMedallion(taskIcon(task.symbol), accent, done = task.completedAt != null)
    }) {
        status?.let {
            item { Text(it, color = blush, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.81f)) }
        }
        if (needsRefresh) item { WristButton(enabled = !busy, onClick = refresh) { Text("Refresh task") } }
        if (editable || occurrenceEditable) item {
            val done = task.completedAt != null
            WristButton(primary = !done, enabled = !busy, onClick = { review(TaskAction.Completion(!done)) }) {
                Text(if (occurrenceEditable) {
                    if (done) "Reopen occurrence" else "Complete occurrence"
                } else if (done) "Reopen task" else "Complete task")
            }
        }
        val timing = listOfNotNull(task.day?.format(shortDate),
            "${task.duration} min".takeIf { task.duration > 0 && !task.inInbox && !task.allDay })
        if (timing.isNotEmpty()) item {
            Text(timing.joinToString(" · "), color = fog, style = MaterialTheme.typography.labelMedium)
        }
        if (task.completedAt != null) item { Text("✓ Completed") }
        if (task.recurring) item { Text("Repeating task", color = fog) }
        if (task.imported) item { Text("Imported calendar event", color = fog) }
        if (task.shared) item { Text("Shared task", color = fog) }
        if (editable && !task.allDay) {
            item { SectionLabel("Schedule") }
            if (task.startIn(zone) != null) {
                item {
                    WristButton(enabled = !busy, onClick = { review(TaskAction.Delay(10)) }) { Text("Delay 10 min") }
                }
                if (task.duration <= 1424) item {
                    WristButton(enabled = !busy, onClick = { review(TaskAction.Extend(15)) }) { Text("Add 15 min") }
                }
                item {
                    WristButton(enabled = !busy, onClick = { review(TaskAction.MoveToInbox) }) { Text("Move to Inbox") }
                }
                item {
                    WristButton(enabled = !busy, onClick = { adjusting = true }) { Text("More time options") }
                }
            }
            item {
                WristButton(enabled = !busy, onClick = { scheduling = true }) {
                    Text(if (task.inInbox) "Schedule task" else "Reschedule")
                }
            }
        }
        if (!task.note.isNullOrBlank()) item { SectionLabel("Note") }
        task.note?.lineSequence()?.filter { it.isNotBlank() }?.forEach { note ->
            item { Text(note, color = paper, modifier = Modifier.fillMaxWidth(0.83f)) }
        }
        if (task.subtasks.isNotEmpty()) {
            item { SectionLabel("Subtasks") }
            task.subtasks.forEach { subtask ->
                item {
                    val label = "${if (subtask.completedAt != null) "✓" else "○"}  ${subtask.title}"
                    if (editable && subtask.id != null) {
                        WristButton(enabled = !busy, onClick = {
                            review(TaskAction.SubtaskCompletion(subtask.id, subtask.completedAt == null))
                        }, modifier = Modifier.fillMaxWidth(0.83f)) { Text(label) }
                    } else {
                        Text(label, modifier = Modifier.fillMaxWidth(0.83f))
                    }
                }
            }
        }
        if (editable) {
            item { SectionLabel("Edit task") }
            item { WristButton(enabled = !busy, onClick = {
                openText(TextPrompt("Rename task", task.title, false) { review(TaskAction.Rename(it)) })
            }) { Text("Rename") } }
            item { WristButton(enabled = !busy, onClick = {
                openText(TextPrompt("Edit note", task.note.orEmpty(), true) { review(TaskAction.Note(it)) })
            }) { Text("Edit note") } }
            item { WristButton(enabled = !busy, onClick = {
                openText(TextPrompt("New subtask", "", false) { review(TaskAction.AddSubtask(it)) })
            }) { Text("Add subtask") } }
            item { WristButton(enabled = !busy, onClick = { colors = true }) { Text("Change colour") } }
            item { WristButton(enabled = !busy, onClick = { symbols = true }) { Text("Change task icon") } }
            if (task.startIn(zone) != null) item {
                WristButton(enabled = !busy, onClick = { review(TaskAction.StartAlert(true)) }) { Text("Set Structured start alert") }
            }
            if (task.alertTypes.isNotEmpty()) item {
                WristButton(enabled = !busy, onClick = { review(TaskAction.StartAlert(false)) }) { Text("Clear Structured alerts") }
            }
            item { WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.Delete) }) { Text("Delete task") } }
        }
        if (occurrenceEditable) {
            item { WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.Delete) }) { Text("Delete this occurrence") } }
            item {
                WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.FROM_THIS_DAY)) }) {
                    Text("Delete from this date")
                }
            }
            item {
                WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.ENTIRE_SERIES)) }) {
                    Text("Delete entire series")
                }
            }
        }
        task.alertTypes.forEach { alert -> item { Text("Reminder · $alert", color = fog) } }
        item { WristButton(enabled = !busy, onClick = onBack) { Text("Back") } }
    }
}

@Composable
private fun ScheduleEditor(
    draft: ScheduledDraft, update: (ScheduledDraft) -> Unit, create: (ScheduledDraft) -> Unit, back: () -> Unit
) {
    var choosingTime by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    if (choosingTime) {
        BackHandler { choosingTime = false }
        EditDateTime(draft.starts, { date ->
            update(draft.copy(starts = date, endDay = draft.endDay?.let { maxOf(it, date.toLocalDate()) }))
            choosingTime = false
        }, { choosingTime = false })
        return
    }
    if (confirming) {
        BackHandler { confirming = false }
        Page(if (draft.pattern == null) "Create scheduled task?" else "Create repeating task?", draft.title) {
            item { Text(listOfNotNull(draft.pattern?.label, "${draft.duration} min").joinToString(" · "), color = blush) }
            item { Text(draft.starts.format(DateTimeFormatter.ofPattern("MMM d · HH:mm")), color = fog) }
            if (draft.pattern != null) item {
                Text(draft.endDay?.let { "Through ${it.format(shortDate)}" } ?: "No end date", color = fog)
            }
            item { WristButton(primary = true, onClick = { create(draft) }) { Text(if (draft.pattern == null) "Create task" else "Create series") } }
            item { WristButton(onClick = { confirming = false }) { Text("Back") } }
        }
        return
    }
    Page(if (draft.pattern == null) "Schedule task" else "Repeat schedule", draft.title) {
        val pattern = draft.pattern
        if (pattern != null) item {
            WristButton(onClick = {
                val patterns = RepeatPattern.entries
                update(draft.copy(pattern = patterns[(pattern.ordinal + 1) % patterns.size]))
            }) { Text(pattern.label) }
        }
        item { WristButton(onClick = { choosingTime = true }) { Text("Choose start time") } }
        item {
            val durations = listOf(10, 15, 20, 30, 45, 60)
            WristButton(onClick = { update(draft.copy(duration = durations[(durations.indexOf(draft.duration) + 1) % durations.size])) }) {
                Text("${draft.duration} min")
            }
        }
        if (pattern != null) item {
            WristButton(onClick = {
                val first = draft.starts.toLocalDate()
                val ends = listOf(first.plusWeeks(1), first.plusWeeks(4), first.plusMonths(3), null)
                update(draft.copy(endDay = ends[(ends.indexOf(draft.endDay) + 1) % ends.size]))
            }) { Text(draft.endDay?.let { "Ends ${it.format(shortDate)}" } ?: "No end date") }
        }
        item { WristButton(onClick = { confirming = true }) { Text(if (pattern == null) "Review task" else "Review series") } }
        item { WristButton(onClick = back) { Text("Cancel") } }
    }
}

@Composable
private fun SymbolPicker(load: suspend (String) -> List<String>, select: (String) -> Unit, back: () -> Unit) {
    var category by remember { mutableStateOf<String?>(null) }
    var codes by remember { mutableStateOf<List<String>?>(null) }
    var failed by remember { mutableStateOf(false) }
    BackHandler { if (category == null) back() else category = null }
    LaunchedEffect(category) {
        codes = null
        failed = false
        val name = category ?: return@LaunchedEffect
        try {
            codes = load(name)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Page(category ?: "Choose icon", null) {
        if (category == null) {
            for (name in listOf("Office", "School", "Activities", "Health", "Food & Drinks", "Household",
                "Transport", "Nature", "Digital & Apps", "Symbols")) item {
                WristButton(onClick = { category = name }) { Text(name) }
            }
        } else {
            val choices = codes
            when {
                failed -> item { Text("Couldn’t load icons.") }
                choices == null -> item { Text("Loading icons…") }
                choices.isEmpty() -> item { Text("No icons available.") }
                else -> choices.forEach { code ->
                    item { WristButton(onClick = { select(code) }) { Text("${taskIcon(code)}  $code") } }
                }
            }
        }
        item { WristButton(onClick = { if (category == null) back() else category = null }) { Text("Back") } }
    }
}

@Composable
private fun AdjustTime(duration: Int, select: (TaskAction) -> Unit, back: () -> Unit) {
    val amounts = listOf(5, 10, 15, 30)
    Page("Adjust time", null) {
        for (minutes in amounts) item {
            WristButton(onClick = { select(TaskAction.Delay(minutes)) }) { Text("Delay $minutes min") }
        }
        for (minutes in amounts.filter { duration + it <= 1439 }) item {
            WristButton(onClick = { select(TaskAction.Extend(minutes)) }) { Text("Add $minutes min") }
        }
        item { WristButton(onClick = back) { Text("Back") } }
    }
}

@Composable
private fun EditDateTime(initial: LocalDateTime, choose: (LocalDateTime) -> Unit, cancel: () -> Unit) {
    var stamp by remember { mutableStateOf(initial) }
    Page("Choose start", "${stamp.toLocalDate().format(shortDate)} · ${stamp.format(clockLabel)}") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−1 day", "One day earlier", true) { stamp = stamp.minusDays(1) }
                DayButton("+1 day", "One day later", true) { stamp = stamp.plusDays(1) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−1 hr", "One hour earlier", true) { stamp = stamp.minusHours(1) }
                DayButton("+1 hr", "One hour later", true) { stamp = stamp.plusHours(1) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−5 min", "Five minutes earlier", true) { stamp = stamp.minusMinutes(5) }
                DayButton("+5 min", "Five minutes later", true) { stamp = stamp.plusMinutes(5) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−1 min", "One minute earlier", true) { stamp = stamp.minusMinutes(1) }
                DayButton("+1 min", "One minute later", true) { stamp = stamp.plusMinutes(1) }
            }
        }
        item { WristButton(primary = true, onClick = { choose(stamp) }) { Text("Review time") } }
        item {
            WristButton(onClick = {
                choose(LocalDateTime.now().withSecond(0).withNano(0))
            }) { Text("Start now") }
        }
        item {
            WristButton(onClick = {
                choose(LocalDate.now().plusDays(1).atTime(stamp.toLocalTime()))
            }) { Text("Move to tomorrow") }
        }
        item { WristButton(onClick = cancel) { Text("Cancel") } }
    }
}

@Composable
private fun ReviewEdit(edit: TaskEdit, apply: () -> Unit, cancel: () -> Unit) {
    val title = when (val action = edit.action) {
        is TaskAction.Completion -> if (action.completed) "Complete task?" else "Reopen task?"
        is TaskAction.SubtaskCompletion -> if (action.completed) "Complete subtask?" else "Reopen subtask?"
        is TaskAction.Delay -> "Delay ${action.minutes} min?"
        is TaskAction.Extend -> "Add ${action.minutes} min?"
        is TaskAction.Schedule -> "Set start time?"
        TaskAction.MoveToInbox -> "Move to Inbox?"
        is TaskAction.Rename -> "Rename task?"
        is TaskAction.Note -> "Save note?"
        is TaskAction.AddSubtask -> "Add subtask?"
        TaskAction.Delete -> if (edit.task.recurring) "Delete this occurrence?" else "Delete task?"
        is TaskAction.DeleteSeries -> if (action.scope == SeriesDeletionScope.ENTIRE_SERIES) "Delete entire series?"
            else "Delete this and future occurrences?"
        is TaskAction.Symbol -> "Change icon?"
        is TaskAction.Color -> "Change colour?"
        is TaskAction.StartAlert -> if (action.enabled) "Use only a start alert?" else "Clear Structured alerts?"
    }
    Page(title, edit.task.title) {
        if (edit.task.recurring) item {
            val scope = (edit.action as? TaskAction.DeleteSeries)?.scope
            val explanation = when (scope) {
                SeriesDeletionScope.ENTIRE_SERIES -> "This deletes the entire series, including past and future occurrences."
                SeriesDeletionScope.FROM_THIS_DAY -> "This deletes ${edit.task.day} and every later occurrence."
                null -> "Only this occurrence on ${edit.task.day}."
            }
            Text(explanation, modifier = Modifier.fillMaxWidth(0.82f), textAlign = TextAlign.Center)
        }
        val newText = when (val action = edit.action) {
            is TaskAction.Rename -> action.title
            is TaskAction.Note -> action.text.ifBlank { "Clear note" }
            is TaskAction.AddSubtask -> action.title
            is TaskAction.Symbol -> action.code
            is TaskAction.Color -> action.value.replaceFirstChar(Char::uppercase)
            is TaskAction.StartAlert -> "This replaces the current Structured alerts for this task."
            else -> null
        }
        newText?.let { item { Text(it, modifier = Modifier.fillMaxWidth(0.82f)) } }
        if (edit.action is TaskAction.SubtaskCompletion) {
            edit.task.subtasks.firstOrNull { it.id == edit.action.id }?.let { subtask ->
                item { Text(subtask.title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.81f)) }
            }
        }
        val start = edit.placement.start?.atZone(edit.zone)
        val end = edit.placement.end?.atZone(edit.zone)
        if (edit.changesTiming && start != null && end != null) {
            item { Text(start.format(DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm")), color = blush) }
            item { Text("Ends ${end.format(DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm"))}", color = fog) }
        }
        if (edit.overlaps.isNotEmpty()) {
            item {
                Text("New or longer overlaps · ${edit.overlaps.size}", color = blush,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.81f))
            }
        }
        item { WristButton(onClick = apply,
            primary = edit.action != TaskAction.Delete && edit.action !is TaskAction.DeleteSeries,
            destructive = edit.action == TaskAction.Delete || edit.action is TaskAction.DeleteSeries) { Text("Apply change") } }
        item { WristButton(onClick = cancel) { Text("Cancel") } }
    }
}

@Composable
private fun ChooseDate(initial: LocalDate, choose: (LocalDate?) -> Unit, back: () -> Unit) {
    var date by remember { mutableStateOf(initial) }
    Page("Choose date", date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy"))) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−1 d", "One day earlier", true) { date = date.minusDays(1) }
                DayButton("+1 d", "One day later", true) { date = date.plusDays(1) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayButton("−1 w", "One week earlier", true) { date = date.minusWeeks(1) }
                DayButton("+1 w", "One week later", true) { date = date.plusWeeks(1) }
            }
        }
        item { WristButton(primary = true, onClick = { choose(date) }) { Text("Show date") } }
        item { WristButton(onClick = { choose(LocalDate.now()) }) { Text("Today") } }
        item { WristButton(onClick = back) { Text("Cancel") } }
    }
}

@Composable
private fun Settings(
    schedule: DaySchedule?, message: String, busy: Boolean, privateTiles: Boolean,
    options: WatchOptions, onOptions: (WatchOptions) -> Unit, refresh: (Boolean) -> Unit,
    signOut: () -> Unit, hideTitles: () -> Unit, back: () -> Unit
) {
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        Page("Sign out?", "This clears the watch’s cached schedule.") {
            item { WristButton(onClick = signOut) { Text("Sign out") } }
            item { WristButton(onClick = { confirming = false }) { Text("Cancel") } }
        }
        return
    }
    Page("Settings", message.takeUnless { it == "Connected" }) {
        item { SectionLabel("Sync") }
        schedule?.let {
            item {
                Text("Last sync · ${clockLabel.format(it.fetchedAt.atZone(it.zone))}", color = fog,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        item { WristButton(enabled = !busy, onClick = { refresh(false) }) { Text("Refresh") } }
        item {
            val rates = listOf(30, 60, 120, 0)
            WristButton(onClick = { onOptions(options.copy(syncMinutes = rates[(rates.indexOf(options.syncMinutes) + 1) % rates.size])) }) {
                Text(if (options.syncMinutes == 0) "Background sync off" else "Sync every ${options.syncMinutes} min")
            }
        }
        item { SectionLabel("Reminders") }
        item {
            WristButton(onClick = { onOptions(options.copy(reminders = !options.reminders)) }) {
                Text(if (options.reminders) "Watch reminders on" else "Watch reminders off")
            }
        }
        if (options.reminders) {
            item { Text("Turn off watch reminders if Structured already sends alerts here.", color = fog, modifier = Modifier.fillMaxWidth(0.82f)) }
            item { WristButton(onClick = { onOptions(options.copy(start = !options.start)) }) { Text(if (options.start) "Start alerts on" else "Start alerts off") } }
            item {
                val offsets = listOf(0, 5, 10, 15, 30)
                WristButton(onClick = { onOptions(options.copy(advance = offsets[(offsets.indexOf(options.advance) + 1) % offsets.size])) }) {
                    Text(if (options.advance == 0) "Advance alerts off" else "Alert ${options.advance} min early")
                }
            }
            item { WristButton(onClick = { onOptions(options.copy(nearFinish = !options.nearFinish)) }) { Text(if (options.nearFinish) "Near-end alerts on" else "Near-end alerts off") } }
            item { WristButton(onClick = { onOptions(options.copy(transition = !options.transition)) }) {
                Text(if (options.transition) "Transition alerts on" else "Transition alerts off")
            } }
            item { WristButton(onClick = { onOptions(options.copy(finish = !options.finish)) }) { Text(if (options.finish) "End alerts on" else "End alerts off") } }
            item { WristButton(onClick = { onOptions(options.copy(quiet = !options.quiet)) }) { Text(if (options.quiet) "Quiet 22:00–07:00" else "Quiet hours off") } }
            item { WristButton(onClick = { onOptions(options.copy(privateAlerts = !options.privateAlerts)) }) { Text(if (options.privateAlerts) "Hide alert titles" else "Show alert titles") } }
            item { WristButton(onClick = { onOptions(options.copy(vibrate = !options.vibrate)) }) { Text(if (options.vibrate) "Vibration on" else "Vibration off") } }
        }
        item { SectionLabel("Tile privacy") }
        item { WristButton(onClick = hideTitles) { Text(if (privateTiles) "Show tile titles" else "Hide tile titles") } }
        if (BuildConfig.DEBUG) item {
            WristButton(enabled = !busy, onClick = { refresh(true) }) { Text("Test renewal") }
        }
        item { SectionLabel("Account") }
        item { WristButton(enabled = !busy, onClick = { confirming = true }) { Text("Sign out") } }
        item { WristButton(onClick = back) { Text("Back") } }
    }
}

@Composable
private fun Heading(title: String, subtitle: String?, accent: Color = blush) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    subtitle?.let { Text(it, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = fog) }
}

@Composable
private fun Page(
    title: String, subtitle: String?, accent: Color = blush, emblem: (@Composable () -> Unit)? = null,
    content: ScalingLazyListScope.() -> Unit
) {
    ScalingLazyColumn(
        state = rememberScalingLazyListState(initialCenterItemIndex = 0),
        modifier = Modifier.fillMaxSize().background(ink),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth(0.79f).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                emblem?.invoke()
                Heading(title, subtitle, accent)
            }
        }
        content()
    }
}

@Composable
private fun rememberClock(intervalMillis: Long): Instant {
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(owner, intervalMillis) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = Instant.now()
                delay(intervalMillis)
            }
        }
    }
    return now
}

private sealed interface TimelineRow {
    val key: String
    data class Task(val value: ScheduledTask, override val key: String) : TimelineRow
    data class Gap(val minutes: Long, override val key: String) : TimelineRow
    data object Marker : TimelineRow { override val key = "time-marker" }
}

private fun timelineRows(tasks: List<ScheduledTask>, zone: ZoneId, now: Instant, today: Boolean): List<TimelineRow> =
    buildList {
        var previousEnd: Instant? = null
        var markerPlaced = false
        tasks.forEachIndexed { index, task ->
            val start = task.startIn(zone)
            if (start != null) {
                val end = previousEnd
                if (end != null && start > end) {
                    val gap = Duration.between(end, start).toMinutes()
                    if (gap > 0) add(TimelineRow.Gap(gap, "gap-$index"))
                }
                if (today && !markerPlaced && (start >= now || task.endIn(zone)?.isAfter(now) == true)) {
                    add(TimelineRow.Marker)
                    markerPlaced = true
                }
                previousEnd = maxOf(end ?: start, task.endIn(zone) ?: start)
            }
            add(TimelineRow.Task(task, "task-$index-${task.identity.orEmpty()}"))
        }
        if (today && !markerPlaced && tasks.isNotEmpty()) add(TimelineRow.Marker)
    }

private fun timeLabel(task: ScheduledTask, zone: ZoneId): String {
    if (task.allDay) return "All day"
    if (task.inInbox) return "Inbox"
    val start = task.startIn(zone)?.atZone(zone) ?: return "Unscheduled"
    val end = task.endIn(zone)?.atZone(zone) ?: return clockLabel.format(start)
    return "${clockLabel.format(start)} – ${clockLabel.format(end)}" +
        if (start.toLocalDate() != end.toLocalDate()) " +1d" else ""
}

internal fun taskColor(value: String?): Color {
    val named = when (value?.lowercase()) {
        "day", "classic" -> 0xFFFFA99F
        "dawn" -> 0xFFFFB899
        "sunshine" -> 0xFFFFD47D
        "nature" -> 0xFF9CD8AD
        "night" -> 0xFFABBAFF
        "forest" -> 0xFF88C7B4
        "twilight" -> 0xFFDDB4F3
        "midnight" -> 0xFFAFB1E7
        else -> null
    }
    if (named != null) return Color(named)
    val raw = value?.takeIf { it.matches(Regex("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})")) } ?: return blush
    val rgb = if (raw.length == 4) raw.drop(1).map { "$it$it" }.joinToString("") else raw.drop(1)
    val accent = lerp(Color(0xFF000000 or rgb.toLong(16)), Color.White, 0.24f)
    return if (accent.luminance() < 0.38f) lerp(accent, paper, 0.62f) else accent
}

internal fun taskIcon(symbol: String?): String = when {
    symbol == null -> "•"
    symbol.contains("book") -> "▤"
    symbol.contains("alarm") || symbol.contains("clock") -> "◷"
    symbol.contains("heart") -> "♥"
    symbol.contains("star") -> "★"
    symbol.contains("calendar") -> "▦"
    symbol.contains("check") -> "✓"
    symbol.contains("music") -> "♫"
    symbol.contains("sun") -> "☼"
    symbol.contains("moon") -> "☾"
    symbol.contains("spark") -> "✦"
    else -> "•"
}

private data class TextPrompt(val title: String, val initial: String, val note: Boolean, val submit: (String) -> Unit)

@Composable
private fun TextEditor(prompt: TextPrompt, close: () -> Unit) {
    var value by remember(prompt) { mutableStateOf(prompt.initial) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val valid = prompt.note || value.isNotBlank()
    fun finish() {
        keyboard?.hide()
        focus.clearFocus(force = true)
        close()
    }
    fun submit() {
        if (!valid) return
        val submitted = value.trim()
        finish()
        prompt.submit(submitted)
    }
    Column(
        Modifier.fillMaxSize().background(ink).imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)
    ) {
        Heading(prompt.title, null)
        WristButton(onClick = ::submit, primary = true, enabled = valid) { Text("Continue") }
        BasicTextField(
            value = value,
            onValueChange = { value = it.take(if (prompt.note) 4000 else 240) },
            singleLine = !prompt.note,
            maxLines = if (prompt.note) 4 else 1,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = paper),
            cursorBrush = SolidColor(blush),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(panel).heightIn(min = 48.dp).padding(12.dp)
                .semantics { contentDescription = "Task text" }
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Enter && !event.isShiftPressed && valid) {
                        if (event.type == KeyEventType.KeyUp) submit()
                        true
                    } else false
                },
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(if (prompt.note) "Enter a note" else "Enter a title", color = fog)
                    field()
                }
            }
        )
        WristButton(onClick = ::finish) { Text("Cancel") }
    }
}
