package app.structuredonwrist

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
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
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private lateinit var oauth: StructuredOAuth
    private lateinit var mcp: StructuredMcp
    private var schedule by mutableStateOf<DaySchedule?>(null)
    private var connected by mutableStateOf(false)
    private var busy by mutableStateOf(true)
    private var status by mutableStateOf("Checking connection…")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WatchApplication
        oauth = app.oauth
        mcp = app.mcp
        setContent { ConnectionScreen() }
        if (BuildConfig.DEBUG && intent.getBooleanExtra("adb_browser_sign_in", false)) {
            connect(usePhone = false, useDebugBrowser = true)
            return
        }
        execute {
            connected = withContext(Dispatchers.IO) { oauth.signedIn() }
            if (connected) fetch() else status = "Sign in on your paired phone."
        }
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

    private suspend fun fetch(force: Boolean = false) {
        status = if (force) "Renewing connection…" else "Loading today…"
        schedule = withContext(Dispatchers.IO) { mcp.today(force) }
        connected = true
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
        withContext(Dispatchers.IO) { oauth.finish(pending, callback) }
        connected = true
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

    @Composable
    private fun ConnectionScreen() {
        MaterialTheme {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize().background(Color(0xFF100E13)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (schedule == null) "Structured on Wrist" else "Today",
                            style = MaterialTheme.typography.titleMedium, color = Color(0xFFF5A0BC),
                            textAlign = TextAlign.Center)
                        schedule?.let {
                            Text(it.day.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text(status, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (schedule?.tasks?.isEmpty() == true) item { Text("Nothing scheduled") }
                schedule?.tasks?.forEach { task ->
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)) {
                            Text(taskLabel(task), color = Color(0xFFBDB2C1), style = MaterialTheme.typography.labelSmall)
                            Text(task.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (!busy) {
                    item {
                        Button(onClick = { if (connected) execute { fetch() } else connect(usePhone = true) }) {
                            Text(if (connected) "Refresh today" else "Connect Structured")
                        }
                    }
                    if (!connected) {
                        item {
                            Button(onClick = { connect(usePhone = false) }) { Text("Use watch browser") }
                        }
                    }
                    if (connected) {
                        item { Button(onClick = { execute { fetch(force = true) } }) { Text("Test renewal") } }
                        item {
                            Button(onClick = {
                                execute {
                                    withContext(Dispatchers.IO) { oauth.signOut() }
                                    schedule = null
                                    connected = false
                                    status = "Signed out"
                                }
                            }) { Text("Sign out") }
                        }
                    }
                }
            }
        }
    }
}

private fun taskLabel(task: ScheduledTask): String {
    if (task.allDay) return "All day"
    val total = task.startHours?.times(60)?.roundToInt() ?: return "Unscheduled"
    val minute = Math.floorMod(total, 24 * 60)
    return "%02d:%02d".format(minute / 60, minute % 60)
}
