package app.structuredonwrist

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * "Now / Next" complication for watch faces.
 * While a task runs: RANGED_VALUE shows its progress, text counts down the time left.
 * Otherwise: the next task's start time and title. Reads only the local cache.
 */
class NextTaskComplication : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val app = application as WatchApplication
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val date = now.atZone(zone).toLocalDate()
        val tasks = (app.planner.cached(date.minusDays(1), zone)?.tasks.orEmpty() +
            app.planner.cached(date, zone)?.tasks.orEmpty() +
            app.planner.cached(date.plusDays(1), zone)?.tasks.orEmpty())
            .distinctBy { it.identity ?: it }
        val slot = upcoming(tasks, now, zone)?.let { if (hideTileTitles(this)) it.copy(title = "Task") else it }
        return build(request.complicationType, slot, now, zone)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val now = Instant.now()
        return build(type, Slot("Gym", now.plusSeconds(30 * 60), now.plusSeconds(90 * 60)), now, ZoneId.systemDefault())
    }

    internal data class Slot(val title: String, val start: Instant, val end: Instant)

    private fun upcoming(tasks: List<ScheduledTask>, now: Instant, zone: ZoneId): Slot? = tasks
        .asSequence()
        .filter { it.completedAt == null && !it.hidden }
        .mapNotNull { t ->
            val start = t.startIn(zone) ?: return@mapNotNull null
            Slot(t.title, start, t.endIn(zone) ?: start)
        }
        .filter { it.end.isAfter(now) }
        .sortedBy { it.start }
        .firstOrNull()

    private fun build(type: ComplicationType, slot: Slot?, now: Instant, zone: ZoneId): ComplicationData {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        if (slot == null) {
            val free = "Free".plain()
            return when (type) {
                ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(free, "No more tasks today".plain())
                    .setTitle("Next".plain()).setTapAction(tap).build()
                ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder("Nothing scheduled".plain(), "No more tasks today".plain())
                    .setTapAction(tap).build()
                ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(0f, 0f, 1f, "No more tasks today".plain())
                    .setText(free).setTitle("Next".plain()).setTapAction(tap).build()
                else -> NoDataComplicationData()
            }
        }
        val running = !slot.start.isAfter(now)
        val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
        val short = slot.title.take(10)
        val left: ComplicationText = TimeDifferenceComplicationText.Builder(
            TimeDifferenceStyle.SHORT_SINGLE_UNIT, CountDownTimeReference(slot.end)
        ).build()
        val text: ComplicationText = if (running) left else clock.format(slot.start).plain()
        val title = short.plain()
        val description = (if (running) "${slot.title}, ends ${clock.format(slot.end)}"
            else "Next: ${slot.title} at ${clock.format(slot.start)}").plain()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, description)
                .setTitle(title).setTapAction(tap).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                "${slot.title} · ${clock.format(slot.start)}".plain(), description
            ).setTitle((if (running) "Now" else "Next").plain()).setTapAction(tap).build()
            ComplicationType.RANGED_VALUE -> {
                val total = (slot.end.epochSecond - slot.start.epochSecond).coerceAtLeast(60).toFloat()
                val done = if (running) (now.epochSecond - slot.start.epochSecond).toFloat().coerceIn(0f, total) else 0f
                RangedValueComplicationData.Builder(done, 0f, total, description)
                    .setText(text).setTitle(title).setTapAction(tap).build()
            }
            else -> NoDataComplicationData()
        }
    }

    private fun String.plain() = PlainComplicationText.Builder(this).build()
}

/** Ask watch faces to refresh the Now / Next complication (call after the schedule cache changes). */
internal fun requestComplicationUpdate(context: Context) {
    runCatching {
        ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, NextTaskComplication::class.java))
            .requestUpdateAll()
    }
}
