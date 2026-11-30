package app.structuredonwrist

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal data class WatchOptions(
    val syncMinutes: Int = 30,
    val reminders: Boolean = false,
    val start: Boolean = true,
    val advance: Int = 0,
    val finish: Boolean = false,
    val nearFinish: Boolean = false,
    val quiet: Boolean = false,
    val privateAlerts: Boolean = true,
    val vibrate: Boolean = false,
    val transition: Boolean = false
)

internal class WatchSync(private val context: Context, private val planner: PlannerRepository) {
    private val prefs = context.getSharedPreferences("watch_options", Context.MODE_PRIVATE)
    private val reconciliation = Mutex()

    fun options() = WatchOptions(
        prefs.getInt("sync", 30), prefs.getBoolean("reminders", false),
        prefs.getBoolean("start", true), prefs.getInt("advance", 0), prefs.getBoolean("finish", false),
        prefs.getBoolean("near_finish", false), prefs.getBoolean("quiet", false),
        prefs.getBoolean("private", true), prefs.getBoolean("vibrate", false),
        prefs.getBoolean("transition", false)
    )

    fun save(value: WatchOptions, signedIn: Boolean) {
        prefs.edit().putInt("sync", value.syncMinutes).putBoolean("reminders", value.reminders)
            .putBoolean("start", value.start).putInt("advance", value.advance).putBoolean("finish", value.finish)
            .putBoolean("near_finish", value.nearFinish).putBoolean("quiet", value.quiet)
            .putBoolean("private", value.privateAlerts).putBoolean("vibrate", value.vibrate)
            .putBoolean("transition", value.transition).apply()
        configure(signedIn)
        if (!value.reminders) clearReminders(resetReceipts = false)
    }

    fun configure(signedIn: Boolean) {
        val wm = WorkManager.getInstance(context)
        val minutes = options().syncMinutes
        if (!signedIn || minutes == 0) {
            wm.cancelUniqueWork(SYNC)
            return
        }
        val work = PeriodicWorkRequestBuilder<PlannerSyncWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        wm.enqueueUniquePeriodicWork(SYNC, ExistingPeriodicWorkPolicy.UPDATE, work)
    }

    suspend fun reconcile() = reconciliation.withLock {
        val options = options()
        if (!options.reminders || !notificationsAllowed()) return
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone)
        val alerts = (-1L..1L).mapNotNull { planner.cached(day.plusDays(it), zone) }
            .flatMap { reminderEvents(it, options, now.minusSeconds(300)) }.distinctBy { it.key }
            .sortedBy { it.due }.take(72)
        val wm = WorkManager.getInstance(context)
        val queued = alerts.mapTo(mutableSetOf()) { it.key }
        val obsolete = prefs.getStringSet("scheduled_alert_keys", emptySet()).orEmpty() - queued
        obsolete.forEach { key -> wm.cancelUniqueWork("reminder-$key") }
        for (alert in alerts) {
            val request = OneTimeWorkRequestBuilder<PlannerReminderWorker>()
                .setInitialDelay(Duration.between(now, alert.due).toMillis().coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("key" to alert.key, "day" to alert.day.toString(), "zone" to zone.id))
                .addTag(REMINDERS).build()
            wm.enqueueUniqueWork("reminder-${alert.key}", ExistingWorkPolicy.KEEP, request)
        }
        prefs.edit().putStringSet("scheduled_alert_keys", queued).apply()
    }

    suspend fun deliver(key: String, day: LocalDate, zone: ZoneId) {
        val options = options()
        if (!options.reminders || !notificationsAllowed() || zone != ZoneId.systemDefault()) return
        val now = Instant.now()
        val snapshot = planner.cached(day, zone) ?: return
        if (snapshot.fetchedAt < now.minusSeconds(7200)) return
        val event = reminderEvents(snapshot, options, now.minusSeconds(301)).firstOrNull { it.key == key } ?: return
        if (!reminderDue(event.due, now, zone, options.quiet)) return
        val sent = context.getSharedPreferences("reminder_receipts", Context.MODE_PRIVATE)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = if (options.vibrate) "task-reminders-vibrate" else "task-reminders"
        manager.createNotificationChannel(NotificationChannel(channel, "Watch task reminders", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { enableVibration(options.vibrate) })
        val intent = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).putExtra("tile_destination", "now"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        synchronized(this) {
            if (sent.contains(key) || !this.options().reminders) return
            val old = sent.edit()
            sent.all.forEach { (name, stamp) -> if ((stamp as? Long ?: 0L) < now.minusSeconds(172800).epochSecond) old.remove(name) }
            old.putLong(key, now.epochSecond).apply()
            manager.notify(key, 1, Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_tile).setCategory(Notification.CATEGORY_REMINDER)
                .setContentTitle(if (options.privateAlerts) "Structured on Wrist" else event.title)
                .setContentText(event.message).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(intent).setAutoCancel(true).build())
        }
    }

    fun clearReminders(resetReceipts: Boolean = true) {
        WorkManager.getInstance(context).cancelAllWorkByTag(REMINDERS)
        prefs.edit().remove("scheduled_alert_keys").apply()
        synchronized(this) {
            if (resetReceipts) context.getSharedPreferences("reminder_receipts", Context.MODE_PRIVATE)
                .edit().clear().apply()
            context.getSystemService(NotificationManager::class.java).cancelAll()
        }
    }

    private fun notificationsAllowed() = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private companion object {
        const val SYNC = "structured-planner-sync"
        const val REMINDERS = "structured-reminders"
    }
}

internal data class ReminderEvent(val key: String, val day: LocalDate, val due: Instant, val title: String, val message: String)

internal fun reminderEvents(snapshot: DaySchedule, options: WatchOptions, after: Instant): List<ReminderEvent> {
    val day = snapshot.day ?: return emptyList()
    return snapshot.tasks.filter { it.completedAt == null && !it.hidden }.flatMap { task ->
        val id = task.identity ?: return@flatMap emptyList()
        val start = task.startIn(snapshot.zone) ?: return@flatMap emptyList()
        val end = task.endIn(snapshot.zone) ?: return@flatMap emptyList()
        val events = buildList {
            if (options.start) add("Starts now" to start)
            if (options.advance > 0) add("Starts in ${options.advance} min" to start.minusSeconds(options.advance * 60L))
            if (options.finish && end > start) add("Scheduled end" to end)
            if (end.minusSeconds(300) > start) {
                val follows = options.transition && snapshot.tasks.any { next ->
                    next.identity != id && next.completedAt == null && !next.hidden &&
                        next.startIn(snapshot.zone)?.let { it >= end && it <= end.plusSeconds(900) } == true
                }
                if (follows) add("Transition in 5 min" to end.minusSeconds(300))
                else if (options.nearFinish) add("Ends in 5 min" to end.minusSeconds(300))
            }
        }
        events.filter { (_, due) -> due >= after && due <= after.plusSeconds(172800) }.map { (message, due) ->
            val digest = MessageDigest.getInstance("SHA-256").digest("$id|$day|$due|$message".encodeToByteArray())
            ReminderEvent(digest.take(16).joinToString("") { "%02x".format(it) }, day, due, task.title, message)
        }
    }
}

internal fun reminderDue(due: Instant, now: Instant, zone: ZoneId, quiet: Boolean): Boolean =
    now >= due && now <= due.plusSeconds(300) && (!quiet || now.atZone(zone).hour in 7..21)

class PlannerSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as WatchApplication
        try {
            if (!app.oauth.signedIn() || app.sync.options().syncMinutes == 0) return@withContext Result.success()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            app.planner.read(today, zone, false, maxAgeSeconds = 120)
            app.planner.read(today.plusDays(1), zone, false, maxAgeSeconds = 120)
            refreshPlannerTiles(app)
            app.sync.reconcile()
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if ((error as? AppError)?.status in setOf(401, 403) || runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}

class PlannerReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as WatchApplication
        val key = inputData.getString("key") ?: return@withContext Result.failure()
        val day = inputData.getString("day") ?: return@withContext Result.failure()
        val zone = inputData.getString("zone") ?: return@withContext Result.failure()
        if (app.oauth.signedIn()) app.sync.deliver(key, LocalDate.parse(day), ZoneId.of(zone))
        Result.success()
    }
}
