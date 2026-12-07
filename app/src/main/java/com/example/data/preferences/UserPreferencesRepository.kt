package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "streampulse_prefs")

data class PlayerPreferences(
    val isDarkMode: Boolean = true,
    val autoPlay: Boolean = true,
    val userAgent: String = "StreamPulse/1.0"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val AUTO_PLAY = booleanPreferencesKey("auto_play")
        val USER_AGENT = stringPreferencesKey("user_agent")
    }

    val preferences: Flow<PlayerPreferences> = context.dataStore.data.map { prefs ->
        PlayerPreferences(
            isDarkMode = prefs[Keys.DARK_MODE] ?: true,
            autoPlay = prefs[Keys.AUTO_PLAY] ?: true,
            userAgent = prefs[Keys.USER_AGENT] ?: "StreamPulse/1.0"
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setAutoPlay(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY] = enabled }
    }

    suspend fun setUserAgent(userAgent: String) {
        val sanitized = userAgent.trim().ifBlank { "StreamPulse/1.0" }
        context.dataStore.edit { it[Keys.USER_AGENT] = sanitized }
    }
}
