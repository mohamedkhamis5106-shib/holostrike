package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "holostrike_session")

data class StoredSession(
    val userId: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val email: String? = null,
    val isLocalMode: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
)

class SessionStore(private val context: Context) {
    private object Keys {
        val USER_ID = stringPreferencesKey("user_id")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val EMAIL = stringPreferencesKey("email")
        val LOCAL_MODE = booleanPreferencesKey("local_mode")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    val sessionFlow: Flow<StoredSession> = context.dataStore.data.map { p ->
        StoredSession(
            userId = p[Keys.USER_ID],
            accessToken = p[Keys.ACCESS_TOKEN],
            refreshToken = p[Keys.REFRESH_TOKEN],
            email = p[Keys.EMAIL],
            isLocalMode = p[Keys.LOCAL_MODE] ?: false,
            soundEnabled = p[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = p[Keys.HAPTICS_ENABLED] ?: true,
        )
    }

    suspend fun saveCloudSession(userId: String, accessToken: String, refreshToken: String, email: String) {
        context.dataStore.edit { p ->
            p[Keys.USER_ID] = userId
            p[Keys.ACCESS_TOKEN] = accessToken
            p[Keys.REFRESH_TOKEN] = refreshToken
            p[Keys.EMAIL] = email
            p[Keys.LOCAL_MODE] = false
        }
    }

    suspend fun saveLocalSession(userId: String) {
        context.dataStore.edit { p ->
            p[Keys.USER_ID] = userId
            p.remove(Keys.ACCESS_TOKEN)
            p.remove(Keys.REFRESH_TOKEN)
            p[Keys.LOCAL_MODE] = true
        }
    }

    suspend fun setPreferences(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        context.dataStore.edit { p ->
            p[Keys.SOUND_ENABLED] = soundEnabled
            p[Keys.HAPTICS_ENABLED] = hapticsEnabled
        }
    }

    suspend fun clear() {
        context.dataStore.edit { p ->
            p.remove(Keys.USER_ID)
            p.remove(Keys.ACCESS_TOKEN)
            p.remove(Keys.REFRESH_TOKEN)
            p.remove(Keys.EMAIL)
            p[Keys.LOCAL_MODE] = false
        }
    }
}
