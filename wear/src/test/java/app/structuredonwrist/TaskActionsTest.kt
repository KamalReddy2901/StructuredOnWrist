package app.structuredonwrist

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TaskActionsTest {
    private val day = LocalDate.of(2026, 11, 30)
    private val zone = ZoneId.of("Asia/Kolkata")
    private val id = "d87e5587-1a5a-4635-8fe5-78190e848ab6"
    private val subId = "4486334a-44f0-4d52-9db9-c2ca9e2d6fac"
    private val task = parseSchedule(JSONObject().put("tasks", JSONArray().put(JSONObject()
        .put("id", id).put("title", "Synthetic task").put("day", day.toString())
        .put("start_time", 22.5).put("duration", 20).put("timezone", zone.id)
        .put("subtasks", JSONArray().put(JSONObject().put("id", subId).put("title", "Synthetic subtask"))))),
        day, zone).tasks.single()

    @Test fun completionAndReopeningHaveTargetedParameters() {
        val complete = planTaskEdit(task, day, zone, TaskAction.Completion(true)).toWrite()
        assertEquals("complete_task", complete.tool)
        assertEquals(setOf("id"), complete.arguments.keys().asSequence().toSet())
        val reopen = planTaskEdit(task, day, zone, TaskAction.Completion(false)).toWrite()
        assertEquals("update_task", reopen.tool)
        assertEquals(setOf("id", "is_completed"), reopen.arguments.keys().asSequence().toSet())
        assertFalse(reopen.arguments.getBoolean("is_completed"))
    }

    @Test fun subtaskWritesOnlyOneOperation() {
        val write = planTaskEdit(task, day, zone, TaskAction.SubtaskCompletion(subId, true)).toWrite()
        assertEquals("edit_subtasks", write.tool)
        assertEquals(setOf("id", "operations"), write.arguments.keys().asSequence().toSet())
        val ops = write.arguments.getJSONArray("operations")
        assertEquals(1, ops.length())
        val op = ops.getJSONObject(0)
        assertEquals(subId, op.getString("id"))
        assertEquals("set_completed", op.getString("op"))
        assertTrue(op.getBoolean("is_completed"))
    }

    @Test fun delayCrossesMidnightWithoutSendingDuration() {
        val moved = planTaskEdit(task.copy(startHours = 23.95), day, zone, TaskAction.Delay(10))
        val write = moved.toWrite()
        assertEquals(day.plusDays(1), moved.placement.day)
        assertEquals(day.plusDays(1).toString(), write.arguments.getString("day"))
        assertEquals(7 / 60.0, write.arguments.getDouble("start_time"), 1e-9)
        assertFalse(write.arguments.has("duration"))
    }

    @Test fun schedulingPreservesExplicitZoneAndConvertsProposedLocalTime() {
        val planned = planTaskEdit(task.copy(timezone = "America/New_York"), day, zone,
            TaskAction.Schedule(LocalDateTime.of(2026, 11, 30, 6, 0)))
        val write = planned.toWrite().arguments
        assertEquals("2026-11-29", write.getString("day"))
        assertEquals(19.5, write.getDouble("start_time"), 1e-9)
        assertFalse(write.has("timezone"))
    }

    @Test fun inboxMovesAndDurationOnlySendRequestedFields() {
        val inbox = planTaskEdit(task, day, zone, TaskAction.MoveToInbox).toWrite()
        assertEquals(setOf("id", "is_in_inbox"), inbox.arguments.keys().asSequence().toSet())
        assertTrue(inbox.arguments.getBoolean("is_in_inbox"))
        val extend = planTaskEdit(task, day, zone, TaskAction.Extend(15)).toWrite()
        assertEquals(setOf("id", "duration"), extend.arguments.keys().asSequence().toSet())
        assertEquals(35, extend.arguments.getInt("duration"))
        val scheduled = planTaskEdit(task.copy(inInbox = true, day = null, startHours = null, duration = 0),
            null, zone, TaskAction.Schedule(day.atTime(12, 0)))
        assertEquals(15, scheduled.placement.duration)
        assertFalse(scheduled.toWrite().arguments.getBoolean("is_in_inbox"))
    }

    @Test fun inboxReadDoesNotTurnAScheduledRecordIntoAnInboxTask() {
        val payload = JSONObject("""{"tasks":[{"title":"Scheduled","is_in_inbox":false}]}""")
        assertTrue(parseSchedule(payload, null, zone).tasks.isEmpty())
    }

    @Test fun unsupportedTasksCannotBeEdited() {
        for (blocked in listOf(task.copy(shared = true), task.copy(imported = true),
            task.copy(recurringFlag = true), task.copy(hidden = true), task.copy(id = null))) {
            assertThrows(AppError::class.java) { planTaskEdit(blocked, day, zone, TaskAction.Completion(true)) }
        }
    }

    @Test fun reviewReportsNewAndLongerOverlaps() {
        val extension = planTaskEdit(task, day, zone, TaskAction.Extend(15))
        val other = task.copy(id = subId, startHours = 23.0)
        assertEquals(mapOf(subId to 300L), increasedOverlaps(extension, listOf(task, other)))
        assertEquals(emptyMap<String, Long>(), increasedOverlaps(extension, listOf(task, other.copy(completedAt = "done"))))
    }

    @Test fun changedTaskStopsBeforeWrite() = runBlocking {
        var writes = 0
        var actual = task
        val editor = TaskEditor({ date, tz -> snapshot(actual, date, tz) }, { writes++ })
        val reviewed = editor.review(task, day, zone, TaskAction.Completion(true))
        actual = task.copy(duration = 42)
        assertTrue(runCatching { editor.apply(reviewed) }.exceptionOrNull() is AppError)
        assertEquals(0, writes)
    }

    @Test fun longerOverlapWithSameTaskRequiresAnotherReview() = runBlocking {
        var writes = 0
        var other = task.copy(id = subId, startHours = 23.0)
        val editor = TaskEditor({ date, tz ->
            snapshot(task, date, tz).copy(tasks = if (date == day) listOf(task, other) else emptyList())
        }, { writes++ })
        val reviewed = editor.review(task, day, zone, TaskAction.Extend(15))
        other = other.copy(startHours = 22.95)
        assertTrue(runCatching { editor.apply(reviewed) }.exceptionOrNull() is AppError)
        assertEquals(0, writes)
    }

    @Test fun timeoutIsReconciledWithoutReplayingTheWrite() = runBlocking {
        var writes = 0
        var actual = task
        val editor = TaskEditor({ date, tz -> snapshot(actual, date, tz) }, {
            writes++
            actual = task.copy(completedAt = "2026-11-30T10:00:00Z")
            throw IOException("response lost")
        })
        val reviewed = editor.review(task, day, zone, TaskAction.Completion(true))
        assertNotNull(editor.apply(reviewed).task?.completedAt)
        assertEquals(1, writes)
    }

    @Test fun unsuccessfulWriteRemainsUnconfirmed() = runBlocking {
        val editor = TaskEditor({ date, tz -> snapshot(task, date, tz) }, { throw IOException() })
        val reviewed = editor.review(task, day, zone, TaskAction.Completion(true))
        assertTrue(runCatching { editor.apply(reviewed) }.exceptionOrNull() is AppError)
    }

    @Test fun absentTaskWithLostDeleteResponseStaysUnconfirmed() = runBlocking {
        var deleted = false
        val editor = TaskEditor({ date, tz ->
            snapshot(task, date, tz).let { if (deleted) it.copy(tasks = emptyList()) else it }
        }, {
            deleted = true
            throw IOException("response lost")
        })
        val reviewed = editor.review(task, day, zone, TaskAction.Delete)
        assertTrue(runCatching { editor.apply(reviewed) }.exceptionOrNull() is AppError)
    }

    @Test fun textActionsSendOnlyTargetedFields() {
        val note = planTaskEdit(task, day, zone, TaskAction.Note("")).toWrite()
        assertEquals(setOf("id", "note"), note.arguments.keys().asSequence().toSet())
        assertEquals("", note.arguments.getString("note"))
        val add = planTaskEdit(task, day, zone, TaskAction.AddSubtask("One more")).toWrite()
        val op = add.arguments.getJSONArray("operations").getJSONObject(0)
        assertEquals("add", op.getString("op"))
        assertEquals("One more", op.getString("title"))
    }

    @Test fun recurringActionsAddressOnlyOnePrivateOccurrence() {
        val occurrence = task.copy(id = null, recurringId = id, recurringFlag = true)
        val complete = planTaskEdit(occurrence, day, zone, TaskAction.Completion(true)).toWrite()
        assertEquals("complete_task", complete.tool)
        assertEquals(id, complete.arguments.getString("recurring_id"))
        assertEquals(day.toString(), complete.arguments.getString("day"))
        assertFalse(complete.arguments.has("id"))
        val reopened = planTaskEdit(occurrence, day, zone, TaskAction.Completion(false)).toWrite()
        assertFalse(reopened.arguments.getBoolean("is_completed"))
        val deletion = planTaskEdit(occurrence, day, zone, TaskAction.Delete).toWrite()
        assertEquals("this", deletion.arguments.getString("delete_scope"))
        val future = planTaskEdit(occurrence, day, zone,
            TaskAction.DeleteSeries(SeriesDeletionScope.FROM_THIS_DAY)).toWrite()
        assertEquals("future", future.arguments.getString("delete_scope"))
        assertEquals(day.toString(), future.arguments.getString("day"))
        val whole = planTaskEdit(occurrence, day, zone,
            TaskAction.DeleteSeries(SeriesDeletionScope.ENTIRE_SERIES)).toWrite()
        assertEquals("all", whole.arguments.getString("delete_scope"))
        assertFalse(whole.arguments.has("day"))
        assertThrows(AppError::class.java) {
            planTaskEdit(occurrence.copy(shared = true), day, zone, TaskAction.Delete)
        }
        assertThrows(AppError::class.java) {
            planTaskEdit(occurrence.copy(timezone = "America/New_York"), day, zone, TaskAction.Delete)
        }
        assertThrows(AppError::class.java) {
            planTaskEdit(occurrence, day, zone, TaskAction.Rename("Series"))
        }
    }

    private fun snapshot(task: ScheduledTask, date: LocalDate?, tz: ZoneId) =
        DaySchedule(date, listOf(task), tz, java.time.Instant.EPOCH)
}
