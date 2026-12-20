package com.example.pethealthmanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.pethealthmanager.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class TextSizeOption(val label: String, val scale: Float) {
    NORMAL("Normal", 1.0f),
    LARGE("Large", 1.15f),
    EXTRA_LARGE("Extra large", 1.3f)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pet_health_settings")

/**
 * Small key-value store for state that is not relational: the signed-in user,
 * the selected pet, appearance and text size.
 */
class SettingsStore(
    context: Context,
    scope: CoroutineScope
) {
    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val CURRENT_USER = stringPreferencesKey("current_user")
        val SELECTED_PET_ID = longPreferencesKey("selected_pet_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEXT_SIZE = stringPreferencesKey("text_size")
        val LANGUAGE = stringPreferencesKey("language")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
    }

    private val prefs = dataStore.data

    val currentUser: StateFlow<String?> = prefs
        .map { it[Keys.CURRENT_USER] }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val selectedPetId: StateFlow<Long?> = prefs
        .map { it[Keys.SELECTED_PET_ID] }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val themeMode: StateFlow<ThemeMode> = prefs
        .map { saved -> ThemeMode.entries.firstOrNull { it.name == saved[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM }
        .stateIn(scope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val textSize: StateFlow<TextSizeOption> = prefs
        .map { saved -> TextSizeOption.entries.firstOrNull { it.name == saved[Keys.TEXT_SIZE] } ?: TextSizeOption.NORMAL }
        .stateIn(scope, SharingStarted.Eagerly, TextSizeOption.NORMAL)

    val language: StateFlow<AppLanguage> = prefs
        .map { saved -> AppLanguage.entries.firstOrNull { it.name == saved[Keys.LANGUAGE] } ?: AppLanguage.SYSTEM }
        .stateIn(scope, SharingStarted.Eagerly, AppLanguage.SYSTEM)

    val autoBackup: StateFlow<Boolean> = prefs
        .map { it[Keys.AUTO_BACKUP] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val lastBackupAt: StateFlow<Long?> = prefs
        .map { it[Keys.LAST_BACKUP_AT] }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val aiProvider: StateFlow<String> = prefs
        .map { it[Keys.AI_PROVIDER] ?: "LOCAL" }
        .stateIn(scope, SharingStarted.Eagerly, "LOCAL")

    val aiApiKey: StateFlow<String> = prefs
        .map { it[Keys.AI_API_KEY].orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, "")

    val aiModel: StateFlow<String> = prefs
        .map { it[Keys.AI_MODEL].orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, "")

    val aiBaseUrl: StateFlow<String> = prefs
        .map { it[Keys.AI_BASE_URL].orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, "")

    suspend fun setAutoBackup(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_BACKUP] = enabled }
    }

    suspend fun setLastBackupAt(millis: Long) {
        dataStore.edit { it[Keys.LAST_BACKUP_AT] = millis }
    }

    suspend fun setAiProvider(provider: String) {
        dataStore.edit { it[Keys.AI_PROVIDER] = provider }
    }

    suspend fun setAiApiKey(key: String) {
        dataStore.edit { it[Keys.AI_API_KEY] = key }
    }

    suspend fun setAiModel(model: String) {
        dataStore.edit { it[Keys.AI_MODEL] = model }
    }

    suspend fun setAiBaseUrl(url: String) {
        dataStore.edit { it[Keys.AI_BASE_URL] = url }
    }

    suspend fun setCurrentUser(username: String?) {
        dataStore.edit { prefs ->
            if (username == null) prefs.remove(Keys.CURRENT_USER) else prefs[Keys.CURRENT_USER] = username
        }
    }

    suspend fun setSelectedPetId(petId: Long?) {
        dataStore.edit { prefs ->
            if (petId == null) prefs.remove(Keys.SELECTED_PET_ID) else prefs[Keys.SELECTED_PET_ID] = petId
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTextSize(size: TextSizeOption) {
        dataStore.edit { it[Keys.TEXT_SIZE] = size.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }
}
