package com.forest.app.data

import android.content.Context
import java.security.MessageDigest

/** Optional 4-digit PIN lock for opening Forest. Only a salted hash is stored. */
object AppLock {
    private const val PREFS = "forest_lock"
    private const val KEY_HASH = "pin_hash"
    private const val PIN_LENGTH = 4

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun hash(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("forest-lock:$pin").toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isEnabled(context: Context): Boolean = !prefs(context).getString(KEY_HASH, null).isNullOrBlank()

    fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it.isDigit() }

    fun check(context: Context, pin: String): Boolean {
        val stored = prefs(context).getString(KEY_HASH, null) ?: return false
        return stored == hash(pin)
    }

    fun setPin(context: Context, pin: String) {
        if (!isValidPin(pin)) return
        prefs(context).edit().putString(KEY_HASH, hash(pin)).apply()
    }

    fun disable(context: Context) {
        prefs(context).edit().remove(KEY_HASH).apply()
    }

    const val LENGTH = PIN_LENGTH
}
