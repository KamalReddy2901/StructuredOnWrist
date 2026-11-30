package app.structuredonwrist

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

internal enum class RepeatPattern(val code: String, val label: String) {
    DAILY("daily", "Daily"), WEEKLY("weekly", "Weekly"), MONTHLY("monthly", "Monthly")
}

internal data class ScheduledDraft(
    val title: String,
    val starts: LocalDateTime,
    val pattern: RepeatPattern? = RepeatPattern.WEEKLY,
    val duration: Int = 20,
    val endDay: LocalDate? = null
) {
    fun arguments(zone: ZoneId, symbol: String): JSONObject {
        val day = starts.toLocalDate()
        if (title.isBlank() || duration !in 1..1439 || (endDay != null && endDay < day)) {
            throw AppError("Check the name, duration and last date.")
        }
        if (zone.rules.getValidOffsets(starts).size != 1) {
            throw AppError("Choose another start time because the clocks change here.")
        }
        return JSONObject().put("title", title)
            .put("day", day.toString())
            .put("symbol", symbol)
            .put("start_time", starts.toLocalTime().toSecondOfDay() / 3600.0)
            .put("duration", duration).put("timezone", zone.id)
            .put("alerts", JSONArray().put(JSONObject().put("type", "none")))
            .apply {
                if (pattern != null) {
                    put("recurring_type", pattern.code)
                    if (endDay != null) put("end_day", endDay.toString())
                }
                if (pattern == RepeatPattern.WEEKLY) {
                    put("weekdays", JSONArray().put(starts.dayOfWeek.name.lowercase(Locale.ROOT)))
                }
            }
    }
}
