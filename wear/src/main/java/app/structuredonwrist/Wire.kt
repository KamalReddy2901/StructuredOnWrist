package app.structuredonwrist

import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

internal const val RESOURCE = "https://mcp.structured.app/mcp"

internal class AppError(message: String, val status: Int = 0) : IOException(message)

internal data class Reply(val json: JSONObject, val session: String? = null)

internal class Wire {
    fun json(
        endpoint: String,
        body: String? = null,
        contentType: String = "application/json",
        headers: Map<String, String> = emptyMap(),
        requestId: Int? = null
    ): Reply {
        val url = URL(endpoint)
        if (url.protocol != "https") throw AppError("The endpoint requires HTTPS.")
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 12_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", if (requestId == null) "application/json"
                else "application/json, text/event-stream")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                val bytes = body.toByteArray()
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = when (status) {
                    401 -> "Structured rejected the session."
                    403 -> "Structured denied access."
                    429 -> "Structured is busy. Try again later."
                    else -> "Structured request failed (HTTP $status)."
                }
                throw AppError(message, status)
            }
            val session = connection.getHeaderField("Mcp-Session-Id")
            if (status == 202 || status == 204) return Reply(JSONObject(), session)
            val result = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                if (connection.contentType?.startsWith("text/event-stream") == true) {
                    val data = mutableListOf<String>()
                    var result: JSONObject? = null
                    while (result == null) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("data:")) data += line.removePrefix("data:").removePrefix(" ")
                        if (line.isEmpty() && data.isNotEmpty()) {
                            val message = JSONObject(data.joinToString("\n"))
                            if (message.opt("id") == requestId) result = message
                            data.clear()
                        }
                    }
                    result ?: throw AppError("Structured closed the event response early.")
                } else {
                    JSONObject(reader.readText())
                }
            }
            return Reply(result, session)
        } finally {
            connection.disconnect()
        }
    }

    fun form(endpoint: String, fields: Map<String, String>): JSONObject {
        fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
        val body = fields.entries.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return json(endpoint, body, "application/x-www-form-urlencoded").json
    }
}
