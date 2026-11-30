package app.structuredonwrist

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

internal data class ScheduledTask(
    val id: String?,
    val recurringId: String?,
    val day: LocalDate?,
    val title: String,
    val startHours: Double?,
    val duration: Int,
    val allDay: Boolean,
    val inInbox: Boolean,
    val completedAt: String?,
    val createdAt: String?,
    val color: String?,
    val symbol: String?,
    val note: String?,
    val timezone: String?,
    val subtasks: List<Subtask>,
    val alertTypes: List<String>,
    val alertSound: String?,
    val imported: Boolean,
    val shared: Boolean,
    val energy: Int?,
    val order: Int?,
    val recurringFlag: Boolean,
    val hidden: Boolean
) {
    val recurring get() = recurringId != null || recurringFlag
    val identity get() = id ?: recurringId?.let { "$it:$day" }

    fun startIn(zone: ZoneId): Instant? {
        if (allDay || inInbox || day == null || startHours == null) return null
        return day.atStartOfDay().plusSeconds((startHours * 3600).roundToLong()).atZone(zone).toInstant()
    }

    fun endIn(zone: ZoneId): Instant? = startIn(zone)?.plusSeconds(duration * 60L)
}

internal data class Subtask(val id: String?, val title: String, val completedAt: String?)

internal data class DaySchedule(
    val day: LocalDate?,
    val tasks: List<ScheduledTask>,
    val zone: ZoneId,
    val fetchedAt: Instant
)

internal fun parseToday(payload: JSONObject): DaySchedule = parseSchedule(
    payload, LocalDate.parse(payload.getString("day")), ZoneId.systemDefault()
)

internal fun parseSchedule(payload: JSONObject, day: LocalDate?, zone: ZoneId): DaySchedule {
    val rows = payload.getJSONArray("tasks").objects().map { it.toTask(day) }
        .filter { if (day == null) it.inInbox else !it.inInbox }
    val tasks = if (day == null) rows.sortedWith(compareBy(nullsLast()) { it.order })
    else rows.sortedWith(compareBy({ !it.allDay }, { it.startIn(zone) }, { it.order }))
    return DaySchedule(day, tasks, zone, Instant.now())
}

internal fun DaySchedule.toCacheJson(): JSONObject = JSONObject()
    .put("saved_at", fetchedAt.toString())
    .put("tasks", JSONArray(tasks.map { task ->
        JSONObject().put("id", task.id).put("recurring_id", task.recurringId).put("day", task.day?.toString())
            .put("title", task.title).put("start_time", task.startHours).put("duration", task.duration)
            .put("is_recurring", task.recurringFlag).put("is_hidden", task.hidden)
            .put("is_all_day", task.allDay).put("is_in_inbox", task.inInbox).put("completed_at", task.completedAt)
            .put("created_at", task.createdAt).put("color", task.color).put("symbol", task.symbol)
            .put("note", task.note).put("timezone", task.timezone).put("alert_sound", task.alertSound)
            .put("energy_level", task.energy).put("order_index", task.order)
            .put("external_calendar_id", if (task.imported) "present" else null)
            .put("sharing", if (task.shared) JSONObject() else null)
            .put("alerts", JSONArray(task.alertTypes.map { JSONObject().put("label", it) }))
            .put("subtasks", JSONArray(task.subtasks.map {
                JSONObject().put("id", it.id).put("title", it.title).put("completed_at", it.completedAt)
            }))
    }))

private fun JSONObject.toTask(fallbackDay: LocalDate?) = ScheduledTask(
    id = text("id"),
    recurringId = text("recurring_id"),
    day = text("day")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: fallbackDay,
    title = getString("title"),
    startHours = optDouble("start_time").takeIf { it.isFinite() && it in -48.0..72.0 },
    duration = optInt("duration").coerceIn(0, 10080),
    allDay = optBoolean("is_all_day"),
    inInbox = optBoolean("is_in_inbox"),
    completedAt = text("completed_at"),
    createdAt = text("created_at"),
    color = text("color"),
    symbol = text("symbol"),
    note = text("note"),
    timezone = text("timezone"),
    subtasks = optJSONArray("subtasks").objects().map {
        Subtask(it.text("id"), it.getString("title"), it.text("completed_at"))
    },
    alertTypes = optJSONArray("alerts").objects().mapNotNull { alert ->
        alert.text("label") ?: when (val type = alert.text("type")) {
            "start" -> "At start"
            "end" -> "At end"
            "offset" -> alert.optInt("offset").let { "${-it} min before" }
            "time" -> alert.optDouble("time").takeIf(Double::isFinite)?.let { hour ->
                val minutes = (hour * 60).roundToLong().toInt()
                "At %02d:%02d".format(minutes / 60, minutes % 60)
            }
            "none" -> null
            else -> type
        }
    },
    alertSound = text("alert_sound"),
    imported = text("external_calendar_id") != null,
    shared = optJSONObject("sharing") != null,
    energy = if (isNull("energy_level")) null else optInt("energy_level"),
    order = if (isNull("order_index")) null else optInt("order_index"),
    recurringFlag = optBoolean("is_recurring"),
    hidden = optBoolean("is_hidden")
)

private fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
