package id.asjelita.lessaddiction.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.asjelita.lessaddiction.domain.model.AppSettings
import id.asjelita.lessaddiction.domain.model.KnownApps
import id.asjelita.lessaddiction.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val REMINDER_ON = booleanPreferencesKey("reminder_on")
        val INTERVAL = intPreferencesKey("reminder_interval")
        val LIMIT = intPreferencesKey("daily_limit")
        val SOCIAL = stringSetPreferencesKey("social_apps")
        val ONBOARDED = booleanPreferencesKey("onboarding_done")
        val BLOCKING = booleanPreferencesKey("blocking_active")
        val OVERLAY = booleanPreferencesKey("reminder_overlay")
        val SITES = booleanPreferencesKey("site_blocking")
        val WIDGET_DARK = booleanPreferencesKey("widget_dark_text")
    }

    val settings: Flow<AppSettings> = context.dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            AppSettings(
                themeMode = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
                reminderEnabled = p[Keys.REMINDER_ON] ?: false,
                reminderIntervalMin = p[Keys.INTERVAL] ?: 15,
                dailyLimitMin = p[Keys.LIMIT] ?: 60,
                socialApps = p[Keys.SOCIAL] ?: KnownApps.defaultSelection,
                onboardingDone = p[Keys.ONBOARDED] ?: false,
                blockingActive = p[Keys.BLOCKING] ?: false,
                reminderOverlay = p[Keys.OVERLAY] ?: true,
                siteBlockingEnabled = p[Keys.SITES] ?: false,
                widgetDarkText = p[Keys.WIDGET_DARK] ?: true,
            )
        }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME] = mode.name }
    suspend fun setReminderEnabled(on: Boolean) = context.dataStore.edit { it[Keys.REMINDER_ON] = on }
    suspend fun setInterval(min: Int) = context.dataStore.edit { it[Keys.INTERVAL] = min }
    suspend fun setDailyLimit(min: Int) = context.dataStore.edit { it[Keys.LIMIT] = min }
    suspend fun setOnboardingDone() = context.dataStore.edit { it[Keys.ONBOARDED] = true }
    suspend fun setBlockingActive(on: Boolean) = context.dataStore.edit { it[Keys.BLOCKING] = on }
    suspend fun setReminderOverlay(on: Boolean) = context.dataStore.edit { it[Keys.OVERLAY] = on }
    suspend fun setSiteBlocking(on: Boolean) = context.dataStore.edit { it[Keys.SITES] = on }
    suspend fun setWidgetDarkText(on: Boolean) = context.dataStore.edit { it[Keys.WIDGET_DARK] = on }
    suspend fun setSocialApps(apps: Set<String>) = context.dataStore.edit { it[Keys.SOCIAL] = apps }
    suspend fun setSocialApp(pkg: String, counted: Boolean) = context.dataStore.edit { p ->
        val now = p[Keys.SOCIAL] ?: KnownApps.defaultSelection
        p[Keys.SOCIAL] = if (counted) now + pkg else now - pkg
    }
}
