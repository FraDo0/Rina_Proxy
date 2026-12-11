package io.github.frado0.rinaproxy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rinaproxy")

/**
 * Single source of truth for profiles and settings.
 *
 * The data is tiny (a few dozen profiles), so JSON strings in DataStore Preferences
 * are used directly instead of Room — no annotation processor and more stable builds.
 */
class ProxyRepository(context: Context) {

    private val store = context.applicationContext.dataStore

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val defaultProfiles = listOf(
        ProxyProfile(
            id = "default_socks5",
            name = "Local SOCKS5 Proxy",
            type = io.github.frado0.rinaproxy.data.model.ProxyType.SOCKS5,
            host = "127.0.0.1",
            port = 1080,
        ),
        ProxyProfile(
            id = "default_http",
            name = "Local HTTP Proxy",
            type = io.github.frado0.rinaproxy.data.model.ProxyType.HTTP,
            host = "127.0.0.1",
            port = 8080,
        ),
    )

    val profiles: Flow<List<ProxyProfile>> = store.data.map { prefs ->
        val list = prefs[KEY_PROFILES].decodeOr(emptyList<ProxyProfile>())
        list.ifEmpty { defaultProfiles }
    }

    val activeProfileId: Flow<String?> = store.data.map { prefs -> prefs[KEY_ACTIVE_ID] }

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        prefs[KEY_SETTINGS].decodeOr(AppSettings())
    }

    /** Currently selected profile; degrades to empty if the selection is deleted. */
    val activeProfile: Flow<ProxyProfile?> =
        combine(profiles, activeProfileId) { list, id ->
            list.firstOrNull { it.id == id } ?: list.firstOrNull()
        }

    suspend fun upsertProfile(profile: ProxyProfile) {
        store.edit { prefs ->
            val list = prefs[KEY_PROFILES].decodeOr(emptyList<ProxyProfile>()).toMutableList()
            val index = list.indexOfFirst { it.id == profile.id }
            if (index >= 0) list[index] = profile else list += profile
            prefs[KEY_PROFILES] = json.encodeToString(list)
            // The first profile is automatically set as the active profile
            if (prefs[KEY_ACTIVE_ID] == null) prefs[KEY_ACTIVE_ID] = profile.id
        }
    }

    suspend fun deleteProfile(id: String) {
        store.edit { prefs ->
            val list = prefs[KEY_PROFILES].decodeOr(emptyList<ProxyProfile>())
                .filterNot { it.id == id }
            prefs[KEY_PROFILES] = json.encodeToString(list)
            if (prefs[KEY_ACTIVE_ID] == id) {
                val next = list.firstOrNull()?.id
                if (next == null) prefs.remove(KEY_ACTIVE_ID) else prefs[KEY_ACTIVE_ID] = next
            }
        }
    }

    suspend fun setActiveProfile(id: String) {
        store.edit { prefs -> prefs[KEY_ACTIVE_ID] = id }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val current = prefs[KEY_SETTINGS].decodeOr(AppSettings())
            prefs[KEY_SETTINGS] = json.encodeToString(transform(current))
        }
    }

    /** Lets VpnService take a snapshot at startup instead of holding a long-lived Flow subscription. */
    suspend fun snapshot(): Pair<ProxyProfile?, AppSettings> =
        activeProfile.first() to settings.first()

    fun newProfileId(): String = UUID.randomUUID().toString()

    private inline fun <reified T> String?.decodeOr(fallback: T): T {
        if (this.isNullOrEmpty()) return fallback
        return runCatching { json.decodeFromString<T>(this) }.getOrDefault(fallback)
    }

    private companion object {
        val KEY_PROFILES = stringPreferencesKey("profiles")
        val KEY_ACTIVE_ID = stringPreferencesKey("active_profile_id")
        val KEY_SETTINGS = stringPreferencesKey("settings")
    }
}
