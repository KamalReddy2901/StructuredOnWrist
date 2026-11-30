package app.structuredonwrist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.timeTextCurvedText
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d")
private val monthDay = DateTimeFormatter.ofPattern("MMM d")
private val clockLabel = DateTimeFormatter.ofPattern("HH:mm")
private val stampLabel = DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm")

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
    val listState = key(selected) { rememberScalingLazyListState() }
    var positioned by remember(selected) { mutableStateOf(false) }
    WristTheme {
        AppScaffold(timeText = {
            TimeText { time -> timeTextCurvedText(time, CurvedTextStyle(fontFamily = mono, fontSize = 12.sp, color = paper)) }
        }, containerColor = ink, contentColor = paper) {
            when {
                prompt != null -> TextEditor(requireNotNull(prompt)) { prompt = null }
                repeating != null -> ScheduleEditor(requireNotNull(repeating), update = { repeating = it },
                    create = { draft -> repeating = null; onCreateScheduled(draft) }, back = { repeating = null })
                edit != null -> ReviewEdit(edit, onApply, onCancelEdit)
                detail != null -> Detail(detail, schedule?.zone ?: ZoneId.systemDefault(), editingStatus, busy,
                    detailNeedsRefresh, onReview, onRefreshDetail, onBack, openText, onSymbols)
                picker -> ChooseDate(selected ?: LocalDate.now(), onDay)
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
}

@Composable
private fun Welcome(message: String, busy: Boolean, onConnect: (Boolean) -> Unit) {
    Page(
        title = null, subtitle = null,
        edge = if (busy) null else EdgeAction("Connect") { onConnect(true) },
        header = {
            Overline("Structured", color = fog)
            Text("On Wrist", style = titleStyle.copy(fontSize = 22.sp), color = paper, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            if (busy) BusyDots()
            Text(message, color = fog, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    ) {
        if (!busy) item { QuietButton("Use watch browser", { onConnect(false) }) }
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
    val haptics = LocalHapticFeedback.current
    val today = LocalDate.now()
    val jobs = rememberCoroutineScope()
    val tasks = schedule?.tasks.orEmpty()
    val zone = schedule?.zone ?: ZoneId.systemDefault()
    val now = rememberClock(30_000)
    val rows = remember(tasks, zone, selected, today, now) { timelineRows(tasks, zone, now, selected == today) }
    // Header takes one item and the date controls a second, so the marker index is offset by them.
    val leading = if (selected != null) 2 else 1
    fun nextIndex(): Int {
        val marker = rows.indexOfFirst { it is TimelineRow.Marker }
        return if (marker < 0) 0 else marker + leading
    }
    LaunchedEffect(selected, schedule?.day, tasks.isNotEmpty()) {
        if (selected == today && tasks.isNotEmpty() && !positioned) {
            state.scrollToItem(nextIndex())
            onPositioned()
        }
    }
    val kicker = when (selected) {
        null -> "Inbox"
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> selected.format(DateTimeFormatter.ofPattern("EEEE"))
    }
    val title = when (selected) {
        null -> if (schedule == null) "—" else "${tasks.size} ${if (tasks.size == 1) "task" else "tasks"}"
        else -> selected.format(DateTimeFormatter.ofPattern("EEE d MMM"))
    }
    val sync = when {
        busy -> null
        cached -> "Cached · $message"
        message == "Connected" -> null
        else -> message
    }
    val edge = when {
        !connected -> EdgeAction("Reconnect", enabled = !busy) { onConnect(true) }
        else -> EdgeAction(null, Glyph.Plus, enabled = !busy, description = if (selected == null) "New task" else "New timed task") {
            if (selected == null) openText(TextPrompt("New Inbox task", "", false, onCreateTask))
            else onScheduleTask(selected, null)
        }
    }
    ScreenScaffold(scrollState = state, edgeButton = { WristEdgeButton(edge) }) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().background(ink).swipeDates(selected?.takeUnless { busy }) { day ->
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                currentOnDay(day)
            },
            state = state,
            contentPadding = padding,
            scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = 0.92f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 4.dp)) {
                    Overline(kicker, color = fog)
                    Text(title, style = titleStyle.copy(fontSize = 18.sp), color = paper, textAlign = TextAlign.Center, maxLines = 1)
                    if (busy) BusyDots(Modifier.padding(top = 4.dp))
                    sync?.let {
                        Text(it, textAlign = TextAlign.Center, color = fog, maxLines = 2,
                            fontSize = 11.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp))
                    }
                }
            }
            if (selected != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        RoundButton(Glyph.Left, "Previous day", { onDay(selected.minusDays(1)) }, enabled = !busy, size = 48.dp)
                        RoundButton(Glyph.Today, "Choose date", onPicker, enabled = !busy, size = 48.dp)
                        RoundButton(Glyph.Right, "Next day", { onDay(selected.plusDays(1)) }, enabled = !busy, size = 48.dp)
                    }
                }
            }
            rows.forEachIndexed { index, row ->
                item(key = row.key) {
                    val lead = selected != null && index > 0
                    val trail = selected != null && index < rows.lastIndex
                    when (row) {
                        is TimelineRow.Task -> TaskRow(row.value, zone, onTask, now.takeIf { selected == today }, lead, trail)
                        is TimelineRow.Gap -> TimelineAnnotation("${row.minutes.asDuration()} free", lead, trail)
                        is TimelineRow.Marker -> TimelineAnnotation("Now  ${clockLabel.format(now.atZone(zone))}", lead, trail, true)
                    }
                }
            }
            if (schedule != null && tasks.isEmpty()) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 14.dp)) {
                        Text(if (selected == null) "Inbox is empty" else "Nothing scheduled", color = fog, fontSize = 14.sp)
                    }
                }
            }
            if (selected == today && tasks.isNotEmpty()) {
                item { QuietButton("Jump to now", { jobs.launch { state.animateScrollToItem(nextIndex()) } }) }
            }
            item { Spacer(Modifier.height(10.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundButton(Glyph.Today, "Today", { onDay(today) }, enabled = !busy, selected = selected == today)
                    RoundButton(Glyph.Inbox, "Inbox", { onDay(null) }, enabled = !busy, selected = selected == null)
                    RoundButton(Glyph.Now, "Now and next", onNow, enabled = !busy)
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null && connected) {
                        RoundButton(Glyph.Repeat, "New repeating task", { onScheduleTask(selected, RepeatPattern.WEEKLY) }, enabled = !busy)
                    }
                    if (connected) RoundButton(Glyph.Refresh, "Refresh", { onRefresh(false) }, enabled = !busy)
                    RoundButton(Glyph.Settings, "Settings", onSettings, enabled = !busy)
                }
            }
        }
    }
}

private fun Long.asDuration(): String = when {
    this < 60 -> "$this min"
    this % 60 == 0L -> "${this / 60} h"
    else -> "${this / 60} h ${this % 60} min"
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
private fun TaskRow(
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
            Modifier.fillMaxWidth().padding(vertical = 2.dp)
                .clip(RoundedCornerShape(20.dp))
                .then(if (active) Modifier.background(panel) else Modifier)
                .clickable(role = Role.Button) { edit(task) }
                .heightIn(min = 52.dp)
                .padding(end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TaskMedallion(taskIcon(task.symbol), accent, progress = progress, done = done)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                val meta = if (active) "${countdown(requireNotNull(now), requireNotNull(end))} left"
                    else timeLabel(task, zone) + if (!done && task.recurring) "  ↻" else ""
                Text(meta, color = when {
                        active -> blush
                        else -> fog
                    }, style = figures.copy(fontSize = 12.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(task.title, color = if (done) fog else paper, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None)
            }
        }
    }
}

@Composable
private fun TimelineTrack(lead: Boolean, trail: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(0.86f)) {
        if (lead || trail) Canvas(Modifier.matchParentSize()) {
            val x = 16.dp.toPx()
            val step = 6.dp.toPx()
            var y = if (lead) step / 2 else size.height / 2
            val end = if (trail) size.height else size.height / 2
            while (y <= end) {
                drawCircle(rail, 1.dp.toPx(), Offset(x, y))
                y += step
            }
        }
        content()
    }
}

@Composable
private fun TimelineAnnotation(label: String, lead: Boolean, trail: Boolean, current: Boolean = false) {
    TimelineTrack(lead, trail) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp, 18.dp), contentAlignment = Alignment.Center) {
                if (current) Box(Modifier.size(8.dp).background(blush, CircleShape))
                else Box(Modifier.size(3.dp).background(unlit, CircleShape))
            }
            Spacer(Modifier.width(10.dp))
            if (current) Text(label.uppercase(), color = blush, style = figures.copy(fontSize = 11.sp, letterSpacing = 1.1.sp), maxLines = 1)
            else Text(label, color = fog, fontSize = 12.sp, maxLines = 1)
            if (current) {
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.weight(1f).height(4.dp)) {
                    val step = 5.dp.toPx()
                    var x = step / 2
                    while (x < size.width) {
                        drawCircle(unlit, 1.dp.toPx(), Offset(x, size.height / 2))
                        x += step
                    }
                }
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
        schedule == null -> "Loading"
        cached -> "Cached"
        current != null -> "Now"
        next != null -> "Free until next"
        tasks.isEmpty() -> "Nothing scheduled"
        else -> "Day complete"
    }
    Box(Modifier.fillMaxSize()) {
        Page(title = null, subtitle = null, header = {
            Overline(status, color = if (current != null) blush else fog)
            val target = current?.end ?: next?.start
            if (target != null) {
                val label = countdown(now, target)
                Text(label, style = dotHeadline(if (label.length <= 5) 46 else 34),
                    color = paper, maxLines = 1, softWrap = false)
            }
            current?.let {
                Text(it.task.title, color = paper, style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { open(it.task) }
                        .padding(horizontal = 6.dp, vertical = 2.dp))
                Text("until ${clockLabel.format(it.end.atZone(zone))}", color = fog, style = figures.copy(fontSize = 12.sp))
            }
        }) {
            if (current != null) {
                if (overview.active.size > 1) {
                    item { SectionLabel("Also ongoing · ${overview.active.size - 1}") }
                    overview.active.drop(1).forEach { activity -> item { TaskRow(activity.task, zone, open) } }
                }
            }
            if (next != null) {
                item { SectionLabel(if (current == null) "Up next" else "Next in ${countdown(now, next.start)}") }
                item { TaskRow(next.task, zone, open) }
            } else if (current != null) item {
                Text("Nothing after this", color = fog, fontSize = 12.sp)
            }
            item { QuietButton("Timeline", back) }
        }
        current?.let { activity ->
            DotRing(1f - activity.progress(now), Modifier.fillMaxSize(), inset = 3.dp)
        }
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
        Page("Colour", null) {
            for (color in listOf("day", "dawn", "sunshine", "nature", "night", "forest", "twilight", "midnight")) item {
                val selected = task.color?.lowercase() == color
                WristButton(onClick = { colors = false; review(TaskAction.Color(color)) }) {
                    Box(Modifier.size(14.dp).background(taskColor(color), CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(color.replaceFirstChar(Char::uppercase), modifier = Modifier.weight(1f))
                    if (selected) GlyphIcon(Glyph.Check, fog, size = 16.dp)
                }
            }
            item { QuietButton("Cancel", { colors = false }) }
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
    val done = task.completedAt != null
    val facts = listOfNotNull(
        task.day?.format(shortDate),
        "${task.duration} min".takeIf { task.duration > 0 && !task.inInbox && !task.allDay },
        "Repeats".takeIf { task.recurring },
        "Imported".takeIf { task.imported },
        "Shared".takeIf { task.shared },
    )
    Page(null, null, header = {
        TaskMedallion(taskIcon(task.symbol), accent, done = done, size = 36.dp)
        Spacer(Modifier.height(4.dp))
        Text(timeLabel(task, zone), color = if (done) fog else accent, style = figures.copy(fontSize = 13.sp), maxLines = 1)
        Text(task.title, color = if (done) fog else paper, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None)
        if (facts.isNotEmpty()) Text(facts.joinToString("  ·  ").uppercase(), color = fog, textAlign = TextAlign.Center,
            style = overline.copy(fontSize = 10.sp))
    }) {
        status?.let {
            item { Text(it, color = fog, textAlign = TextAlign.Center, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(0.8f)) }
        }
        if (needsRefresh) item { WristButton(enabled = !busy, onClick = refresh) { Text("Refresh task") } }
        if (editable || occurrenceEditable) item {
            val haptics = LocalHapticFeedback.current
            WristButton(primary = !done, enabled = !busy, onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                review(TaskAction.Completion(!done))
            }) {
                if (!done) { GlyphIcon(Glyph.Check, ink, size = 18.dp); Spacer(Modifier.width(8.dp)) }
                ActionLabel(if (occurrenceEditable) {
                    if (done) "Reopen this one" else "Complete this one"
                } else if (done) "Reopen" else "Complete")
            }
        }
        if (editable && !task.allDay) {
            item { SectionLabel("Schedule") }
            if (task.startIn(zone) != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WristButton(compact = true, enabled = !busy, onClick = { review(TaskAction.Delay(10)) }) { Text("Delay 10", style = figures) }
                        if (task.duration <= 1424) WristButton(compact = true, enabled = !busy, onClick = { review(TaskAction.Extend(15)) }) { Text("+15 min", style = figures) }
                    }
                }
                item { ValueButton("More time options", "Delay or extend", { adjusting = true }, enabled = !busy, glyph = Glyph.Clock) }
                item { ValueButton("Move to Inbox", "Unschedule", { review(TaskAction.MoveToInbox) }, enabled = !busy, glyph = Glyph.Inbox) }
            }
            item {
                ValueButton(if (task.inInbox) "Schedule" else "Reschedule", initial.format(stampLabel),
                    { scheduling = true }, enabled = !busy, glyph = Glyph.Today)
            }
        }
        if (!task.note.isNullOrBlank()) item { SectionLabel("Note") }
        task.note?.lineSequence()?.filter { it.isNotBlank() }?.forEach { note ->
            item { Text(note, color = paper, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(0.8f)) }
        }
        if (task.subtasks.isNotEmpty()) {
            val finished = task.subtasks.count { it.completedAt != null }
            item { SectionLabel("Subtasks · $finished/${task.subtasks.size}") }
            item { DotMeter(finished, task.subtasks.size.coerceAtMost(12), dot = 4.dp) }
            task.subtasks.forEach { subtask ->
                item {
                    val complete = subtask.completedAt != null
                    if (editable && subtask.id != null) {
                        WristButton(enabled = !busy, onClick = {
                            review(TaskAction.SubtaskCompletion(subtask.id, !complete))
                        }, modifier = Modifier.fillMaxWidth(0.86f)) { SubtaskLine(subtask.title, complete) }
                    } else {
                        Row(Modifier.fillMaxWidth(0.8f).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            SubtaskLine(subtask.title, complete)
                        }
                    }
                }
            }
        }
        if (editable) {
            item { SectionLabel("Edit") }
            item { ValueButton("Rename", task.title, {
                openText(TextPrompt("Rename task", task.title, false) { review(TaskAction.Rename(it)) })
            }, enabled = !busy, glyph = Glyph.Pencil) }
            item { ValueButton("Note", task.note?.takeIf { it.isNotBlank() }?.lineSequence()?.first() ?: "Add a note", {
                openText(TextPrompt("Edit note", task.note.orEmpty(), true) { review(TaskAction.Note(it)) })
            }, enabled = !busy, glyph = Glyph.Pencil) }
            item { ValueButton("Subtask", "Add one", {
                openText(TextPrompt("New subtask", "", false) { review(TaskAction.AddSubtask(it)) })
            }, enabled = !busy, glyph = Glyph.Plus) }
            item { ValueButton("Colour", task.color?.replaceFirstChar(Char::uppercase) ?: "Default", { colors = true }, enabled = !busy) }
            item { ValueButton("Icon", "${taskIcon(task.symbol)}  ${task.symbol ?: "None"}", { symbols = true }, enabled = !busy) }
            if (task.startIn(zone) != null) item {
                ValueButton("Structured alert", "Alert at start", { review(TaskAction.StartAlert(true)) }, enabled = !busy, glyph = Glyph.Bell)
            }
            if (task.alertTypes.isNotEmpty()) item {
                ValueButton("Clear alerts", task.alertTypes.joinToString(", "), { review(TaskAction.StartAlert(false)) }, enabled = !busy, glyph = Glyph.Bell)
            }
            item { Spacer(Modifier.height(6.dp)) }
            item { WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.Delete) }) {
                GlyphIcon(Glyph.Trash, blush, size = 18.dp); Spacer(Modifier.width(8.dp)); Text("Delete task")
            } }
        }
        if (occurrenceEditable) {
            item { SectionLabel("Delete") }
            item { WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.Delete) }) { Text("This occurrence") } }
            item {
                WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.FROM_THIS_DAY)) }) {
                    Text("From this date on")
                }
            }
            item {
                WristButton(destructive = true, enabled = !busy, onClick = { review(TaskAction.DeleteSeries(SeriesDeletionScope.ENTIRE_SERIES)) }) {
                    Text("Entire series")
                }
            }
        }
        if (!editable) task.alertTypes.forEach { alert -> item {
            Text("Alert · $alert", color = fog, fontSize = 12.sp)
        } }
        item { QuietButton("Back", onBack, enabled = !busy) }
    }
}

@Composable
private fun SubtaskLine(title: String, complete: Boolean) {
    // Checked is an inversion: white circle, black tick.
    Box(Modifier.size(18.dp).background(if (complete) paper else ink, CircleShape).border(1.5.dp, if (complete) paper else fog, CircleShape),
        contentAlignment = Alignment.Center) {
        if (complete) GlyphIcon(Glyph.Check, ink, size = 14.dp)
    }
    Spacer(Modifier.width(10.dp))
    Text(title, color = if (complete) fog else paper, maxLines = 2, overflow = TextOverflow.Ellipsis,
        textDecoration = if (complete) TextDecoration.LineThrough else TextDecoration.None)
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
        Page(draft.title, if (draft.pattern == null) "New task" else "New series",
            edge = EdgeAction(if (draft.pattern == null) "Create" else "Create") { create(draft) }) {
            item { Text(listOfNotNull(draft.pattern?.label, "${draft.duration} min").joinToString(" · "), color = fog, style = figures) }
            item { Text(draft.starts.format(stampLabel), color = paper, style = figures) }
            if (draft.pattern != null) item {
                Text(draft.endDay?.let { "Through ${it.format(shortDate)}" } ?: "No end date", color = fog)
            }
            item { QuietButton("Back", { confirming = false }) }
        }
        return
    }
    Page(draft.title, if (draft.pattern == null) "Schedule" else "Repeat schedule",
        edge = EdgeAction("Review") { confirming = true }) {
        val pattern = draft.pattern
        if (pattern != null) item {
            ValueButton("Repeats", pattern.label, {
                val patterns = RepeatPattern.entries
                update(draft.copy(pattern = patterns[(pattern.ordinal + 1) % patterns.size]))
            }, glyph = Glyph.Repeat)
        }
        item { ValueButton("Starts", draft.starts.format(stampLabel), { choosingTime = true }, glyph = Glyph.Today) }
        item {
            val durations = listOf(10, 15, 20, 30, 45, 60)
            ValueButton("Duration", "${draft.duration} min", {
                update(draft.copy(duration = durations[(durations.indexOf(draft.duration) + 1) % durations.size]))
            }, glyph = Glyph.Clock)
        }
        if (pattern != null) item {
            ValueButton("Ends", draft.endDay?.format(shortDate) ?: "Never", {
                val first = draft.starts.toLocalDate()
                val ends = listOf(first.plusWeeks(1), first.plusWeeks(4), first.plusMonths(3), null)
                update(draft.copy(endDay = ends[(ends.indexOf(draft.endDay) + 1) % ends.size]))
            })
        }
        item { QuietButton("Cancel", back) }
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
    Page(category ?: "Icon", if (category == null) "Choose a category" else null) {
        if (category == null) {
            for (name in listOf("Office", "School", "Activities", "Health", "Food & Drinks", "Household",
                "Transport", "Nature", "Digital & Apps", "Symbols")) item {
                WristButton(onClick = { category = name }) { Text(name, modifier = Modifier.weight(1f)); GlyphIcon(Glyph.Right, fog, size = 14.dp) }
            }
        } else {
            val choices = codes
            when {
                failed -> item { Text("Couldn’t load icons.", color = fog) }
                choices == null -> item { Text("Loading…", color = fog) }
                choices.isEmpty() -> item { Text("No icons available.", color = fog) }
                else -> choices.forEach { code ->
                    item { WristButton(onClick = { select(code) }) {
                        Text(taskIcon(code), color = paper, modifier = Modifier.width(22.dp))
                        Text(code, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } }
                }
            }
        }
        item { QuietButton("Back", { if (category == null) back() else category = null }) }
    }
}

@Composable
private fun AdjustTime(duration: Int, select: (TaskAction) -> Unit, back: () -> Unit) {
    val amounts = listOf(5, 10, 15, 30)
    Page("Adjust time", null) {
        item { SectionLabel("Start later") }
        amounts.chunked(2).forEach { pair -> item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { minutes ->
                    WristButton(compact = true, modifier = Modifier.width(76.dp), onClick = { select(TaskAction.Delay(minutes)) }) {
                        Text("+$minutes min", style = figures)
                    }
                }
            }
        } }
        val extend = amounts.filter { duration + it <= 1439 }
        if (extend.isNotEmpty()) {
            item { SectionLabel("Make longer") }
            extend.chunked(2).forEach { pair -> item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { minutes ->
                        WristButton(compact = true, modifier = Modifier.width(76.dp), onClick = { select(TaskAction.Extend(minutes)) }) {
                            Text("+$minutes min", style = figures)
                        }
                    }
                }
            } }
        }
        item { QuietButton("Back", back) }
    }
}

private enum class PickerMode { DATE, TIME }

@Composable
private fun EditDateTime(initial: LocalDateTime, choose: (LocalDateTime) -> Unit, cancel: () -> Unit) {
    var stamp by remember { mutableStateOf(initial) }
    var mode by remember { mutableStateOf<PickerMode?>(null) }
    BackHandler(enabled = mode != null) { mode = null }
    when (mode) {
        PickerMode.DATE -> {
            DatePicker(initialDate = stamp.toLocalDate(), onDatePicked = { stamp = it.atTime(stamp.toLocalTime()); mode = null })
            return
        }
        PickerMode.TIME -> {
            TimePicker(initialTime = stamp.toLocalTime(), onTimePicked = { stamp = stamp.toLocalDate().atTime(it); mode = null })
            return
        }
        null -> Unit
    }
    Page(null, null, edge = EdgeAction("Review") { choose(stamp) }, header = {
        Overline("Start", color = fog)
        Text(stamp.format(clockLabel), style = dotHeadline(44), color = paper)
        Text(stamp.toLocalDate().format(shortDate), color = fog, fontSize = 13.sp)
    }) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WristButton(compact = true, modifier = Modifier.width(76.dp), onClick = { mode = PickerMode.DATE }) { Text("Date") }
                WristButton(compact = true, modifier = Modifier.width(76.dp), onClick = { mode = PickerMode.TIME }) { Text("Time") }
            }
        }
        item { SectionLabel("Quick") }
        item {
            ValueButton("Start now", clockLabel.format(LocalDateTime.now()), {
                choose(LocalDateTime.now().withSecond(0).withNano(0))
            }, glyph = Glyph.Now)
        }
        item {
            ValueButton("Tomorrow", "at ${stamp.format(clockLabel)}", {
                choose(LocalDate.now().plusDays(1).atTime(stamp.toLocalTime()))
            }, glyph = Glyph.Right)
        }
        item { QuietButton("Cancel", cancel) }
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
    val destructive = edit.action == TaskAction.Delete || edit.action is TaskAction.DeleteSeries
    // Completing a task lights the whole bezel ring once before the change is applied, like a Glyph confirmation.
    val completing = (edit.action as? TaskAction.Completion)?.completed == true ||
        (edit.action as? TaskAction.SubtaskCompletion)?.completed == true
    var flashing by remember(edit) { mutableStateOf(false) }
    LaunchedEffect(flashing) {
        if (flashing) {
            delay(320)
            apply()
        }
    }
    Page(title, edit.task.title,
        ring = if (flashing) 1f else null,
        edge = EdgeAction(if (destructive) "Delete" else "Apply", destructive = destructive, enabled = !flashing,
            onClick = { if (completing) flashing = true else apply() })) {
        if (edit.task.recurring) item {
            val scope = (edit.action as? TaskAction.DeleteSeries)?.scope
            val explanation = when (scope) {
                SeriesDeletionScope.ENTIRE_SERIES -> "This deletes the entire series, including past and future occurrences."
                SeriesDeletionScope.FROM_THIS_DAY -> "This deletes ${edit.task.day} and every later occurrence."
                null -> "Only this occurrence on ${edit.task.day}."
            }
            Text(explanation, modifier = Modifier.fillMaxWidth(0.8f), textAlign = TextAlign.Center, color = fog,
                style = MaterialTheme.typography.bodySmall)
        }
        val newText = when (val action = edit.action) {
            is TaskAction.Rename -> action.title
            is TaskAction.Note -> action.text.ifBlank { "Clear note" }
            is TaskAction.AddSubtask -> action.title
            is TaskAction.Symbol -> "${taskIcon(action.code)}  ${action.code}"
            is TaskAction.Color -> action.value.replaceFirstChar(Char::uppercase)
            is TaskAction.StartAlert -> "This replaces the current Structured alerts for this task."
            else -> null
        }
        newText?.let { item { Text(it, modifier = Modifier.fillMaxWidth(0.8f), textAlign = TextAlign.Center, color = paper) } }
        if (edit.action is TaskAction.SubtaskCompletion) {
            edit.task.subtasks.firstOrNull { it.id == edit.action.id }?.let { subtask ->
                item { Text(subtask.title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.8f)) }
            }
        }
        val start = edit.placement.start?.atZone(edit.zone)
        val end = edit.placement.end?.atZone(edit.zone)
        if (edit.changesTiming && start != null && end != null) {
            item { Text(start.format(stampLabel), color = paper, style = figures.copy(fontSize = 14.sp)) }
            item { Text("ends ${end.format(stampLabel)}", color = fog, style = figures.copy(fontSize = 12.sp)) }
        }
        if (edit.overlaps.isNotEmpty()) {
            item {
                Text("Overlaps ${edit.overlaps.size} ${if (edit.overlaps.size == 1) "task" else "tasks"}", color = blush,
                    textAlign = TextAlign.Center, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(0.8f))
            }
        }
        item { QuietButton("Cancel", cancel) }
    }
}

@Composable
private fun ChooseDate(initial: LocalDate, choose: (LocalDate?) -> Unit) {
    DatePicker(initialDate = initial, onDatePicked = { choose(it) })
}

@Composable
private fun Settings(
    schedule: DaySchedule?, message: String, busy: Boolean, privateTiles: Boolean,
    options: WatchOptions, onOptions: (WatchOptions) -> Unit, refresh: (Boolean) -> Unit,
    signOut: () -> Unit, hideTitles: () -> Unit, back: () -> Unit
) {
    var confirming by remember { mutableStateOf(false) }
    if (confirming) {
        BackHandler { confirming = false }
        Page("Sign out?", "This clears the watch’s cached schedule.",
            edge = EdgeAction("Sign out", destructive = true, onClick = signOut)) {
            item { QuietButton("Cancel", { confirming = false }) }
        }
        return
    }
    Page("Settings", message.takeUnless { it == "Connected" }) {
        item { SectionLabel("Sync") }
        item {
            ValueButton("Refresh now", schedule?.let { "Synced ${clockLabel.format(it.fetchedAt.atZone(it.zone))}" } ?: "Not synced yet",
                { refresh(false) }, enabled = !busy, glyph = Glyph.Refresh)
        }
        item {
            val rates = listOf(30, 60, 120, 0)
            ValueButton("Auto sync", if (options.syncMinutes == 0) "Off" else "Every ${options.syncMinutes} min", {
                onOptions(options.copy(syncMinutes = rates[(rates.indexOf(options.syncMinutes) + 1) % rates.size]))
            }, glyph = Glyph.Sync)
        }
        item { SectionLabel("Reminders") }
        item { WristSwitch("Watch reminders", options.reminders, { onOptions(options.copy(reminders = it)) }) }
        if (options.reminders) {
            item {
                Text("Turn these off if Structured already sends alerts to the watch.", color = fog,
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.8f))
            }
            item { WristSwitch("At start", options.start, { onOptions(options.copy(start = it)) }) }
            item {
                val offsets = listOf(0, 5, 10, 15, 30)
                ValueButton("Early alert", if (options.advance == 0) "Off" else "${options.advance} min before", {
                    onOptions(options.copy(advance = offsets[(offsets.indexOf(options.advance) + 1) % offsets.size]))
                })
            }
            item { WristSwitch("Near the end", options.nearFinish, { onOptions(options.copy(nearFinish = it)) }) }
            item { WristSwitch("At the end", options.finish, { onOptions(options.copy(finish = it)) }) }
            item { WristSwitch("Between tasks", options.transition, { onOptions(options.copy(transition = it)) }) }
            item { WristSwitch("Quiet hours", options.quiet, { onOptions(options.copy(quiet = it)) }, detail = "22:00–07:00") }
            item { WristSwitch("Hide titles", options.privateAlerts, { onOptions(options.copy(privateAlerts = it)) }, detail = "In notifications") }
            item { WristSwitch("Vibrate", options.vibrate, { onOptions(options.copy(vibrate = it)) }) }
        }
        item { SectionLabel("Tiles") }
        item { WristSwitch("Hide titles", privateTiles, { hideTitles() }, detail = "On tiles") }
        if (BuildConfig.DEBUG) {
            item { SectionLabel("Debug") }
            item { WristButton(enabled = !busy, onClick = { refresh(true) }) { Text("Test renewal") } }
        }
        item { SectionLabel("Account") }
        item { WristButton(destructive = true, enabled = !busy, onClick = { confirming = true }) { Text("Sign out") } }
        item { QuietButton("Back", back) }
    }
}

internal data class EdgeAction(
    val label: String?,
    val glyph: Glyph? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val description: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun WristEdgeButton(action: EdgeAction) {
    val haptics = LocalHapticFeedback.current
    EdgeButton(
        onClick = {
            haptics.performHapticFeedback(if (action.destructive) HapticFeedbackType.LongPress else HapticFeedbackType.Confirm)
            action.onClick()
        },
        enabled = action.enabled,
        modifier = action.description?.let { Modifier.semantics { contentDescription = it } } ?: Modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (action.destructive) wine else paper,
            contentColor = if (action.destructive) blush else ink,
            disabledContainerColor = panel, disabledContentColor = smoke
        )
    ) {
        action.glyph?.let { GlyphIcon(it, if (action.destructive) blush else ink, size = 22.dp) }
        action.label?.let { ActionLabel(it) }
    }
}

@Composable
private fun Page(
    title: String?, subtitle: String?,
    edge: EdgeAction? = null,
    ring: Float? = null,
    ringFlash: Float = 0f,
    header: (@Composable () -> Unit)? = null,
    content: ScalingLazyListScope.() -> Unit
) {
    val state = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val body: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            autoCentering = null,
            modifier = Modifier.fillMaxSize().background(ink),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Column(Modifier.fillMaxWidth(0.8f).padding(bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    header?.invoke()
                    title?.let {
                        Text(it, style = titleStyle, color = paper, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    subtitle?.let {
                        Text(it, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = fog)
                    }
                }
            }
            content()
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (edge != null) ScreenScaffold(scrollState = state, edgeButton = { WristEdgeButton(edge) }) { body(it) }
        else ScreenScaffold(scrollState = state) { body(it) }
        ring?.let { DotRing(it, Modifier.fillMaxSize(), inset = 3.dp, flash = ringFlash) }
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
    val raw = value?.takeIf { it.matches(Regex("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})")) } ?: return fog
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
            .verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        Overline(prompt.title, color = fog)
        BasicTextField(
            value = value,
            onValueChange = { value = it.take(if (prompt.note) 4000 else 240) },
            singleLine = !prompt.note,
            maxLines = if (prompt.note) 4 else 1,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = paper),
            cursorBrush = SolidColor(paper),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(panel).border(1.dp, rail, RoundedCornerShape(14.dp))
                .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 13.dp)
                .semantics { contentDescription = "Task text" }
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Enter && !event.isShiftPressed && valid) {
                        if (event.type == KeyEventType.KeyUp) submit()
                        true
                    } else false
                },
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(if (prompt.note) "Note" else "Title", color = fog)
                    field()
                }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.Left, "Cancel", ::finish)
            RoundButton(Glyph.Check, "Continue", ::submit, enabled = valid, accent = true)
        }
    }
}
