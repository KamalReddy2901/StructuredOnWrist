package app.structuredonwrist

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import java.time.Instant
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.wear.phone.interactions.authentication.OAuthRequest
import androidx.wear.phone.interactions.authentication.OAuthResponse
import androidx.wear.phone.interactions.authentication.RemoteAuthClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private lateinit var oauth: StructuredOAuth
    private lateinit var planner: PlannerRepository
    private lateinit var sync: WatchSync
    private var options by mutableStateOf(WatchOptions())
    private var lastBackgroundAt: Instant? = null
    // This activity extends ComponentActivity directly and does not use FragmentActivity.
    @android.annotation.SuppressLint("InvalidFragmentVersionForActivityResult")
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) updateOptions(options.copy(reminders = true))
        else status = "Notification permission was declined."
    }
    private var schedule by mutableStateOf<DaySchedule?>(null)
    private var selected by mutableStateOf<LocalDate?>(LocalDate.now())
    private var detail by mutableStateOf<ScheduledTask?>(null)
    private var edit by mutableStateOf<TaskEdit?>(null)
    private var editingStatus by mutableStateOf<String?>(null)
    private var detailNeedsRefresh by mutableStateOf(false)
    private var datePicker by mutableStateOf(false)
    private var settings by mutableStateOf(false)
    private var nowNext by mutableStateOf(false)
    private var previousDay by mutableStateOf<DaySchedule?>(null)
    private var cached by mutableStateOf(false)
    private var privateTiles by mutableStateOf(false)
    private var connected by mutableStateOf(false)
    private var busy by mutableStateOf(true)
    private var status by mutableStateOf("Checking connection…")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nowNext = intent.getStringExtra("tile_destination") == "now"
        val app = application as WatchApplication
        oauth = app.oauth
        planner = app.planner
        sync = app.sync
        options = sync.options()
        privateTiles = hideTileTitles(this)
        setContent {
            BackHandler(enabled = datePicker || detail != null || settings || nowNext) {
                if (busy && detail != null) return@BackHandler
                if (edit != null) edit = null else if (detail != null) closeDetail() else {
                    datePicker = false
                    settings = false
                    nowNext = false
                }
            }
            PlannerScreen(schedule, previousDay, selected, detail, datePicker, settings, nowNext, connected, busy, cached, status, privateTiles,
                options = options, onOptions = ::updateOptions,
                edit = edit, editingStatus = editingStatus, detailNeedsRefresh = detailNeedsRefresh,
                onReview = ::reviewEdit, onApply = ::applyEdit, onCancelEdit = { edit = null },
                onRefreshDetail = ::refreshDetail, onCreateTask = ::createTask, onCreateScheduled = ::createScheduled,
                onSymbols = { category -> withContext(Dispatchers.IO) { planner.symbols(category) } },
                onConnect = { connect(it) },
                onDay = { day ->
                    datePicker = false
                    if (selected != day || schedule == null) execute {
                        selected = day
                        schedule = null
                        fetch()
                    }
                },
                onPicker = { datePicker = true },
                onTask = {
                    edit = null
                    detailNeedsRefresh = false
                    editingStatus = null
                    detail = it
                },
                onSettings = { settings = true },
                onHideTiles = {
                    privateTiles = !privateTiles
                    setHideTileTitles(this, privateTiles)
                },
                onNow = {
                    nowNext = true
                    if (selected != LocalDate.now() || schedule == null) execute {
                        selected = LocalDate.now()
                        schedule = null
                        fetch()
                    }
                },
                onBack = { if (detail != null) closeDetail() else { datePicker = false; settings = false; nowNext = false } },
                onRefresh = { execute { fetch(it) } },
                onSignOut = { execute {
                    schedule = null
                    connected = false
                    withContext(Dispatchers.IO) {
                        oauth.signOut()
                        sync.configure(false)
                        planner.clear()
                        sync.clearReminders()
                    }
                    settings = false
                    selected = LocalDate.now()
                    refreshPlannerTiles(this)
                    status = "Signed out"
                } })
        }
        if (BuildConfig.DEBUG && intent.getBooleanExtra("adb_browser_sign_in", false)) {
            connect(usePhone = false, useDebugBrowser = true)
            return
        }
        execute {
            connected = withContext(Dispatchers.IO) { oauth.signedIn() }
            sync.configure(connected)
            if (!options.reminders) sync.clearReminders(resetReceipts = false)
            if (!connected) {
                status = "Sign in on your paired phone."
            } else if (BuildConfig.DEBUG && intent.getBooleanExtra("adb_cache_only", false)) {
                schedule = withContext(Dispatchers.IO) { planner.cached(selected, ZoneId.systemDefault()) }
                cached = schedule != null
                status = if (cached) "offline test" else "No cached schedule"
            } else {
                fetch(maxAgeSeconds = 30)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("tile_destination") == null) return
        closeDetail()
        settings = false
        datePicker = false
        nowNext = intent.getStringExtra("tile_destination") == "now"
        if (selected != LocalDate.now() && connected && !busy) execute {
            selected = LocalDate.now()
            schedule = null
            fetch()
        }
    }

    private fun createTask(title: String) {
        if (busy || !connected) return
        execute {
            status = "Creating in Structured…"
            val result = withContext(Dispatchers.IO) { planner.createInbox(title, ZoneId.systemDefault()) }
            selected = null
            nowNext = false
            schedule = result.snapshot
            cached = false
            detail = result.task
            editingStatus = "Created in Inbox"
            status = "Connected"
        }
    }

    private fun createScheduled(draft: ScheduledDraft) {
        if (busy || !connected) return
        execute {
            status = "Creating in Structured…"
            val result = withContext(Dispatchers.IO) { planner.createScheduled(draft, ZoneId.systemDefault()) }
            selected = result.snapshot.day
            nowNext = false
            schedule = result.snapshot
            cached = false
            detail = result.task
            editingStatus = if (draft.pattern == null) "Created scheduled task" else "Created repeating task"
            status = "Connected"
            refreshPlannerTiles(this)
            withContext(Dispatchers.IO) { sync.reconcile() }
        }
    }

    private fun closeDetail() {
        detail = null
        edit = null
        editingStatus = null
        detailNeedsRefresh = false
    }

    private fun sourceDay(task: ScheduledTask): LocalDate? = when {
        task.inInbox -> null
        schedule?.tasks?.any { it.identity == task.identity } == true -> schedule?.day
        previousDay?.tasks?.any { it.identity == task.identity } == true -> previousDay?.day
        else -> task.day
    }

    private fun reviewEdit(action: TaskAction) {
        val task = detail ?: return
        if (busy || detailNeedsRefresh) return
        val source = sourceDay(task)
        val zone = schedule?.zone ?: ZoneId.systemDefault()
        execute {
            editingStatus = "Checking Structured…"
            try {
                edit = withContext(Dispatchers.IO) { planner.review(task, source, zone, action) }
                editingStatus = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                editingStatus = (error as? AppError)?.message ?: "Couldn’t check Structured. Refresh to try again."
                detailNeedsRefresh = true
            }
        }
    }

    private fun applyEdit() {
        val reviewed = edit ?: return
        if (busy) return
        edit = null
        execute {
            editingStatus = "Saving to Structured…"
            try {
                val result = withContext(Dispatchers.IO) { planner.apply(reviewed) }
                if (selected != result.snapshot.day) nowNext = false
                selected = result.snapshot.day
                schedule = result.snapshot
                cached = false
                detail = result.task
                editingStatus = if (result.task == null) null else "Saved in Structured"
                if (result.task == null) status = "Deleted in Structured"
                refreshPlannerTiles(this)
                withContext(Dispatchers.IO) { sync.reconcile() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                editingStatus = (error as? AppError)?.message ?: "Couldn’t confirm the edit. Refresh before trying again."
                cached = schedule != null
                detailNeedsRefresh = true
                refreshPlannerTiles(this)
            }
        }
    }

    private fun refreshDetail() {
        val task = detail ?: return
        if (busy) return
        val source = sourceDay(task)
        val zone = schedule?.zone ?: ZoneId.systemDefault()
        execute {
            editingStatus = "Refreshing task…"
            try {
                val fresh = withContext(Dispatchers.IO) { planner.read(source, zone, false) }
                if (selected == source) {
                    schedule = fresh
                    cached = false
                }
                val found = fresh.tasks.singleOrNull { it.identity == task.identity }
                if (found == null) {
                    closeDetail()
                    status = "Task moved or was removed."
                } else {
                    detail = found
                    detailNeedsRefresh = false
                    editingStatus = null
                }
                refreshPlannerTiles(this)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                editingStatus = "Couldn’t refresh the task."
            }
        }
    }

    override fun onStop() {
        lastBackgroundAt = Instant.now()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        val background = lastBackgroundAt ?: return
        if (connected && !busy && detail == null && background < Instant.now().minusSeconds(120)) {
            execute { fetch(maxAgeSeconds = 120) }
        }
    }

    private fun updateOptions(next: WatchOptions) {
        if (next.reminders && !options.reminders && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        options = next
        sync.save(next, connected)
        if (next.reminders && connected) lifecycleScope.launch(Dispatchers.IO) { sync.reconcile() }
    }

    private fun execute(action: suspend () -> Unit) {
        busy = true
        lifecycleScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = (error as? AppError)?.message ?: "Couldn’t reach Structured. Check the watch connection."
                if (error is AppError && error.status == 401) connected = false
            } finally {
                busy = false
            }
        }
    }

    private suspend fun fetch(force: Boolean = false, maxAgeSeconds: Long = 0) {
        val day = selected
        val zone = ZoneId.systemDefault()
        previousDay = if (day == LocalDate.now(zone)) {
            withContext(Dispatchers.IO) { planner.cached(day.minusDays(1), zone) }
        } else null
        if (schedule == null) schedule = withContext(Dispatchers.IO) { planner.cached(day, zone) }
        cached = schedule != null
        status = if (force) "Renewing connection…" else "Refreshing…"
        schedule = withContext(Dispatchers.IO) { planner.read(day, zone, force, maxAgeSeconds) }
        connected = true
        cached = false
        if (day == LocalDate.now(zone)) refreshPlannerTiles(this)
        withContext(Dispatchers.IO) { sync.reconcile() }
        status = if (force) "Session renewed" else "Connected"
    }

    private fun connect(usePhone: Boolean, useDebugBrowser: Boolean = false) = execute {
        status = "Preparing secure sign-in…"
        val pending = withContext(Dispatchers.IO) { oauth.prepare(usePhone) }
        val callback = if (usePhone) {
            withTimeoutOrNull(90_000) { requestOnPhone(requireNotNull(pending.request)) }
                ?: throw AppError("No phone response. Try the watch browser.")
        } else {
            status = if (useDebugBrowser) "Continue in the desktop browser." else "Continue in the watch browser."
            val requestFile = if (BuildConfig.DEBUG && useDebugBrowser) File(cacheDir, "debug-auth-request") else null
            if (requestFile != null) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            try {
                receiveLoopback(pending) {
                    if (requestFile != null) requestFile.writeText(pending.browserUrl.toString())
                    else startActivity(Intent(Intent.ACTION_VIEW, pending.browserUrl))
                }
            } finally {
                if (requestFile != null) {
                    requestFile.delete()
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        status = "Connecting to Structured…"
        withContext(Dispatchers.IO) {
            sync.clearReminders()
            planner.clear()
            oauth.finish(pending, callback)
        }
        schedule = null
        selected = LocalDate.now()
        connected = true
        sync.configure(true)
        fetch()
    }

    private suspend fun requestOnPhone(request: OAuthRequest): Uri {
        val remote = RemoteAuthClient.create(this)
        try {
            when (withTimeoutOrNull(2500) { remote.availabilityStatus.first() }) {
                RemoteAuthClient.STATUS_UNAVAILABLE -> throw AppError("Phone browser handoff is unavailable. Try the watch browser.")
                RemoteAuthClient.STATUS_TEMPORARILY_UNAVAILABLE -> throw AppError("Reconnect your paired phone and try again.")
            }
            status = "Continue on your phone."
            val response = suspendCancellableCoroutine<Pair<Uri?, Int>> { continuation ->
                remote.sendAuthorizationRequest(request, mainExecutor, object : RemoteAuthClient.Callback() {
                    override fun onAuthorizationResponse(request: OAuthRequest, response: OAuthResponse) {
                        if (continuation.isActive) continuation.resume(response.responseUrl to response.errorCode)
                    }

                    override fun onAuthorizationError(request: OAuthRequest, errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null to errorCode)
                    }
                })
            }
            return response.first ?: throw AppError(when (response.second) {
                RemoteAuthClient.ERROR_UNSUPPORTED -> "This watch does not support phone sign-in."
                RemoteAuthClient.ERROR_PHONE_UNAVAILABLE -> "Unlock and reconnect your paired phone, then try again."
                else -> "No sign-in response arrived from your phone."
            })
        } finally {
            remote.close()
        }
    }

}
