package com.usic.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.usic.player.model.AuthUser
import com.usic.player.model.StoredState
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.usicDataStore by preferencesDataStore(name = "usic_preferences")

class UsicStorage(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateKey = stringPreferencesKey("stored_state_v2")
    private val authKey = stringPreferencesKey("auth_user_v1")
    private val gaplessDefaultMigratedKey = booleanPreferencesKey("gapless_default_migrated_v1")

    suspend fun loadState(): StoredState {
        return try {
            val prefs = context.usicDataStore.data.first()
            val raw = prefs[stateKey] ?: return StoredState()
            val migrated = raw.replace(
                Regex("\"appFont\":\"[^\"]+\""),
                "\"appFont\":\"ALLO\"",
            )
            val decoded = json.decodeFromString<StoredState>(migrated)
            if (prefs[gaplessDefaultMigratedKey] != true) {
                val updated = decoded.copy(
                    settings = decoded.settings.copy(gaplessPlayback = true),
                )
                context.usicDataStore.edit { editPrefs ->
                    editPrefs[gaplessDefaultMigratedKey] = true
                    editPrefs[stateKey] = json.encodeToString(updated)
                }
                updated
            } else {
                decoded
            }
        } catch (_: Exception) {
            StoredState()
        }
    }

    suspend fun saveState(state: StoredState) {
        try {
            val raw = json.encodeToString(state)
            context.usicDataStore.edit { prefs ->
                prefs[stateKey] = raw
            }
        } catch (_: Exception) {
            // Ignore write errors
        }
    }

    suspend fun loadAuthUser(): AuthUser? {
        return try {
            val prefs = context.usicDataStore.data.first()
            val raw = prefs[authKey] ?: return null
            json.decodeFromString<AuthUser>(raw)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveAuthUser(user: AuthUser?) {
        context.usicDataStore.edit { prefs ->
            if (user == null) {
                prefs.remove(authKey)
            } else {
                prefs[authKey] = json.encodeToString(user)
            }
        }
    }

    fun exportJson(state: StoredState): String = json.encodeToString(state)

    fun importJson(raw: String, fallback: StoredState): StoredState? {
        return try {
            val parsed = json.decodeFromString<StoredState>(raw)
            parsed.copy(
                settings = parsed.settings,
                localTracks = if (parsed.localTracks.isNotEmpty()) parsed.localTracks else fallback.localTracks,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun estimateBytes(state: StoredState): Long = try {
        json.encodeToString(state).toByteArray(Charsets.UTF_8).size.toLong()
    } catch (_: Exception) {
        0L
    }
}
