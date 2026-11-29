package app.structuredonwrist

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PlannerModelTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 11, 30)
    private val recurring = """{"tasks":[
      {"id":null,"recurring_id":"synthetic-series","title":"Cross midnight","day":"2026-11-30",
       "start_time":23.75,"duration":45,"timezone":"UTC","note":"Example","completed_at":null,
       "color":"#ce6921","symbol":"example","alerts":[{"type":"offset","offset":-15}],
       "subtasks":[{"id":"synthetic-subtask","title":"One step","completed_at":"2026-11-30T11:00:00"}]},
      {"id":"ordinary-id","title":"All day","is_all_day":true}
    ]}"""

    @Test fun recurrenceKeepsSeriesAndDayWithoutArtificialTaskId() {
        val snapshot = parseSchedule(JSONObject(recurring), day, zone)
        val ordinary = snapshot.tasks.first()
        val occurrence = snapshot.tasks.last()
        assertEquals("ordinary-id", ordinary.identity)
        assertTrue(ordinary.allDay)
        assertNull(ordinary.startIn(zone))
        assertNull(occurrence.id)
        assertEquals("synthetic-series:2026-11-30", occurrence.identity)
        assertEquals(Instant.parse("2026-11-30T18:15:00Z"), occurrence.startIn(zone))
        assertEquals(Instant.parse("2026-11-30T19:00:00Z"), occurrence.endIn(zone))
        assertEquals("UTC", occurrence.timezone)
    }

    @Test fun cacheProjectionRoundTripsAndAvoidsUnneededServerMetadata() {
        val snapshot = parseSchedule(JSONObject(recurring), day, zone)
        val json = snapshot.toCacheJson()
        val roundTrip = parseSchedule(JSONObject(json.toString()), day, zone)
        assertEquals(snapshot.tasks, roundTrip.tasks)
        assertEquals("15 min before", roundTrip.tasks.last().alertTypes.single())
        assertNotNull(roundTrip.tasks.last().subtasks.single().completedAt)
        assertFalse(json.has("metadata"))
    }

    @Test fun timedDurationRemainsElapsedThroughDaylightSavingBoundary() {
        val payload = JSONObject("""{"tasks":[{"title":"Timed", "start_time":1.5,"duration":60}]}""")
        val tz = ZoneId.of("America/New_York")
        val task = parseSchedule(payload, LocalDate.of(2026, 3, 8), tz).tasks.single()
        assertEquals(Instant.parse("2026-03-08T06:30:00Z"), task.startIn(tz))
        assertEquals(Instant.parse("2026-03-08T07:30:00Z"), task.endIn(tz))
    }

    @Test fun inboxNeverTreatsANumericStartAsASchedule() {
        val inbox = parseSchedule(JSONObject("""{"tasks":[{"title":"Inbox", "is_in_inbox":true,"start_time":10}]}"""),
            null, zone)
        assertTrue(inbox.tasks.single().inInbox)
        assertNull(inbox.tasks.single().startIn(zone))
    }
}
