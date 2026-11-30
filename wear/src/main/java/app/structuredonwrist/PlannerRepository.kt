package app.structuredonwrist

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal class PlannerRepository(context: Context, private val mcp: StructuredMcp) {
    private val directory = File(context.noBackupFilesDir, "planner-snapshots")
    private val mutex = Mutex()

    suspend fun cached(day: LocalDate?, zone: ZoneId): DaySchedule? = mutex.withLock { load(day, zone) }

    private fun load(day: LocalDate?, zone: ZoneId): DaySchedule? =
        runCatching {
            val data = JSONObject(file(day, zone).readFully().decodeToString())
            val fetchedAt = Instant.parse(data.getString("saved_at"))
            if (fetchedAt.isBefore(Instant.now().minusSeconds(7 * 86400))) null
            else parseSchedule(data, day, zone).copy(fetchedAt = fetchedAt)
        }.getOrNull()

    private val editor = TaskEditor(
        { day, zone -> refresh(day, zone) }, mcp::write,
        invalidate = { day, zone -> file(day, zone).delete() },
        invalidateSeries = {
            directory.listFiles()?.filterNot { it.name.startsWith("inbox-") }?.forEach(java.io.File::delete)
        }
    )

    suspend fun review(task: ScheduledTask, day: LocalDate?, zone: ZoneId, action: TaskAction): TaskEdit =
        mutex.withLock { editor.review(task, day, zone, action) }

    suspend fun apply(review: TaskEdit): TaskEditResult = mutex.withLock { editor.apply(review) }

    suspend fun read(day: LocalDate?, zone: ZoneId, force: Boolean, maxAgeSeconds: Long = 0): DaySchedule =
        mutex.withLock {
            val existing = if (!force && maxAgeSeconds > 0) load(day, zone) else null
            existing?.takeIf { it.fetchedAt >= Instant.now().minusSeconds(maxAgeSeconds) } ?: refresh(day, zone, force)
        }

    private suspend fun refresh(day: LocalDate?, zone: ZoneId, force: Boolean = false): DaySchedule {
        val snapshot = mcp.read(day, zone, force)
        runCatching {
            directory.mkdirs()
            val file = file(day, zone)
            val stream = file.startWrite()
            try {
                stream.write(snapshot.toCacheJson().toString().encodeToByteArray())
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
            directory.listFiles()?.sortedByDescending(File::lastModified)?.drop(12)?.forEach(File::delete)
        }
        return snapshot
    }

    suspend fun symbols(category: String): List<String> = mutex.withLock { mcp.symbols(category) }

    suspend fun createInbox(title: String, zone: ZoneId): TaskEditResult = mutex.withLock {
        if (title.isBlank()) throw AppError("Enter a task title.")
        file(null, zone).delete()
        val id = try {
            mcp.createInbox(title)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw AppError("Couldn’t confirm creation. Refresh Inbox before trying again.")
        }
        val snapshot = refresh(null, zone)
        val task = snapshot.tasks.singleOrNull { it.id == id && it.inInbox }
            ?: throw AppError("Couldn’t confirm creation. Refresh Inbox before trying again.")
        TaskEditResult(snapshot, task)
    }

    suspend fun createScheduled(draft: ScheduledDraft, zone: ZoneId): TaskEditResult = mutex.withLock {
        val day = draft.starts.toLocalDate()
        file(day, zone).delete()
        val id = mcp.createScheduled(draft, zone)
        val snapshot = refresh(day, zone)
        val task = snapshot.tasks.singleOrNull {
            if (draft.pattern == null) it.id == id else it.recurringId == id && it.day == day
        } ?: throw AppError("Couldn’t confirm the new task. Refresh the start day before trying again.")
        TaskEditResult(snapshot, task)
    }

    suspend fun clear() = mutex.withLock {
        if (directory.exists() && !directory.deleteRecursively()) {
            throw AppError("Could not clear stored planner data. Try again.")
        }
    }

    private fun file(day: LocalDate?, zone: ZoneId): AtomicFile {
        val safeZone = zone.id.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("")
        return AtomicFile(File(directory, "${day ?: "inbox"}-$safeZone.json"))
    }
}
