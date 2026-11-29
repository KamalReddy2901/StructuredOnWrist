package app.structuredonwrist

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

internal data class TimedActivity(val task: ScheduledTask, val start: Instant, val end: Instant) {
    fun progress(now: Instant): Float {
        val seconds = Duration.between(start, end).seconds
        return if (seconds <= 0) 1f else (Duration.between(start, now).seconds.toFloat() / seconds).coerceIn(0f, 1f)
    }
}

internal data class ClockOverview(val active: List<TimedActivity>, val upcoming: List<TimedActivity>)

internal fun clockOverview(tasks: List<ScheduledTask>, zone: ZoneId, now: Instant): ClockOverview {
    val timed = tasks.filter { it.completedAt == null }.mapNotNull { task ->
        val start = task.startIn(zone) ?: return@mapNotNull null
        TimedActivity(task, start, start.plusSeconds(task.duration * 60L))
    }.sortedWith(compareBy({ it.start }, { it.end }, { it.task.identity }))
    return ClockOverview(timed.filter { it.start <= now && now < it.end }, timed.filter { it.start > now })
}

internal fun countdown(start: Instant, end: Instant): String {
    val seconds = Duration.between(start, end).seconds.coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    return if (hours == 0L) "%d:%02d".format(minutes, seconds % 60) else "%dh %02dm".format(hours, minutes)
}
