package app.structuredonwrist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
    edit: TaskEdit?, editingStatus: String?, detailNeedsRefresh: Boolean,
    onReview: (TaskAction) -> Unit, onApply: () -> Unit, onCancelEdit: () -> Unit, onRefreshDetail: () -> Unit,
    onConnect: (Boolean) -> Unit, onDay: (LocalDate?) -> Unit, onPicker: () -> Unit,
    onTask: (ScheduledTask) -> Unit, onSettings: () -> Unit, onNow: () -> Unit, onBack: () -> Unit,
    onRefresh: (Boolean) -> Unit, onSignOut: () -> Unit, onHideTiles: () -> Unit,
) {
    val listState = key(selected) { rememberScalingLazyListState(initialCenterItemIndex = 0) }
    var positioned by remember(selected) { mutableStateOf(false) }
    MaterialTheme {
        when {
            edit != null -> ReviewEdit(edit, onApply, onCancelEdit)
            detail != null -> Detail(detail, schedule?.zone ?: ZoneId.systemDefault(), editingStatus, busy,
                detailNeedsRefresh, onReview, onRefreshDetail, onBack)
            picker -> ChooseDate(selected ?: LocalDate.now(), onDay, onBack)
            settings -> Settings(schedule, message, busy, privateTiles, onRefresh, onSignOut, onHideTiles, onBack)
            schedule == null && !connected -> Welcome(message, busy, onConnect)
            nowNext -> NowNext(schedule, previousDay, cached, onTask, onBack, onDay)
            else -> Timeline(schedule, selected, connected, busy, cached, message, listState,
                positioned, { positioned = true }, onDay, onPicker, onTask, onSettings, onNow, onRefresh, onConnect)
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
    onSettings: () -> Unit, onNow: () -> Unit, onRefresh: (Boolean) -> Unit, onConnect: (Boolean) -> Unit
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
    review: (TaskAction) -> Unit, refresh: () -> Unit, onBack: () -> Unit
) {
    var scheduling by remember(task.identity) { mutableStateOf(false) }
    var adjusting by remember(task.identity) { mutableStateOf(false) }
    BackHandler(enabled = scheduling || adjusting) {
        scheduling = false
        adjusting = false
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
    Page(task.title, "${taskIcon(task.symbol)}  ${timeLabel(task, zone)}") {
        status?.let {
            item { Text(it, color = blush, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.81f)) }
        }
        if (needsRefresh) item { Button(enabled = !busy, onClick = refresh) { Text("Refresh task") } }
        if (editable) item {
            val done = task.completedAt != null
            Button(enabled = !busy, onClick = { review(TaskAction.Completion(!done)) }) {
                Text(if (done) "Reopen task" else "Complete task")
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
        task.alertTypes.forEach { alert -> item { Text("Reminder · $alert", color = fog) } }
        item { Button(enabled = !busy, onClick = onBack) { Text("Back") } }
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
    }
    Page(title, edit.task.title) {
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
    schedule: DaySchedule?, message: String, busy: Boolean, privateTiles: Boolean, refresh: (Boolean) -> Unit,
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
