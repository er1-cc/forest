package com.forest.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forest.app.domain.ReminderRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.forestDataStore: DataStore<Preferences> by preferencesDataStore(name = "forest_settings")

data class AppSettings(
    val language: String = LocaleHelper.SYSTEM,
    val theme: String = THEME_DARK,
    val dynamicColor: Boolean = false,
    val accent: String = ACCENT_FOREST,
    val font: String = FONT_DEFAULT,
    val weekStart: String = WEEK_START_MONDAY,
    val defaultOffsets: String = ReminderRules.DEFAULT_OFFSETS,
    val defaultTime: String = ReminderRules.DEFAULT_TIME
) {
    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val ACCENT_FOREST = "forest"
        const val ACCENT_OCEAN = "ocean"
        const val ACCENT_SUNSET = "sunset"
        const val ACCENT_BERRY = "berry"
        const val FONT_DEFAULT = "default"
        const val FONT_ROUNDED = "rounded"
        const val FONT_SERIF = "serif"
        const val WEEK_START_MONDAY = "monday"
        const val WEEK_START_SUNDAY = "sunday"

        val ACCENTS = setOf(ACCENT_FOREST, ACCENT_OCEAN, ACCENT_SUNSET, ACCENT_BERRY)
        val FONTS = setOf(FONT_DEFAULT, FONT_ROUNDED, FONT_SERIF)
        val WEEK_STARTS = setOf(WEEK_START_MONDAY, WEEK_START_SUNDAY)
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val accent = stringPreferencesKey("accent")
        val font = stringPreferencesKey("font")
        val weekStart = stringPreferencesKey("week_start")
        val defaultOffsets = stringPreferencesKey("default_offsets")
        val defaultTime = stringPreferencesKey("default_time")
    }

    val flow: Flow<AppSettings> = context.forestDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            val language = prefs[Keys.language]?.takeIf { it == LocaleHelper.SYSTEM || it == LocaleHelper.ENGLISH || it == LocaleHelper.LITHUANIAN }
                ?: LocaleHelper.SYSTEM
            val theme = prefs[Keys.theme]?.takeIf { it == AppSettings.THEME_SYSTEM || it == AppSettings.THEME_LIGHT || it == AppSettings.THEME_DARK }
                ?: AppSettings.THEME_DARK
            val offsets = prefs[Keys.defaultOffsets]?.takeIf { ReminderRules.decode(it).isNotEmpty() }
                ?: ReminderRules.DEFAULT_OFFSETS
            val accent = prefs[Keys.accent]?.takeIf { it in AppSettings.ACCENTS } ?: AppSettings.ACCENT_FOREST
            val font = prefs[Keys.font]?.takeIf { it in AppSettings.FONTS } ?: AppSettings.FONT_DEFAULT
            val weekStart = prefs[Keys.weekStart]?.takeIf { it in AppSettings.WEEK_STARTS } ?: AppSettings.WEEK_START_MONDAY
            val time = prefs[Keys.defaultTime]?.takeIf { runCatching { java.time.LocalTime.parse(it) }.isSuccess }
                ?: ReminderRules.DEFAULT_TIME
            AppSettings(
                language = language,
                theme = theme,
                dynamicColor = prefs[Keys.dynamicColor] ?: false,
                accent = accent,
                font = font,
                weekStart = weekStart,
                defaultOffsets = offsets,
                defaultTime = time
            )
        }

    suspend fun get(): AppSettings = flow.first()

    suspend fun setLanguage(tag: String) {
        LocaleHelper.setLanguage(context, tag)
        context.forestDataStore.edit { it[Keys.language] = tag }
    }

    suspend fun setTheme(theme: String) {
        context.forestDataStore.edit { it[Keys.theme] = theme }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.forestDataStore.edit { it[Keys.dynamicColor] = enabled }
    }

    suspend fun setAccent(accent: String) {
        val clean = accent.takeIf { it in AppSettings.ACCENTS } ?: AppSettings.ACCENT_FOREST
        context.forestDataStore.edit { it[Keys.accent] = clean }
    }

    suspend fun setFont(font: String) {
        val clean = font.takeIf { it in AppSettings.FONTS } ?: AppSettings.FONT_DEFAULT
        context.forestDataStore.edit { it[Keys.font] = clean }
    }

    suspend fun setWeekStart(weekStart: String) {
        val clean = weekStart.takeIf { it in AppSettings.WEEK_STARTS } ?: AppSettings.WEEK_START_MONDAY
        context.forestDataStore.edit { it[Keys.weekStart] = clean }
    }

    suspend fun setDefaultReminders(offsets: String, time: String) {
        val cleanOffsets = ReminderRules.encode(ReminderRules.decode(offsets))
            .ifEmpty { ReminderRules.DEFAULT_OFFSETS }
        val cleanTime = ReminderRules.formatTime(ReminderRules.parseTime(time))
        context.forestDataStore.edit {
            it[Keys.defaultOffsets] = cleanOffsets
            it[Keys.defaultTime] = cleanTime
        }
    }

    suspend fun replaceAll(settings: AppSettings) {
        val cleanOffsets = ReminderRules.encode(ReminderRules.decode(settings.defaultOffsets))
            .ifEmpty { ReminderRules.DEFAULT_OFFSETS }
        val cleanTime = ReminderRules.formatTime(ReminderRules.parseTime(settings.defaultTime))
        val language = settings.language.takeIf {
            it == LocaleHelper.SYSTEM || it == LocaleHelper.ENGLISH || it == LocaleHelper.LITHUANIAN
        } ?: LocaleHelper.SYSTEM
        val theme = settings.theme.takeIf {
            it == AppSettings.THEME_SYSTEM || it == AppSettings.THEME_LIGHT || it == AppSettings.THEME_DARK
        } ?: AppSettings.THEME_DARK
        val accent = settings.accent.takeIf { it in AppSettings.ACCENTS } ?: AppSettings.ACCENT_FOREST
        val font = settings.font.takeIf { it in AppSettings.FONTS } ?: AppSettings.FONT_DEFAULT
        val weekStart = settings.weekStart.takeIf { it in AppSettings.WEEK_STARTS } ?: AppSettings.WEEK_START_MONDAY
        context.forestDataStore.edit {
            it[Keys.language] = language
            it[Keys.theme] = theme
            it[Keys.dynamicColor] = settings.dynamicColor
            it[Keys.accent] = accent
            it[Keys.font] = font
            it[Keys.weekStart] = weekStart
            it[Keys.defaultOffsets] = cleanOffsets
            it[Keys.defaultTime] = cleanTime
        }
        LocaleHelper.setLanguage(context, language)
    }
}
