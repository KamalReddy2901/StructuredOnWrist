package app.structuredonwrist

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WatchSyncTest {
    private val day = LocalDate.parse("2026-11-30")
    private val zone = ZoneId.of("Asia/Kolkata")
    private val before = Instant.parse("2026-11-30T03:00:00Z")

    private fun schedule(more: String = "") = parseSchedule(JSONObject("""
        {"tasks":[{"recurring_id":"series","day":"2026-11-30","title":"Fixture",
         "start_time":9,"duration":60 $more}]}
    """.trimIndent()), day, zone)

    @Test fun stableRecurringKeysChangeWhenOccurrenceMoves() {
        val settings = WatchOptions(start = true, advance = 10, finish = true, nearFinish = true)
        val first = reminderEvents(schedule(), settings, before)
        assertEquals(4, first.size)
        assertEquals(first, reminderEvents(schedule(), settings, before))
        val original = schedule()
        val moved = original.copy(tasks = original.tasks.map { it.copy(startHours = 10.0) })
        assertTrue(first.map { it.key }.intersect(reminderEvents(moved, settings, before).map { it.key }.toSet()).isEmpty())
    }

    @Test fun completedOrHiddenTasksAndExpiredAlertsAreExcluded() {
        assertTrue(reminderEvents(schedule(""","completed_at":"2026-11-30T02:00:00Z""""), WatchOptions(), before).isEmpty())
        assertTrue(reminderEvents(schedule(""","is_hidden":true"""), WatchOptions(), before).isEmpty())
        assertTrue(reminderEvents(schedule(), WatchOptions(), before.plusSeconds(7200)).isEmpty())
    }

    @Test fun quietHoursAndDeliveryWindowPreventLateAlerts() {
        val night = day.atTime(23, 0).atZone(zone).toInstant()
        assertFalse(reminderDue(night, night, zone, quiet = true))
        assertTrue(reminderDue(night, night, zone, quiet = false))
        assertFalse(reminderDue(night, night.plusSeconds(301), zone, quiet = false))
        assertFalse(reminderDue(night, night.minusSeconds(1), zone, quiet = false))
    }
}
