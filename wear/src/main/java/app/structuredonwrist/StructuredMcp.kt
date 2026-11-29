package app.structuredonwrist

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

internal data class ScheduledTask(val title: String, val startHours: Double?, val allDay: Boolean)
internal data class DaySchedule(val day: LocalDate, val tasks: List<ScheduledTask>)

internal class StructuredMcp(private val wire: Wire, private val oauth: StructuredOAuth) {
    private val versions = listOf("2025-11-25", "2025-06-18", "2025-03-26")

    suspend fun today(forceRefresh: Boolean = false): DaySchedule {
        val zone = ZoneId.systemDefault()
        val grant = oauth.token(forceRefresh)
        return try {
            readToday(grant.access, zone)
        } catch (error: AppError) {
            if (error.status != 401 || forceRefresh) throw error
            readToday(oauth.token(rejected = grant.access).access, zone)
        }
    }

    private fun readToday(token: String, zone: ZoneId): DaySchedule {
        val headers = mutableMapOf("Authorization" to "Bearer $token", "Accept" to "application/json, text/event-stream")
        fun send(method: String, id: Int? = null, params: JSONObject? = null): Reply {
            val rpc = JSONObject().put("jsonrpc", "2.0").put("method", method)
            if (id != null) rpc.put("id", id)
            if (params != null) rpc.put("params", params)
            return wire.json(RESOURCE, rpc.toString(), headers = headers, requestId = id)
        }

        val initialize = JSONObject().put("protocolVersion", versions.first()).put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "structured-on-wrist").put("version", "0.1.0"))
        val handshake = send("initialize", 1, initialize)
        val hello = result(handshake, 1)
        val protocol = hello.optString("protocolVersion")
        if (protocol !in versions || hello.optJSONObject("capabilities")?.has("tools") != true) {
            throw AppError("Structured and the app could not agree on an MCP version.")
        }
        headers["MCP-Protocol-Version"] = protocol
        handshake.session?.let { headers["Mcp-Session-Id"] = it }
        send("notifications/initialized")
        val call = JSONObject().put("name", "get_today")
            .put("arguments", JSONObject().put("timezone", zone.id))
        return parseToday(toolPayload(result(send("tools/call", 2, call), 2)))
    }

    private fun result(reply: Reply, id: Int): JSONObject {
        if (reply.json.opt("id") != id || reply.json.has("error")) {
            throw AppError("Structured returned an MCP error.")
        }
        return reply.json.optJSONObject("result") ?: throw AppError("Structured returned an invalid MCP response.")
    }
}

internal fun toolPayload(result: JSONObject): JSONObject {
    if (result.optBoolean("isError")) throw AppError("Structured could not read the schedule.")
    result.optJSONObject("structuredContent")?.let { return it }
    val content = result.optJSONArray("content")
    val block = content?.takeIf { it.length() == 1 }?.optJSONObject(0)
    if (block?.optString("type") == "text") {
        return runCatching { JSONObject(block.getString("text")) }.getOrNull()
            ?: throw AppError("Structured omitted its schedule data.")
    }
    throw AppError("Structured omitted its schedule data.")
}

internal fun parseToday(payload: JSONObject): DaySchedule {
    val rows = payload.getJSONArray("tasks")
    val tasks = (0 until rows.length()).map { rows.getJSONObject(it) }
        .filterNot { it.optBoolean("is_in_inbox") }
        .map { task ->
            ScheduledTask(task.getString("title"), task.optDouble("start_time").takeIf { it.isFinite() },
                task.optBoolean("is_all_day"))
        }.sortedWith(compareBy({ !it.allDay }, { it.startHours }))
    return DaySchedule(LocalDate.parse(payload.getString("day")), tasks)
}
