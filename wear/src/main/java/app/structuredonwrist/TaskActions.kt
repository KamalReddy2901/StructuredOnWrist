package app.structuredonwrist

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

internal sealed interface TaskAction {
    data class Completion(val completed: Boolean) : TaskAction
    data class SubtaskCompletion(val id: String, val completed: Boolean) : TaskAction
    data class Delay(val minutes: Int) : TaskAction
    data class Extend(val minutes: Int) : TaskAction
    data class Schedule(val time: LocalDateTime) : TaskAction
    data object MoveToInbox : TaskAction
    data class Rename(val title: String) : TaskAction
    data class Note(val text: String) : TaskAction
    data class AddSubtask(val title: String) : TaskAction
    data object Delete : TaskAction
    data class Color(val value: String) : TaskAction
    data class StartAlert(val enabled: Boolean) : TaskAction
}

internal data class TaskWrite(val tool: String, val arguments: JSONObject)
internal data class TaskPlacement(val day: LocalDate?, val start: Instant?, val duration: Int) {
    val end get() = start?.plusSeconds(duration * 60L)
}

internal data class TaskEdit(
    val task: ScheduledTask,
    val sourceDay: LocalDate?,
    val zone: ZoneId,
    val action: TaskAction,
    val placement: TaskPlacement,
    val overlaps: Map<String, Long> = emptyMap()
) {
    val changesTiming get() = action is TaskAction.Delay || action is TaskAction.Schedule ||
        action is TaskAction.Extend || action == TaskAction.MoveToInbox
}

internal data class TaskEditResult(val snapshot: DaySchedule, val task: ScheduledTask?)

internal fun ScheduledTask.canEdit(): Boolean =
    id?.matches(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) == true &&
        !recurring && !shared && !imported && !hidden

internal fun planTaskEdit(task: ScheduledTask, sourceDay: LocalDate?, zone: ZoneId, action: TaskAction): TaskEdit {
    if (!task.canEdit()) throw AppError("This task is read-only on the watch.")
    if ((action is TaskAction.Delay || action is TaskAction.Schedule) && task.duration > 1439) {
        throw AppError("This task’s duration is outside Structured’s rescheduling limits.")
    }
    val start = task.startIn(zone)
    val original = TaskPlacement(sourceDay, start, task.duration)
    val target = when (action) {
        is TaskAction.Completion, TaskAction.Delete, is TaskAction.Color -> original
        is TaskAction.StartAlert -> {
            if (action.enabled && start == null) throw AppError("A start alert needs a timed task.")
            original
        }
        is TaskAction.Rename -> {
            if (action.title.isBlank()) throw AppError("Enter a task title.")
            original
        }
        is TaskAction.AddSubtask -> {
            if (action.title.isBlank()) throw AppError("Enter a subtask title.")
            original
        }
        is TaskAction.Note -> original
        is TaskAction.SubtaskCompletion -> {
            if (task.subtasks.none { it.id == action.id }) throw AppError("This subtask is no longer available.")
            original
        }
        is TaskAction.Delay -> {
            if (start == null) throw AppError("Schedule this task before delaying it.")
            val moved = start.plusSeconds(action.minutes * 60L)
            TaskPlacement(moved.atZone(zone).toLocalDate(), moved, task.duration)
        }
        is TaskAction.Extend -> {
            val duration = task.duration + action.minutes
            if (start == null || duration !in 1..1439) throw AppError("The new duration is outside Structured’s limits.")
            original.copy(duration = duration)
        }
        is TaskAction.Schedule -> {
            if (task.allDay) throw AppError("Only timed and inbox tasks can be rescheduled here.")
            val offset = zone.rules.getValidOffsets(action.time).singleOrNull()
                ?: throw AppError("Choose another time because the clocks change here.")
            TaskPlacement(action.time.toLocalDate(), action.time.toInstant(offset),
                if (task.inInbox && task.duration == 0) 15 else task.duration)
        }
        TaskAction.MoveToInbox -> {
            if (task.allDay || task.inInbox) throw AppError("This task cannot be moved to Inbox here.")
            TaskPlacement(null, null, task.duration)
        }
    }
    return TaskEdit(task, sourceDay, zone, action, target)
}

internal fun TaskEdit.toWrite(): TaskWrite {
    val args = JSONObject().put("id", task.id)
    val tool = when (val action = action) {
        is TaskAction.Completion -> if (action.completed) "complete_task" else {
            args.put("is_completed", false)
            "update_task"
        }
        is TaskAction.SubtaskCompletion -> {
            args.put("operations", JSONArray().put(JSONObject()
                .put("op", "set_completed").put("id", action.id).put("is_completed", action.completed)))
            "edit_subtasks"
        }
        is TaskAction.Delay, is TaskAction.Schedule -> {
            val storedZone = task.timezone?.let {
                runCatching { ZoneId.of(it) }.getOrNull() ?: throw AppError("This task’s timezone could not be read.")
            } ?: zone
            val local = requireNotNull(placement.start).atZone(storedZone)
            if (storedZone.rules.getValidOffsets(local.toLocalDateTime()).size != 1) {
                throw AppError("Choose another time because the task’s clocks change here.")
            }
            args.put("day", local.toLocalDate().toString())
                .put("start_time", local.toLocalTime().toSecondOfDay() / 3600.0)
            if (task.inInbox) args.put("is_in_inbox", false)
            "update_task"
        }
        is TaskAction.Extend -> {
            args.put("duration", placement.duration)
            "update_task"
        }
        is TaskAction.Rename -> {
            args.put("title", action.title)
            "update_task"
        }
        is TaskAction.Note -> {
            args.put("note", action.text)
            "update_task"
        }
        is TaskAction.AddSubtask -> {
            args.put("operations", JSONArray().put(JSONObject().put("op", "add").put("title", action.title)))
            "edit_subtasks"
        }
        is TaskAction.Color -> {
            args.put("color", action.value)
            "update_task"
        }
        is TaskAction.StartAlert -> {
            args.put("alerts", JSONArray().put(JSONObject().put("type", if (action.enabled) "start" else "none")))
            "update_task"
        }
        TaskAction.Delete -> "delete_task"
        TaskAction.MoveToInbox -> {
            args.put("is_in_inbox", true)
            "update_task"
        }
    }
    return TaskWrite(tool, args)
}

internal fun TaskEdit.matches(task: ScheduledTask?): Boolean {
    if (action == TaskAction.Delete) return task == null
    if (task?.id != this.task.id || task == null) return false
    return when (val action = action) {
        is TaskAction.Completion -> (task.completedAt != null) == action.completed
        is TaskAction.SubtaskCompletion -> task.subtasks.any {
            it.id == action.id && (it.completedAt != null) == action.completed
        }
        TaskAction.MoveToInbox -> task.inInbox
        is TaskAction.Rename -> task.title == action.title
        is TaskAction.Note -> task.note.orEmpty() == action.text
        is TaskAction.AddSubtask -> task.subtasks.any { item ->
            item.title == action.title && item.id != null && this.task.subtasks.none { it.id == item.id }
        }
        is TaskAction.Color -> task.color.equals(action.value, ignoreCase = true)
        is TaskAction.StartAlert -> if (action.enabled) task.alertTypes == listOf("At start") else task.alertTypes.isEmpty()
        TaskAction.Delete -> false
        is TaskAction.Extend -> task.duration == placement.duration
        is TaskAction.Delay, is TaskAction.Schedule -> !task.inInbox &&
            task.startIn(zone) == placement.start && task.duration == placement.duration
    }
}

internal class TaskEditor(
    private val read: suspend (LocalDate?, ZoneId) -> DaySchedule,
    private val write: suspend (TaskWrite) -> Unit,
    private val invalidate: (LocalDate?, ZoneId) -> Unit = { _, _ -> }
) {
    suspend fun review(expected: ScheduledTask, source: LocalDate?, zone: ZoneId, action: TaskAction): TaskEdit {
        val snapshots = mutableMapOf<LocalDate?, DaySchedule>()
        suspend fun load(day: LocalDate?) = snapshots[day] ?: read(day, zone).also { snapshots[day] = it }
        val sourceView = load(source)
        val fresh = sourceView.tasks.singleOrNull { it.id == expected.id }
            ?: throw AppError("This task moved or was removed. Refresh the schedule.")
        if (fresh != expected) throw AppError("This task changed in Structured. Refresh and review it again.")
        val edit = planTaskEdit(fresh, source, zone, action)
        edit.toWrite()
        val start = edit.placement.start
        val end = edit.placement.end
        if (!edit.changesTiming || start == null || end == null || start == end) return edit
        // Check the previous day for activities that run past midnight.
        val date = start.atZone(zone).toLocalDate()
        val endDate = end.minusNanos(1).atZone(zone).toLocalDate()
        val dates = linkedSetOf(date.minusDays(1), date, endDate)
        val neighbors = dates.flatMap { load(it).tasks }
        return edit.copy(overlaps = increasedOverlaps(edit, neighbors))
    }

    suspend fun apply(reviewed: TaskEdit): TaskEditResult {
        val current = review(reviewed.task, reviewed.sourceDay, reviewed.zone, reviewed.action)
        if (current.overlaps != reviewed.overlaps) {
            throw AppError("Overlaps changed. Review the edit again before applying.")
        }
        val request = current.toWrite()
        val source = current.sourceDay
        val destination = current.placement.day
        invalidate(source, current.zone)
        if (destination != source) invalidate(destination, current.zone)
        val acknowledged = try {
            write(request)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The request may have applied before the connection failed. Reconcile with a read.
            false
        }
        val snapshot = try {
            read(destination, current.zone)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw AppError("Couldn’t confirm the edit. Refresh before trying again.")
        }
        if (destination != source) {
            try {
                read(source, current.zone)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Its previous snapshot was already invalidated.
            }
        }
        val found = snapshot.tasks.singleOrNull { it.id == current.task.id }
        if (!current.matches(found) || (current.action == TaskAction.Delete && !acknowledged)) {
            throw AppError("Couldn’t confirm the edit. Refresh before trying again.")
        }
        return TaskEditResult(snapshot, found)
    }
}

internal fun increasedOverlaps(edit: TaskEdit, neighbors: List<ScheduledTask>): Map<String, Long> {
    val before = edit.task.startIn(edit.zone)
    val beforeEnd = edit.task.endIn(edit.zone)
    val after = edit.placement.start
    val afterEnd = edit.placement.end
    fun seconds(a: Instant?, b: Instant?, c: Instant, d: Instant): Long =
        if (a == null || b == null) 0 else Duration.between(maxOf(a, c), minOf(b, d)).seconds.coerceAtLeast(0)
    return neighbors.mapNotNull { other ->
        if ((other.id != null && other.id == edit.task.id) || other.completedAt != null) return@mapNotNull null
        val id = other.identity ?: return@mapNotNull null
        val start = other.startIn(edit.zone) ?: return@mapNotNull null
        val end = other.endIn(edit.zone) ?: return@mapNotNull null
        val increase = seconds(after, afterEnd, start, end) - seconds(before, beforeEnd, start, end)
        if (increase > 0) id to increase else null
    }.toMap()
}
