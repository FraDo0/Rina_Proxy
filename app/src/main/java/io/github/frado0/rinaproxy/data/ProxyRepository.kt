package io.github.frado0.rinaproxy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    /** Runs the one-time legacy-plaintext → encrypted-storage migration without blocking reads. */
    private val migrationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        prefs[KEY_PROFILES].decodeProfiles().ifEmpty { defaultProfiles }
    }

    val activeProfileId: Flow<String?> = store.data.map { prefs -> prefs[KEY_ACTIVE_ID] }

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        prefs[KEY_SETTINGS].decodeSettings()
    }

    /** Currently selected profile; degrades to empty if the selection is deleted. */
    val activeProfile: Flow<ProxyProfile?> =
        combine(profiles, activeProfileId) { list, id ->
            list.firstOrNull { it.id == id } ?: list.firstOrNull()
        }

    suspend fun upsertProfile(profile: ProxyProfile) {
        store.edit { prefs ->
            val list = prefs[KEY_PROFILES].decodeProfiles().toMutableList()
            val index = list.indexOfFirst { it.id == profile.id }
            if (index >= 0) list[index] = profile else list += profile
            prefs[KEY_PROFILES] = list.encodeEncrypted()
            // The first profile is automatically set as the active profile
            if (prefs[KEY_ACTIVE_ID] == null) prefs[KEY_ACTIVE_ID] = profile.id
        }
    }

    suspend fun deleteProfile(id: String) {
        store.edit { prefs ->
            val list = prefs[KEY_PROFILES].decodeProfiles()
                .filterNot { it.id == id }
            prefs[KEY_PROFILES] = list.encodeEncrypted()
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

    /**
     * Decodes the stored profile list, transparently migrating legacy plaintext JSON to
     * encrypted storage on first read.
     */
    private fun String?.decodeProfiles(): List<ProxyProfile> {
        if (this.isNullOrEmpty()) return emptyList()
        ProfileCipher.decrypt(this)?.let { return it.decodeOr(emptyList()) }
        // Legacy plaintext from before credential encryption existed: decode it, then re-store encrypted
        val legacy = decodeOr(emptyList<ProxyProfile>())
        if (legacy.isNotEmpty()) migrateToEncrypted(this)
        return legacy
    }

    /**
     * Re-encrypts a legacy plaintext profile list in the background. Guarded by an equality
     * check so a concurrent edit that already replaced the value is never clobbered.
     */
    private fun migrateToEncrypted(legacy: String) {
        migrationScope.launch {
            store.edit { prefs ->
                if (prefs[KEY_PROFILES] == legacy) {
                    prefs[KEY_PROFILES] = ProfileCipher.encrypt(legacy)
                }
            }
        }
    }

    private fun List<ProxyProfile>.encodeEncrypted(): String =
        ProfileCipher.encrypt(json.encodeToString(this))

    /**
     * Decodes settings, migrating installs that still persist the removed per-app
     * "PROFILES" routing mode back to ALL — decoding it as-is would throw on the
     * unknown enum value and silently reset every other setting to defaults.
     */
    private fun String?.decodeSettings(): AppSettings {
        if (this.isNullOrEmpty()) return AppSettings()
        return runCatching {
            val element = json.parseToJsonElement(this)
            val patched = if (element.jsonObject["routingMode"]?.jsonPrimitive?.contentOrNull == "PROFILES") {
                JsonObject(element.jsonObject + ("routingMode" to JsonPrimitive("ALL")))
            } else {
                element
            }
            json.decodeFromJsonElement<AppSettings>(patched)
        }.getOrDefault(AppSettings())
    }

    private companion object {
        val KEY_PROFILES = stringPreferencesKey("profiles")
        val KEY_ACTIVE_ID = stringPreferencesKey("active_profile_id")
        val KEY_SETTINGS = stringPreferencesKey("settings")
    }
}
