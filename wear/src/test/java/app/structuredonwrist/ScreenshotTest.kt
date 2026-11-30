package app.structuredonwrist

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Renders key screens with synthetic data so visual changes can be reviewed without a watch.
 * Record with: ./gradlew :wear:testDebugUnitTest --tests '*ScreenshotTest*' -Proborazzi.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
open class ScreenshotTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private val hour = LocalTime.now(zone).let { it.hour + it.minute / 60.0 }

    private fun task(id: Int, title: String, start: Double?, duration: Int, color: String, symbol: String,
                     done: Boolean = false, extra: String = "") =
        """{"id":"0000000$id-0000-4000-8000-00000000000$id","title":"$title","day":"$today",
           ${start?.let { "\"start_time\":$it," } ?: ""}"duration":$duration,"color":"$color","symbol":"$symbol",
           "completed_at":${if (done) "\"2026-01-01T08:00:00\"" else "null"}$extra}"""

    private val day by lazy {
        val tasks = listOf(
            task(1, "Morning run", hour - 3, 40, "nature", "figure.run", done = true),
            task(2, "Deep work: chapter draft", hour - 0.4, 90, "night", "book",
                extra = ""","note":"Outline section two\nTighten intro","subtasks":[
                  {"id":"s1","title":"Outline","completed_at":"2026-01-01T08:00:00"},
                  {"id":"s2","title":"First pass","completed_at":null}]"""),
            task(3, "Lunch with Asha", hour + 1.5, 60, "sunshine", "fork.knife"),
            task(4, "Review pull requests", hour + 3, 30, "day", "checkmark"),
        ).joinToString(",")
        parseSchedule(JSONObject("""{"tasks":[$tasks]}"""), today, zone).copy(fetchedAt = Instant.now())
    }

    protected open val prefix = ""
    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("screenshots/$prefix$name.png") { content() }

    @Composable
    private fun Screen(
        detail: ScheduledTask? = null, settings: Boolean = false, nowNext: Boolean = false,
        schedule: DaySchedule? = day, connected: Boolean = true, picker: Boolean = false,
        selected: LocalDate? = today, edit: TaskEdit? = null,
    ) = PlannerScreen(
        schedule = schedule, previousDay = null, selected = selected, detail = detail, picker = picker,
        settings = settings, nowNext = nowNext, connected = connected, busy = false, cached = false,
        message = if (connected) "Connected" else "Sign in to see your day", privateTiles = false,
        options = WatchOptions(reminders = true), onOptions = {},
        edit = edit, editingStatus = null, detailNeedsRefresh = false,
        onReview = {}, onApply = {}, onCancelEdit = {}, onRefreshDetail = {}, onCreateTask = {},
        onSymbols = { emptyList() }, onCreateScheduled = {}, onConnect = {}, onDay = {}, onPicker = {},
        onTask = {}, onSettings = {}, onNow = {}, onBack = {}, onRefresh = {}, onSignOut = {}, onHideTiles = {},
    )

    @Test fun timeline() = shot("timeline") { Screen() }
    @Test fun nowNext() = shot("now_next") { Screen(nowNext = true) }
    @Test fun detail() = shot("detail") { Screen(detail = day.tasks[1]) }
    @Test fun settings() = shot("settings") { Screen(settings = true) }
    @Test fun anotherDay() = shot("another_day") {
        Screen(selected = today.plusDays(1), schedule = day.copy(day = today.plusDays(1)))
    }
    @Test fun inbox() = shot("inbox") { Screen(selected = null, schedule = day.copy(day = null)) }
    @Test fun datePicker() = shot("date_picker") { Screen(picker = true) }
    @Test fun reviewDelay() = shot("review_delay") {
        val target = day.tasks[2]
        Screen(edit = TaskEdit(target, today, zone, TaskAction.Delay(10),
            TaskPlacement(today, target.startIn(zone)?.plusSeconds(600), target.duration)))
    }
    @Test fun reviewDelete() = shot("review_delete") {
        Screen(edit = TaskEdit(day.tasks[3], today, zone, TaskAction.Delete, TaskPlacement(today, null, 30)))
    }
    @Test fun welcome() = shot("welcome") { Screen(schedule = null, connected = false) }
}

/** Same screens on the smallest common round watch (192 dp) to check fit. */
@Config(sdk = [36], qualifiers = "w192dp-h192dp-round-watch-xhdpi")
class SmallScreenshotTest : ScreenshotTest() {
    override val prefix = "small_"
}
