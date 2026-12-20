package com.forest.app.domain

import java.net.URI

data class PcSyncResponse(
    val ok: Boolean,
    val error: String?,
    val events: Int,
    val tasks: Int,
    val notes: Int
)

/** Pure helpers for talking to the Forest PC app sync listener. */
object PcSyncProtocol {
    const val DEFAULT_PORT = 47821
    const val PATH_PING = "/api/ping"
    const val PATH_SYNC = "/api/sync"
    const val HEADER_CODE = "X-Forest-Sync-Code"

    /**
     * Accepts "192.168.1.10", "192.168.1.10:47821" or "http://192.168.1.10:47821/"
     * and returns "http://192.168.1.10:47821", or "" when the text is not a valid address.
     */
    fun normalizeAddress(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return ""
        val withScheme = if (text.contains("://")) text else "http://$text"
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return ""
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return ""
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return ""
        val port = if (uri.port > 0) uri.port else DEFAULT_PORT
        return "$scheme://$host:$port"
    }

    fun syncUrl(normalizedAddress: String): String = normalizedAddress + PATH_SYNC

    fun cleanCode(raw: String): String = raw.filter { it in '0'..'9' }.take(6)

    private val stringField = Regex("\\\"([A-Za-z_]+)\\\"\\s*:\\s*\\\"((?:[^\\\"\\\\]|\\\\.)*)\\\"")
    private val intField = Regex("\\\"([A-Za-z_]+)\\\"\\s*:\\s*(-?\\d+)")
    private val boolField = Regex("\\\"ok\\\"\\s*:\\s*(true|false)")

    /** Parses the small JSON replies of the PC listener without android.org.json stubs. */
    fun parseResponse(raw: String, httpCode: Int): PcSyncResponse {
        val text = raw.trim()
        if (!text.startsWith("{") || !text.endsWith("}")) {
            return PcSyncResponse(false, fallbackError(httpCode), 0, 0, 0)
        }
        val strings = stringField.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
        val ints = intField.findAll(text).associate { it.groupValues[1] to (it.groupValues[2].toIntOrNull() ?: 0) }
        val ok = boolField.find(text)?.groupValues?.get(1) == "true"
        if (httpCode in 200..299 && ok) {
            return PcSyncResponse(
                ok = true,
                error = null,
                events = ints["events"] ?: 0,
                tasks = ints["tasks"] ?: 0,
                notes = ints["notes"] ?: 0
            )
        }
        val error = strings["error"]?.takeIf { it.isNotBlank() } ?: fallbackError(httpCode)
        return PcSyncResponse(false, error, 0, 0, 0)
    }

    private fun fallbackError(httpCode: Int): String = when (httpCode) {
        403 -> "bad_code"
        413 -> "too_large"
        else -> "server"
    }
}
