package com.forest.app.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Stores the language choice in a small synchronous preference file.
 * This is needed before the activity starts, and in widgets and notifications.
 */
object LocaleHelper {
    private const val PREFS = "forest_locale"
    private const val KEY_LANGUAGE = "language"
    const val SYSTEM = "system"
    const val ENGLISH = "en"
    const val LITHUANIAN = "lt"

    fun storedLanguage(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, SYSTEM) ?: SYSTEM

    fun setLanguage(context: Context, tag: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (tag == SYSTEM) editor.remove(KEY_LANGUAGE) else editor.putString(KEY_LANGUAGE, tag)
        editor.apply()
    }

    fun languageTag(context: Context): String {
        val stored = storedLanguage(context)
        return if (stored == SYSTEM) Locale.getDefault().language else stored
    }

    fun localeForTag(tag: String): Locale =
        if (tag == SYSTEM || tag.isBlank()) Locale.getDefault() else Locale.forLanguageTag(tag)

    fun wrap(base: Context): Context {
        val tag = storedLanguage(base)
        if (tag == SYSTEM) return base
        return localizedContext(base, tag)
    }

    fun localized(context: Context): Context = wrap(context)

    fun localizedContext(context: Context, tag: String): Context {
        if (tag == SYSTEM) {
            val systemLocale = Locale.getDefault()
            val config = Configuration(context.resources.configuration)
            config.setLocale(systemLocale)
            config.setLayoutDirection(systemLocale)
            return context.createConfigurationContext(config)
        }
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }

    fun locale(context: Context): Locale = localeForTag(storedLanguage(context))
}
