package app.structuredonwrist

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.TypeBuilders
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicFloat
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInt32
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal enum class TileView(val label: String, val destination: String) {
    NOW("Now & Next", "now"),
    TODAY("Today’s Timeline", "today"),
    UPCOMING("Up Next", "now")
}

class NowNextTile : PlannerTile() { override val view get() = TileView.NOW }
class TodayTile : PlannerTile() { override val view get() = TileView.TODAY }
class UpNextTile : PlannerTile() { override val view get() = TileView.UPCOMING }

abstract class PlannerTile : TileService() {
    internal abstract val view: TileView
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        worker.cancel()
        super.onDestroy()
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest) =
        CallbackToFutureAdapter.getFuture { complete ->
            complete.set(ResourceBuilders.Resources.Builder().setVersion("1").build())
            "structured-tile-resources"
        }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest) =
        CallbackToFutureAdapter.getFuture { complete ->
            val job = worker.launch {
                try {
                    val app = application as WatchApplication
                    val zone = ZoneId.systemDefault()
                    val now = Instant.now()
                    val date = now.atZone(zone).toLocalDate()
                    val latest = app.planner.cached(date, zone)
                    val previous = app.planner.cached(date.minusDays(1), zone)
                    val hidden = hideTileTitles(this@PlannerTile)
                    val tasks = (previous?.tasks.orEmpty().filter { it.endIn(zone)?.isAfter(now) == true }
                        + latest?.tasks.orEmpty()).distinctBy { it.identity ?: it }
                    complete.set(TileBuilders.Tile.Builder().setResourcesVersion("1")
                        .setFreshnessIntervalMillis(15 * 60 * 1000L)
                        .setTileTimeline(tileTimeline(latest, tasks, now, zone, hidden)).build())
                } catch (error: Exception) {
                    complete.setException(error)
                }
            }
            complete.addCancellationListener({ job.cancel() }, Runnable::run)
            "structured-tile-content"
        }

    private fun tileTimeline(
        snapshot: DaySchedule?, tasks: List<ScheduledTask>, now: Instant, zone: ZoneId, hideTitles: Boolean
    ): TimelineBuilders.Timeline {
        val timeline = TimelineBuilders.Timeline.Builder()
        val clock = DateTimeFormatter.ofPattern("HH:mm")
        val synced = snapshot?.let { "Updated ${clock.format(it.fetchedAt.atZone(zone))}" }
        val fallback = layout(listOf(TileLine(if (snapshot == null) "Open app to sync" else "Refresh in app")), synced)
        timeline.addTimelineEntry(TimelineBuilders.TimelineEntry.fromLayoutElement(fallback))
        if (snapshot == null) return timeline.build()
        val horizon = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        val changes = tasks.asSequence().filter { it.completedAt == null }.flatMap {
            listOfNotNull(it.startIn(zone), it.endIn(zone)).asSequence()
        }.filter { it > now && it < horizon }.distinct().sorted().take(22).toList()
        val boundaries = listOf(now.minusSeconds(1)) + changes + listOf(horizon)
        boundaries.zipWithNext().forEach { (start, end) ->
            val point = maxOf(start, now)
            val overview = clockOverview(tasks, zone, point)
            val lines = tileLines(overview, point, zone, hideTitles)
            val entry = TimelineBuilders.TimelineEntry.Builder()
                .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(layout(lines, synced,
                    overview.active.firstOrNull().takeIf { view == TileView.NOW })).build())
                .setValidity(TimelineBuilders.TimeInterval.Builder()
                    .setStartMillis(start.toEpochMilli()).setEndMillis(end.toEpochMilli()).build())
                .build()
            timeline.addTimelineEntry(entry)
        }
        return timeline.build()
    }

    private fun tileLines(overview: ClockOverview, now: Instant, zone: ZoneId, hidden: Boolean): List<TileLine> {
        val clock = DateTimeFormatter.ofPattern("HH:mm")
        fun title(activity: TimedActivity) = if (hidden) "Scheduled activity"
            else "${taskIcon(activity.task.symbol)}  ${activity.task.title}"
        fun item(activity: TimedActivity, prefix: String? = null) = TileLine(
            (prefix ?: "${clock.format(activity.start.atZone(zone))}  ") + title(activity),
            taskColor(activity.task.color).toArgb(), 15f, 2
        )
        val active = overview.active.firstOrNull()
        val next = overview.upcoming.firstOrNull()
        return when (view) {
            TileView.NOW -> when {
                active != null -> buildList {
                    add(item(active, ""))
                    add(timer(now, active.end, "left"))
                    add(progress(now, active))
                    if (overview.active.size > 1) add(TileLine("+${overview.active.size - 1} ongoing", fog.toArgb(), size = 11f))
                    if (next != null) add(item(next, "Next · ${clock.format(next.start.atZone(zone))}  "))
                }
                next != null -> listOf(TileLine("Free time"), timer(now, next.start, "until next"), item(next))
                else -> listOf(TileLine("Nothing else scheduled"))
            }
            TileView.TODAY -> (listOfNotNull(active?.let { item(it, "Now · ") })
                + overview.upcoming.take(3).map { item(it) }).ifEmpty { listOf(TileLine("Nothing else scheduled")) }
            TileView.UPCOMING -> if (next == null) listOf(TileLine("Nothing else scheduled"))
                else listOf(item(next, ""), timer(now, next.start, "to start"),
                    TileLine("${clock.format(next.start.atZone(zone))} · ${next.task.duration} min", size = 12f))
        }
    }

    private fun layout(lines: List<TileLine>, synced: String?, ring: TimedActivity? = null): LayoutElementBuilders.LayoutElement {
        val activity = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(packageName).setClassName(MainActivity::class.java.name)
            .addKeyToExtraMapping("tile_destination", ActionBuilders.AndroidStringExtra.Builder().setValue(view.destination).build())
            .build()
        val clickable = ModifiersBuilders.Clickable.Builder().setId("open_structured")
            .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity).build()).build()
        val card = LayoutElementBuilders.Column.Builder().setWidth(dp(155f))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        card.addContent(tileText(TileLine(view.label.uppercase(), fog.toArgb(), 11f, letterSpacing = 0.10f)))
        card.addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
        lines.forEach { line ->
            if (line.maxLines > 1) {
                card.addContent(LayoutElementBuilders.Box.Builder().setWidth(expand())
                    .setModifiers(ModifiersBuilders.Modifiers.Builder()
                        .setPadding(ModifiersBuilders.Padding.Builder()
                            .setStart(dp(10f)).setEnd(dp(10f)).setTop(dp(6f)).setBottom(dp(6f)).build())
                        .setBackground(ModifiersBuilders.Background.Builder()
                            .setColor(argb(panel.toArgb()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(16f)).build()).build())
                        .build())
                    .addContent(tileText(line)).build())
            } else card.addContent(tileText(line))
            card.addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(3f)).build())
        }
        synced?.let { card.addContent(tileText(TileLine(it, fog.toArgb(), 10f))) }
        return LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand())
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(clickable)
                .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(ink.toArgb())).build())
                .build())
            .addContent(card.build())
            .apply { ring?.let { addContent(glyphRing(it)) } }
            .build()
    }

    /** Glyph-style segmented ring around the bezel: remaining time lit white, extinguishing like the Glyph Timer. */
    private fun glyphRing(activity: TimedActivity): LayoutElementBuilders.LayoutElement {
        val pattern = LayoutElementBuilders.DashedLinePattern.Builder().setGapSize(3f).setGapInterval(6f).build()
        fun arc(line: LayoutElementBuilders.DashedArcLine) = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(androidx.wear.protolayout.DimensionBuilders.degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(line).build()
        val track = LayoutElementBuilders.DashedArcLine.Builder()
            .setLength(androidx.wear.protolayout.DimensionBuilders.degrees(360f))
            .setThickness(3f).setColor(argb(unlit.toArgb())).setLinePattern(pattern).build()
        val total = Duration.between(activity.start, activity.end).seconds.toFloat().coerceAtLeast(1f)
        val elapsed = DynamicInstant.withSecondsPrecision(activity.start)
            .durationUntil(DynamicInstant.platformTimeWithSecondsPrecision()).toIntSeconds().asFloat()
            .times(-360f / total).plus(360f)
        val clampedHigh = DynamicFloat.onCondition(elapsed.gt(360f)).use(360f).elseUse(elapsed)
        val degrees = DynamicFloat.onCondition(clampedHigh.lt(0f)).use(0f).elseUse(clampedHigh)
        val staticDegrees = (360f - Duration.between(activity.start, java.time.Instant.now()).seconds / total * 360f).coerceIn(0f, 360f)
        val lit = LayoutElementBuilders.DashedArcLine.Builder()
            .setLength(androidx.wear.protolayout.DimensionBuilders.DegreesProp.Builder(staticDegrees).setDynamicValue(degrees).build())
            .setLayoutConstraintsForDynamicLength(androidx.wear.protolayout.DimensionBuilders.AngularLayoutConstraint.Builder(360f).build())
            .setThickness(3f).setColor(argb(paper.toArgb())).setLinePattern(pattern).build()
        return LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand())
            .addContent(arc(track)).addContent(arc(lit)).build()
    }

    private fun tileText(line: TileLine): LayoutElementBuilders.Text {
        val text = TypeBuilders.StringProp.Builder(line.text)
        line.dynamic?.let { text.setDynamicValue(it) }
        val builder = LayoutElementBuilders.Text.Builder().setText(text.build())
            .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setColor(argb(line.color))
                .setSize(sp(line.size)).setLetterSpacing(androidx.wear.protolayout.DimensionBuilders.em(line.letterSpacing))
                .setWeight(if (line.size >= 20f) LayoutElementBuilders.FONT_WEIGHT_MEDIUM else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                .build())
            .setMaxLines(line.maxLines).setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE_END)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
        if (line.dynamic != null) builder.setLayoutConstraintsForDynamicText(
            TypeBuilders.StringLayoutConstraint.Builder(line.widthSample)
                .setAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER).build()
        )
        return builder.build()
    }

    private fun timer(now: Instant, end: Instant, trailing: String): TileLine {
        val seconds = DynamicInstant.platformTimeWithSecondsPrecision()
            .durationUntil(DynamicInstant.withSecondsPrecision(end)).toIntSeconds()
        val raw = seconds.plus(59).div(60)
        val minutes = DynamicInt32.onCondition(raw.gte(0)).use(raw).elseUse(0)
        val dynamic = minutes.format().concat(DynamicString.constant(" min $trailing"))
        val fallback = (Duration.between(now, end).seconds.coerceAtLeast(0) + 59) / 60
        return TileLine("$fallback min $trailing", paper.toArgb(), 21f, dynamic = dynamic)
    }

    private fun progress(now: Instant, activity: TimedActivity): TileLine {
        val elapsed = DynamicInstant.withSecondsPrecision(activity.start)
            .durationUntil(DynamicInstant.platformTimeWithSecondsPrecision()).toIntSeconds()
        val total = Duration.between(activity.start, activity.end).seconds.toInt().coerceAtLeast(1)
        val raw = elapsed.times(100).div(total)
        val belowMax = DynamicInt32.onCondition(raw.gt(100)).use(100).elseUse(raw)
        val percent = DynamicInt32.onCondition(belowMax.gte(0)).use(belowMax).elseUse(0)
        return TileLine("${(activity.progress(now) * 100).toInt()}% elapsed", fog.toArgb(), size = 11f,
            dynamic = percent.format().concat(DynamicString.constant("% elapsed")), widthSample = "100% elapsed")
    }

    private data class TileLine(
        val text: String, val color: Int = paper.toArgb(), val size: Float = 14f,
        val maxLines: Int = 1, val dynamic: DynamicString? = null, val widthSample: String = "999 min until next",
        val letterSpacing: Float = 0f
    )


}

internal fun hideTileTitles(context: Context): Boolean =
    context.getSharedPreferences("display", Context.MODE_PRIVATE).getBoolean("private_tiles", false)

internal fun setHideTileTitles(context: Context, enabled: Boolean) {
    context.getSharedPreferences("display", Context.MODE_PRIVATE).edit().putBoolean("private_tiles", enabled).apply()
    refreshPlannerTiles(context)
}

internal fun refreshPlannerTiles(context: Context) {
    val updater = TileService.getUpdater(context)
    updater.requestUpdate(NowNextTile::class.java)
    updater.requestUpdate(TodayTile::class.java)
    updater.requestUpdate(UpNextTile::class.java)
    requestComplicationUpdate(context)
}
