package app.structuredonwrist

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

internal class StructuredMcp(private val wire: Wire, private val oauth: StructuredOAuth) {
    private val versions = listOf("2025-11-25", "2025-06-18", "2025-03-26")

    suspend fun read(day: LocalDate?, zone: ZoneId, forceRefresh: Boolean = false): DaySchedule {
        val grant = oauth.token(forceRefresh)
        return try {
            callSchedule(grant.access, day, zone)
        } catch (error: AppError) {
            if (error.status != 401 || forceRefresh) throw error
            callSchedule(oauth.token(rejected = grant.access).access, day, zone)
        }
    }

    suspend fun write(call: TaskWrite) {
        val grant = oauth.token()
        val result = callTool(grant.access, call.tool, call.arguments)
        if (call.tool == "delete_task") {
            val deletion = result.optJSONObject("deletion")
            val recurring = call.arguments.has("recurring_id")
            val expectedId = call.arguments.optString(if (recurring) "recurring_id" else "id")
            val scope = call.arguments.optString("delete_scope")
            val kind = when (scope) {
                "this" -> "recurring_occurrence"
                "future", "all" -> "recurring_series"
                else -> "task"
            }
            val status = if (scope == "future") "truncated" else "deleted"
            if (deletion?.optString("id") != expectedId || deletion.optString("target") != kind ||
                deletion.optString("status") != status ||
                ((scope == "this" || scope == "future") && deletion.optString("day") != call.arguments.optString("day"))) {
                throw AppError("Couldn’t confirm deletion.")
            }
        }
    }

    suspend fun symbols(category: String): List<String> {
        val grant = oauth.token()
        return symbols(grant.access, category)
    }

    private fun symbols(access: String, category: String): List<String> {
        val tools = callTool(access, "get_supported_symbols", JSONObject().put("category", category))
        val symbols = tools.optJSONArray("symbols") ?: return emptyList()
        return (0 until symbols.length()).mapNotNull { index ->
            symbols.optJSONObject(index)?.optString("code")?.takeIf(String::isNotBlank)
        }.distinct()
    }

    suspend fun createInbox(title: String): String {
        val grant = oauth.token()
        val symbol = symbols(grant.access, "Office").firstOrNull()
            ?: throw AppError("Structured did not supply a task icon.")
        val arguments = JSONObject().put("title", title).put("symbol", symbol)
            .put("alerts", org.json.JSONArray().put(JSONObject().put("type", "none")))
        return callTool(grant.access, "create_task", arguments).optJSONObject("task")
            ?.optString("id")?.takeIf(String::isNotBlank)
            ?: throw AppError("Couldn’t confirm creation. Refresh Inbox before trying again.")
    }

    suspend fun createScheduled(draft: ScheduledDraft, zone: ZoneId): String {
        val grant = oauth.token()
        if (draft.pattern != null) {
            val limits = callTool(grant.access, "get_account", JSONObject()).optJSONObject("limits")
            if (limits?.optBoolean("recurring_tasks") != true) {
                throw AppError("Recurring creation is unavailable for this Structured plan.")
            }
        }
        val symbol = symbols(grant.access, "Office").firstOrNull()
            ?: throw AppError("Structured did not supply a task icon.")
        val request = draft.arguments(zone, symbol)
        val result = try {
            callTool(grant.access, if (draft.pattern == null) "create_task" else "create_recurring_task", request)
        } catch (_: java.io.IOException) {
            throw AppError("Couldn’t confirm creation. Refresh the start day before trying again.")
        }
        return result.optJSONObject("task")?.optString("id")?.takeIf(String::isNotBlank)
            ?: throw AppError("Couldn’t confirm creation. Refresh the start day before trying again.")
    }

    private fun callSchedule(token: String, day: LocalDate?, zone: ZoneId): DaySchedule {
        val args = JSONObject()
        val tool = when (day) {
            null -> "get_inbox"
            LocalDate.now(zone) -> "get_today".also { args.put("timezone", zone.id) }
            else -> "get_tasks_for_day".also { args.put("day", day.toString()).put("timezone", zone.id) }
        }
        val payload = callTool(token, tool, args)
        if (day != null && (payload.optString("day") != day.toString() ||
            payload.optString("timezone") != zone.id)) {
            throw AppError("The schedule date changed. Refresh to try again.")
        }
        return parseSchedule(payload, day, zone)
    }

    private fun callTool(token: String, tool: String, args: JSONObject): JSONObject {
        val headers = mutableMapOf("Authorization" to "Bearer $token", "Accept" to "application/json, text/event-stream")
        fun send(method: String, id: Int? = null, params: JSONObject? = null): Reply {
            val rpc = JSONObject().put("jsonrpc", "2.0").put("method", method)
            if (id != null) rpc.put("id", id)
            if (params != null) rpc.put("params", params)
            return wire.json(RESOURCE, rpc.toString(), headers = headers, requestId = id)
        }

        val initialize = JSONObject().put("protocolVersion", versions.first()).put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "structured-on-wrist").put("version", BuildConfig.VERSION_NAME))
        val handshake = send("initialize", 1, initialize)
        val hello = result(handshake, 1)
        val protocol = hello.optString("protocolVersion")
        if (protocol !in versions || hello.optJSONObject("capabilities")?.has("tools") != true) {
            throw AppError("Structured and the app could not agree on an MCP version.")
        }
        headers["MCP-Protocol-Version"] = protocol
        handshake.session?.let { headers["Mcp-Session-Id"] = it }
        send("notifications/initialized")
        val call = JSONObject().put("name", tool).put("arguments", args)
        return toolPayload(result(send("tools/call", 2, call), 2))
    }

    private fun result(reply: Reply, id: Int): JSONObject {
        if (reply.json.opt("id") != id || reply.json.has("error")) {
            throw AppError("Structured returned an MCP error.")
        }
        return reply.json.optJSONObject("result") ?: throw AppError("Structured returned an invalid MCP response.")
    }
}

internal fun toolPayload(result: JSONObject): JSONObject {
    if (result.optBoolean("isError")) throw AppError("Structured rejected the tool request.")
    result.optJSONObject("structuredContent")?.let { return it }
    val content = result.optJSONArray("content")
    val block = content?.takeIf { it.length() == 1 }?.optJSONObject(0)
    if (block?.optString("type") == "text") {
        return runCatching { JSONObject(block.getString("text")) }.getOrNull()
            ?: throw AppError("Structured omitted its tool result.")
    }
    throw AppError("Structured omitted its tool result.")
}
