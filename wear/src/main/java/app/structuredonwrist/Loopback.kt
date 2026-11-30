package app.structuredonwrist

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException

internal const val LOOPBACK_REDIRECT = "http://127.0.0.1:48765/oauth/callback"
private const val LOOPBACK_HOST = "127.0.0.1:48765"

internal suspend fun receiveLoopback(pending: PendingAuth, openBrowser: () -> Unit): Uri =
    withContext(Dispatchers.IO) {
        ServerSocket().use { server ->
            server.reuseAddress = true
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 48765), 4)
            server.soTimeout = 750
            withContext(Dispatchers.Main) { openBrowser() }
            val deadline = android.os.SystemClock.elapsedRealtime() + 5 * 60_000
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                currentCoroutineContext().ensureActive()
                val socket = try { server.accept() } catch (_: SocketTimeoutException) { continue }
                socket.use {
                    it.soTimeout = 2500
                    val callback = runCatching {
                        val input = it.getInputStream().buffered()
                        val first = input.line().split(' ', limit = 3)
                        val headers = mutableListOf<String>()
                        while (headers.size < 32) {
                            val header = input.line()
                            if (header.isEmpty()) break
                            headers.add(header)
                        }
                        val host = headers.filter { header -> header.startsWith("Host:", ignoreCase = true) }
                        if (first.size != 3 || first[0] != "GET" ||
                            host.singleOrNull()?.substringAfter(':')?.trim() != LOOPBACK_HOST) {
                            throw AppError("Unexpected local request.")
                        }
                        val target = first[1]
                        val value = if (target.startsWith('/')) "http://$LOOPBACK_HOST$target" else target
                        authorizationCode(LOOPBACK_REDIRECT, pending.state, value)
                        value
                    }.getOrNull()
                    val message = if (callback != null) "Authorization received. Go back to Structured on Wrist."
                        else "No matching authorization was received."
                    val bytes = message.encodeToByteArray()
                    val status = if (callback != null) "200 OK" else "400 Bad Request"
                    runCatching {
                        it.getOutputStream().apply {
                            write(("HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\n" +
                                "Content-Length: ${bytes.size}\r\nCache-Control: no-store\r\n" +
                                "Referrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").encodeToByteArray())
                            write(bytes)
                            flush()
                        }
                    }
                    if (callback != null) return@withContext Uri.parse(callback)
                }
            }
        }
        throw AppError("Watch browser sign-in expired. Try again.")
    }

private fun InputStream.line(): String = buildString {
    while (length < 8192) {
        val value = read()
        if (value == -1 || value == 10) return@buildString
        if (value != 13) append(value.toChar())
    }
    throw AppError("Local callback request is too large.")
}
