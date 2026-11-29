package app.structuredonwrist

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ClockOverviewTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 11, 30)
    private val tasks = parseSchedule(JSONObject("""
        {"tasks":[
          {"id":"a","title":"First","start_time":8,"duration":60},
          {"id":"b","title":"Overlap","start_time":8.5,"duration":60},
          {"id":"c","title":"Completed","start_time":8,"duration":60,"completed_at":"2026-11-30T07:00:00Z"},
          {"id":"d","title":"Next","start_time":10,"duration":30},
          {"id":"e","title":"All day","is_all_day":true},
          {"id":"f","title":"Instant","start_time":7,"duration":0}
        ]}
    """.trimIndent()), day, zone).tasks

    @Test fun keepsOverlapsAndExcludesCompletedActivities() {
        val now = Instant.parse("2026-11-30T08:45:00Z")
        val result = clockOverview(tasks, zone, now)
        assertEquals(listOf("a", "b"), result.active.map { it.task.id })
        assertEquals("d", result.upcoming.first().task.id)
        assertEquals(0.75f, result.active.first().progress(now), 0.0001f)
        assertEquals("15:00", countdown(now, result.active.first().end))
    }

    @Test fun transitionsAtBoundariesWithoutChangingCompletion() {
        val result = clockOverview(tasks, zone, Instant.parse("2026-11-30T09:00:00Z"))
        assertEquals(listOf("b"), result.active.map { it.task.id })
        assertEquals(null, tasks.first { it.id == "a" }.completedAt)
        val gap = clockOverview(tasks, zone, Instant.parse("2026-11-30T09:30:00Z"))
        assertTrue(gap.active.isEmpty())
        assertEquals("d", gap.upcoming.single().task.id)
    }
}
