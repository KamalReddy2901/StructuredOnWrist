package app.structuredonwrist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduledDraftTest {
    private val start = LocalDateTime.parse("2026-11-30T09:30")
    private val zone = ZoneId.of("Asia/Kolkata")

    @Test fun weeklyCreationIncludesSelectedDayAndBound() {
        val args = ScheduledDraft("Test", start, endDay = start.toLocalDate().plusWeeks(1))
            .arguments(zone, "test")
        assertEquals("weekly", args.getString("recurring_type"))
        assertEquals("monday", args.getJSONArray("weekdays").getString(0))
        assertEquals("2026-12-07", args.getString("end_day"))
        assertEquals(9.5, args.getDouble("start_time"), 0.0)
        assertEquals("none", args.getJSONArray("alerts").getJSONObject(0).getString("type"))
    }

    @Test fun oneOffCreationUsesNoRecurrenceParameters() {
        val args = ScheduledDraft("One-time", start, pattern = null).arguments(zone, "test")
        assertFalse(args.has("recurring_type"))
        assertFalse(args.has("end_day"))
        assertFalse(args.has("weekdays"))
        assertEquals("2026-11-30", args.getString("day"))
    }

    @Test fun dailySeriesOmitsWeekdaysAndRejectsPastEnd() {
        val draft = ScheduledDraft("Test", start, pattern = RepeatPattern.DAILY)
        assertFalse(draft.arguments(zone, "test").has("weekdays"))
        assertThrows(AppError::class.java) {
            draft.copy(endDay = start.toLocalDate().minusDays(1)).arguments(zone, "test")
        }
    }
}
