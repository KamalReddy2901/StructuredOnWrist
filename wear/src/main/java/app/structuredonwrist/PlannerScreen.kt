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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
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

private val ink = Color(0xFF100E13)
private val blush = Color(0xFFF5A0BC)
private val fog = Color(0xFFC5BAC8)
private val paper = Color(0xFFF8F5F9)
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
    MaterialTheme {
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
            item { Button(onClick = { onConnect(true) }) { Text("Connect Structured") } }
            item { Button(onClick = { onConnect(false) }) { Text("Use watch browser") } }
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
    val today = LocalDate.now()
    val jobs = rememberCoroutineScope()
    val tasks = schedule?.tasks.orEmpty()
    val zone = schedule?.zone ?: ZoneId.systemDefault()
    val now = rememberClock(30_000)
    val rows = remember(tasks, zone, selected, today, now) { timelineRows(tasks, zone, now, selected == today) }
    fun nextIndex(): Int {
        val marker = rows.indexOfFirst { it is TimelineRow.Marker }
        return if (marker < 0) 0 else marker + 2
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
        else -> selected.format(shortDate)
    }
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(ink),
        state = state,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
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
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DayButton("‹", "Previous day", !busy) { onDay(selected.minusDays(1)) }
                    Button(enabled = !busy, onClick = onPicker) { Text("Date") }
                    DayButton("›", "Next day", !busy) { onDay(selected.plusDays(1)) }
                }
            }
        }
        rows.forEach { row ->
            item(key = row.key) {
                when (row) {
                    is TimelineRow.Task -> TaskCard(row.value, zone, onTask, now.takeIf { selected == today })
                    is TimelineRow.Gap -> Text("Free time · ${row.minutes} min", color = fog,
                        style = MaterialTheme.typography.labelSmall)
                    is TimelineRow.Marker -> Text("Now · ${clockLabel.format(now.atZone(zone))}", color = blush,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (schedule != null && tasks.isEmpty()) {
            item { Text(if (selected == null) "Inbox is empty" else "Nothing scheduled", color = fog) }
        }
        if (selected != null) {
            if (selected == today && tasks.isNotEmpty()) {
                item { Button(onClick = { jobs.launch { state.scrollToItem(nextIndex()) } }) { Text("Jump to now") } }
            }
        }
        item {
            Button(enabled = !busy, onClick = { onDay(if (selected == null) today else null) }) {
                Text(if (selected == null) "Today" else "Inbox")
            }
        }
        if (selected != null && selected != today) {
            item { Button(enabled = !busy, onClick = { onDay(today) }) { Text("Today") } }
        }
        item {
            Button(enabled = !busy, onClick = { if (connected) onRefresh(false) else onConnect(true) }) {
                Text(if (connected) "Refresh" else "Reconnect")
            }
        }
        if (selected == null && connected) item {
            Button(enabled = !busy, onClick = {
                openText(TextPrompt("New Inbox task", "", false, onCreateTask))
            }) { Text("New task") }
        }
        if (selected != null && connected) {
            item { Button(enabled = !busy, onClick = { onScheduleTask(selected, null) }) { Text("New timed task") } }
            item {
                Button(enabled = !busy, onClick = { onScheduleTask(selected, RepeatPattern.WEEKLY) }) {
                    Text("New repeating task")
                }
            }
        }
        item { Button(enabled = !busy, onClick = onNow) { Text("Now & Next") } }
        item { Button(enabled = !busy, onClick = onSettings) { Text("Settings") } }
    }
}

@Composable
private fun DayButton(label: String, description: String, enabled: Boolean, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.semantics { contentDescription = description }) {
        Text(label)
    }
}

@Composable
private fun TaskCard(task: ScheduledTask, zone: ZoneId, edit: (ScheduledTask) -> Unit, now: Instant? = null) {
    val accent = taskColor(task.color)
    Column(
        Modifier.fillMaxWidth(0.87f).clip(RoundedCornerShape(17.dp))
            .background(androidx.compose.ui.graphics.lerp(Color(0xFF1C1920), accent, 0.18f))
            .clickable { edit(task) }.padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("${taskIcon(task.symbol)}  ${timeLabel(task, zone)}", color = accent,
            style = MaterialTheme.typography.labelSmall)
        Text(task.title, color = paper, style = MaterialTheme.typography.bodyMedium)
        if (task.completedAt != null) Text("✓ Completed", color = fog, style = MaterialTheme.typography.labelSmall)
        else if (task.recurring) Text("Repeats", color = fog, style = MaterialTheme.typography.labelSmall)
        if (now != null && task.completedAt == null) {
            val start = task.startIn(zone)
            val end = task.endIn(zone)
            if (start != null && end != null && now >= start && now < end) {
                LinearProgressIndicator(progress = { TimedActivity(task, start, end).progress(now) },
                    modifier = Modifier.fillMaxWidth())
            }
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
                LinearProgressIndicator(progress = { current.progress(now) }, modifier = Modifier.fillMaxWidth(0.66f))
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
        item { Button(onClick = back) { Text("Today") } }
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
                Button(onClick = { colors = false; review(TaskAction.Color(color)) }) {
                    Text(color.replaceFirstChar(Char::uppercase), color = taskColor(color))
                }
            }
            item { Button(onClick = { colors = false }) { Text("Cancel") } }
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
    Page(task.title, "${taskIcon(task.symbol)}  ${timeLabel(task, zone)}") {
        status?.let {
            item { Text(it, color = blush, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.81f)) }
        }
        if (needsRefresh) item { Button(enabled = !busy, onClick = refresh) { Text("Refresh task") } }
        if (editable || occurrenceEditable) item {
            val done = task.completedAt != null
            Button(enabled = !busy, onClick = { review(TaskAction.Completion(!done)) }) {
                Text(if (occurrenceEditable) {
                    if (done) "Reopen occurrence" else "Complete occurrence"
                } else if (done) "Reopen task" else "Complete task")
            }
        }
        task.day?.let { item { Text(it.format(shortDate), color = fog) } }
        if (task.duration > 0 && !task.inInbox && !task.allDay) item { Text("${task.duration} min", color = fog) }
        if (task.completedAt != null) item { Text("✓ Completed") }
        if (task.recurring) item { Text("Repeating task", color = fog) }
        if (task.imported) item { Text("Imported calendar event", color = fog) }
        if (task.shared) item { Text("Shared task", color = fog) }
        if (editable && !task.allDay) {
            if (task.startIn(zone) != null) {
                item {
                    Button(enabled = !busy, onClick = { review(TaskAction.Delay(10)) }) { Text("Delay 10 min") }
                }
                if (task.duration <= 1424) item {
                    Button(enabled = !busy, onClick = { review(TaskAction.Extend(15)) }) { Text("Add 15 min") }
                }
                item {
                    Button(enabled = !busy, onClick = { review(TaskAction.MoveToInbox) }) { Text("Move to Inbox") }
                }
                item {
                    Button(enabled = !busy, onClick = { adjusting = true }) { Text("More time options") }
                }
            }
            item {
                Button(enabled = !busy, onClick = { scheduling = true }) {
                    Text(if (task.inInbox) "Schedule task" else "Reschedule")
                }
            }
        }
        task.note?.lineSequence()?.filter { it.isNotBlank() }?.forEach { note ->
            item { Text(note, color = paper, modifier = Modifier.fillMaxWidth(0.83f)) }
        }
        if (task.subtasks.isNotEmpty()) {
            item { Text("Subtasks", color = blush) }
            task.subtasks.forEach { subtask ->
                item {
                    val label = "${if (subtask.completedAt != null) "✓" else "○"}  ${subtask.title}"
                    if (editable && subtask.id != null) {
                        Button(enabled = !busy, onClick = {
                            review(TaskAction.SubtaskCompletion(subtask.id, subtask.completedAt == null))
                        }, modifier = Modifier.fillMaxWidth(0.83f)) { Text(label) }
                    } else {
                        Text(label, modifier = Modifier.fillMaxWidth(0.83f))
                    }
                }
            }
        }
        if (editable) {
            item { Button(enabled = !busy, onClick = {
                openText(TextPrompt("Rename task", task.title, false) { review(TaskAction.Rename(it)) })
            }) { Text("Rename") } }
            item { Button(enabled = !busy, onClick = {
                openText(TextPrompt("Edit note", task.note.orEmpty(), true) { review(TaskAction.Note(it)) })
            }) { Text("Edit note") } }
            item { Button(enabled = !busy, onClick = {
                openText(TextPrompt("New subtask", "", false) { review(TaskAction.AddSubtask(it)) })
            }) { Text("Add subtask") } }
            item { Button(enabled = !busy, onClick = { colors = true }) { Text("Change colour") } }
            item { Button(enabled = !busy, onClick = { symbols = true }) { Text("Change task icon") } }
            if (task.startIn(zone) != null) item {
                Button(enabled = !busy, onClick = { review(TaskAction.StartAlert(true)) }) { Text("Set Structured start alert") }
            }
            if (task.alertTypes.isNotEmpty()) item {
                Button(enabled = !busy, onClick = { review(TaskAction.StartAlert(false)) }) { Text("Clear Structured alerts") }
            }
            item { Button(enabled = !busy, onClick = { review(TaskAction.Delete) }) { Text("Delete task") } }
        }
        if (occurrenceEditable) {
            item { Button(enabled = !busy, onClick = { review(TaskAction.Delete) }) { Text("Delete this occurrence") } }
            item {
                Button(enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.FROM_THIS_DAY)) }) {
                    Text("Delete from this date")
                }
            }
            item {
                Button(enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.ENTIRE_SERIES)) }) {
                    Text("Delete entire series")
                }
            }
        }
        task.alertTypes.forEach { alert -> item { Text("Reminder · $alert", color = fog) } }
        item { Button(enabled = !busy, onClick = onBack) { Text("Back") } }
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
            item { Button(onClick = { create(draft) }) { Text(if (draft.pattern == null) "Create task" else "Create series") } }
            item { Button(onClick = { confirming = false }) { Text("Back") } }
        }
        return
    }
    Page(if (draft.pattern == null) "Schedule task" else "Repeat schedule", draft.title) {
        val pattern = draft.pattern
        if (pattern != null) item {
            Button(onClick = {
                val patterns = RepeatPattern.entries
                update(draft.copy(pattern = patterns[(pattern.ordinal + 1) % patterns.size]))
            }) { Text(pattern.label) }
        }
        item { Button(onClick = { choosingTime = true }) { Text("Choose start time") } }
        item {
            val durations = listOf(10, 15, 20, 30, 45, 60)
            Button(onClick = { update(draft.copy(duration = durations[(durations.indexOf(draft.duration) + 1) % durations.size])) }) {
                Text("${draft.duration} min")
            }
        }
        if (pattern != null) item {
            Button(onClick = {
                val first = draft.starts.toLocalDate()
                val ends = listOf(first.plusWeeks(1), first.plusWeeks(4), first.plusMonths(3), null)
                update(draft.copy(endDay = ends[(ends.indexOf(draft.endDay) + 1) % ends.size]))
            }) { Text(draft.endDay?.let { "Ends ${it.format(shortDate)}" } ?: "No end date") }
        }
        item { Button(onClick = { confirming = true }) { Text(if (pattern == null) "Review task" else "Review series") } }
        item { Button(onClick = back) { Text("Cancel") } }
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
                Button(onClick = { category = name }) { Text(name) }
            }
        } else {
            val choices = codes
            when {
                failed -> item { Text("Couldn’t load icons.") }
                choices == null -> item { Text("Loading icons…") }
                choices.isEmpty() -> item { Text("No icons available.") }
                else -> choices.forEach { code ->
                    item { Button(onClick = { select(code) }) { Text("${taskIcon(code)}  $code") } }
                }
            }
        }
        item { Button(onClick = { if (category == null) back() else category = null }) { Text("Back") } }
    }
}

@Composable
private fun AdjustTime(duration: Int, select: (TaskAction) -> Unit, back: () -> Unit) {
    val amounts = listOf(5, 10, 15, 30)
    Page("Adjust time", null) {
        for (minutes in amounts) item {
            Button(onClick = { select(TaskAction.Delay(minutes)) }) { Text("Delay $minutes min") }
        }
        for (minutes in amounts.filter { duration + it <= 1439 }) item {
            Button(onClick = { select(TaskAction.Extend(minutes)) }) { Text("Add $minutes min") }
        }
        item { Button(onClick = back) { Text("Back") } }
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
        item { Button(onClick = { choose(stamp) }) { Text("Review time") } }
        item {
            Button(onClick = {
                choose(LocalDateTime.now().withSecond(0).withNano(0))
            }) { Text("Start now") }
        }
        item {
            Button(onClick = {
                choose(LocalDate.now().plusDays(1).atTime(stamp.toLocalTime()))
            }) { Text("Move to tomorrow") }
        }
        item { Button(onClick = cancel) { Text("Cancel") } }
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
        item { Button(onClick = apply) { Text("Apply change") } }
        item { Button(onClick = cancel) { Text("Cancel") } }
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
        item { Button(onClick = { choose(date) }) { Text("Show date") } }
        item { Button(onClick = { choose(LocalDate.now()) }) { Text("Today") } }
        item { Button(onClick = back) { Text("Cancel") } }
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
            item { Button(onClick = signOut) { Text("Sign out") } }
            item { Button(onClick = { confirming = false }) { Text("Cancel") } }
        }
        return
    }
    Page("Settings", message) {
        schedule?.let {
            item {
                Text("Last sync · ${clockLabel.format(it.fetchedAt.atZone(it.zone))}", color = fog,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        item { Button(enabled = !busy, onClick = { refresh(false) }) { Text("Refresh") } }
        item {
            val rates = listOf(30, 60, 120, 0)
            Button(onClick = { onOptions(options.copy(syncMinutes = rates[(rates.indexOf(options.syncMinutes) + 1) % rates.size])) }) {
                Text(if (options.syncMinutes == 0) "Background sync off" else "Sync every ${options.syncMinutes} min")
            }
        }
        item {
            Button(onClick = { onOptions(options.copy(reminders = !options.reminders)) }) {
                Text(if (options.reminders) "Watch reminders on" else "Watch reminders off")
            }
        }
        if (options.reminders) {
            item { Text("Turn off watch reminders if Structured already sends alerts here.", color = fog, modifier = Modifier.fillMaxWidth(0.82f)) }
            item { Button(onClick = { onOptions(options.copy(start = !options.start)) }) { Text(if (options.start) "Start alerts on" else "Start alerts off") } }
            item {
                val offsets = listOf(0, 5, 10, 15, 30)
                Button(onClick = { onOptions(options.copy(advance = offsets[(offsets.indexOf(options.advance) + 1) % offsets.size])) }) {
                    Text(if (options.advance == 0) "Advance alerts off" else "Alert ${options.advance} min early")
                }
            }
            item { Button(onClick = { onOptions(options.copy(nearFinish = !options.nearFinish)) }) { Text(if (options.nearFinish) "Near-end alerts on" else "Near-end alerts off") } }
            item { Button(onClick = { onOptions(options.copy(transition = !options.transition)) }) {
                Text(if (options.transition) "Transition alerts on" else "Transition alerts off")
            } }
            item { Button(onClick = { onOptions(options.copy(finish = !options.finish)) }) { Text(if (options.finish) "End alerts on" else "End alerts off") } }
            item { Button(onClick = { onOptions(options.copy(quiet = !options.quiet)) }) { Text(if (options.quiet) "Quiet 22:00–07:00" else "Quiet hours off") } }
            item { Button(onClick = { onOptions(options.copy(privateAlerts = !options.privateAlerts)) }) { Text(if (options.privateAlerts) "Hide alert titles" else "Show alert titles") } }
            item { Button(onClick = { onOptions(options.copy(vibrate = !options.vibrate)) }) { Text(if (options.vibrate) "Vibration on" else "Vibration off") } }
        }
        item { Button(onClick = hideTitles) { Text(if (privateTiles) "Show tile titles" else "Hide tile titles") } }
        if (BuildConfig.DEBUG) item {
            Button(enabled = !busy, onClick = { refresh(true) }) { Text("Test renewal") }
        }
        item { Button(enabled = !busy, onClick = { confirming = true }) { Text("Sign out") } }
        item { Button(onClick = back) { Text("Back") } }
    }
}

@Composable
private fun Heading(title: String, subtitle: String?) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = blush, textAlign = TextAlign.Center)
    subtitle?.let { Text(it, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = fog) }
}

@Composable
private fun Page(title: String, subtitle: String?, content: ScalingLazyListScope.() -> Unit) {
    ScalingLazyColumn(
        state = rememberScalingLazyListState(initialCenterItemIndex = 0),
        modifier = Modifier.fillMaxSize().background(ink),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth(0.82f), horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(title, subtitle)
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
        "day", "classic" -> 0xFFF5A0BC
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
    return androidx.compose.ui.graphics.lerp(Color(0xFF000000 or rgb.toLong(16)), Color.White, 0.24f)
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
        Button(onClick = ::submit, enabled = valid) { Text("Continue") }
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
                .background(Color(0xFF27232B)).padding(12.dp)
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
        Button(onClick = ::finish) { Text("Cancel") }
    }
}
