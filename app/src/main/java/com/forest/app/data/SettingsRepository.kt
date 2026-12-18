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
    val theme: String = THEME_SYSTEM,
    val dynamicColor: Boolean = true,
    val defaultOffsets: String = ReminderRules.DEFAULT_OFFSETS,
    val defaultTime: String = ReminderRules.DEFAULT_TIME
) {
    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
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
                ?: AppSettings.THEME_SYSTEM
            val offsets = prefs[Keys.defaultOffsets]?.takeIf { ReminderRules.decode(it).isNotEmpty() }
                ?: ReminderRules.DEFAULT_OFFSETS
            val time = prefs[Keys.defaultTime]?.takeIf { runCatching { java.time.LocalTime.parse(it) }.isSuccess }
                ?: ReminderRules.DEFAULT_TIME
            AppSettings(
                language = language,
                theme = theme,
                dynamicColor = prefs[Keys.dynamicColor] ?: true,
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
        } ?: AppSettings.THEME_SYSTEM
        context.forestDataStore.edit {
            it[Keys.language] = language
            it[Keys.theme] = theme
            it[Keys.dynamicColor] = settings.dynamicColor
            it[Keys.defaultOffsets] = cleanOffsets
            it[Keys.defaultTime] = cleanTime
        }
        LocaleHelper.setLanguage(context, language)
    }
}
