package com.forest.app.data

import android.content.Context
import com.forest.app.BuildConfig
import com.forest.app.domain.PcSyncProtocol
import java.net.HttpURLConnection
import java.net.URL

/**
 * Phone side of the phone-to-PC sync. The PC app (Forest for Linux) runs a small
 * listener on the local network; the phone sends the whole backup to it.
 */
object PcSync {
    private const val PREFS = "forest_pc_sync"
    private const val KEY_ADDRESS = "address"
    private const val KEY_CODE = "code"
    private const val KEY_AUTO = "auto_sync"
    private const val KEY_LAST_AT = "last_sync_at"
    private const val KEY_LAST_EVENTS = "last_events"
    private const val KEY_LAST_TASKS = "last_tasks"
    private const val KEY_LAST_NOTES = "last_notes"

    data class Config(
        val address: String,
        val code: String,
        val autoSync: Boolean,
        val lastSyncAt: Long,
        val lastEvents: Int,
        val lastTasks: Int,
        val lastNotes: Int
    )

    data class PushResult(
        val ok: Boolean,
        val error: String?,
        val syncedAt: Long = 0L,
        val events: Int = 0,
        val tasks: Int = 0,
        val notes: Int = 0
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun config(context: Context): Config {
        val p = prefs(context)
        return Config(
            address = p.getString(KEY_ADDRESS, "") ?: "",
            code = p.getString(KEY_CODE, "") ?: "",
            autoSync = p.getBoolean(KEY_AUTO, false),
            lastSyncAt = p.getLong(KEY_LAST_AT, 0L),
            lastEvents = p.getInt(KEY_LAST_EVENTS, 0),
            lastTasks = p.getInt(KEY_LAST_TASKS, 0),
            lastNotes = p.getInt(KEY_LAST_NOTES, 0)
        )
    }

    fun saveConfig(context: Context, address: String, code: String) {
        val cleanAddress = PcSyncProtocol.normalizeAddress(address)
        val cleanCode = PcSyncProtocol.cleanCode(code)
        if (cleanAddress.isEmpty() || cleanCode.length != PcSyncProtocol.cleanCode("123456").length) return
        prefs(context).edit()
            .putString(KEY_ADDRESS, cleanAddress)
            .putString(KEY_CODE, cleanCode)
            .apply()
    }

    fun setAutoSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).apply()
    }

    /** Sends the backup JSON to the PC listener. Call this from an IO thread. */
    fun push(context: Context, address: String, code: String, backupJson: String): PushResult {
        val cleanAddress = PcSyncProtocol.normalizeAddress(address)
        val cleanCode = PcSyncProtocol.cleanCode(code)
        if (cleanAddress.isEmpty()) return PushResult(false, "address")
        if (cleanCode.length != 6) return PushResult(false, "code")
        val url = URL(PcSyncProtocol.syncUrl(cleanAddress))
        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty(PcSyncProtocol.HEADER_CODE, cleanCode)
                setRequestProperty("User-Agent", "Forest-Android/${BuildConfig.VERSION_NAME}")
            }
            val bytes = backupJson.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val httpCode = connection.responseCode
            val stream = if (httpCode in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val parsed = PcSyncProtocol.parseResponse(text, httpCode)
            if (!parsed.ok) return PushResult(false, parsed.error)
            val now = System.currentTimeMillis()
            prefs(context).edit()
                .putString(KEY_ADDRESS, cleanAddress)
                .putString(KEY_CODE, cleanCode)
                .putLong(KEY_LAST_AT, now)
                .putInt(KEY_LAST_EVENTS, parsed.events)
                .putInt(KEY_LAST_TASKS, parsed.tasks)
                .putInt(KEY_LAST_NOTES, parsed.notes)
                .apply()
            PushResult(true, null, now, parsed.events, parsed.tasks, parsed.notes)
        } catch (e: Exception) {
            PushResult(false, "unreachable")
        } finally {
            connection?.disconnect()
        }
    }
}
