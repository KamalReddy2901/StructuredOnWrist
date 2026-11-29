package app.structuredonwrist

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class StructuredMcpTest {
    @Test fun structuredContentTakesPrecedenceOverText() {
        val payload = JSONObject().put("day", "2026-11-30").put("tasks", JSONArray())
        val result = JSONObject().put("structuredContent", payload)
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "Summary")))
        assertEquals(payload, toolPayload(result))
    }

    @Test fun acceptsOnlyJsonTextAsFallback() {
        fun result(text: String) = JSONObject()
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
        assertEquals("today", toolPayload(result("""{"view":"today"}""")).getString("view"))
        assertThrows(AppError::class.java) { toolPayload(result("No tasks for today.")) }
        assertThrows(AppError::class.java) {
            toolPayload(result("""{"view":"today"}""").put("isError", true))
        }
    }

    @Test fun excludesInboxEvenWithStartAndKeepsFractionalHours() {
        val day = parseToday(JSONObject("""
            {"day":"2026-11-30","tasks":[
              {"id":null,"recurring_id":"series","day":"2026-11-30","title":"Timed","start_time":8.25},
              {"title":"Inbox","is_in_inbox":true,"start_time":0},
              {"title":"All day","is_all_day":true,"start_time":null}
            ]}
        """.trimIndent()))
        assertEquals(listOf("All day", "Timed"), day.tasks.map { it.title })
        assertNull(day.tasks[0].startHours)
        assertEquals(8.25, day.tasks[1].startHours!!, 0.0)
    }
}
