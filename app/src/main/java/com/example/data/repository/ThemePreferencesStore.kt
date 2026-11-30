package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.ui.theme.AppThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.squadPrefsDataStore by preferencesDataStore(name = "squadvault_preferences")

class ThemePreferencesStore(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_preset_id")
    private val lastFamilyKey = stringPreferencesKey("last_active_family_id")
    private val steamProxyUrlKey = stringPreferencesKey("steam_proxy_url")

    val themePresetFlow: Flow<AppThemePreset> = context.squadPrefsDataStore.data.map { prefs ->
        AppThemePreset.fromId(prefs[themeKey])
    }

    val lastActiveFamilyIdFlow: Flow<String?> = context.squadPrefsDataStore.data.map { prefs ->
        prefs[lastFamilyKey]
    }

    val steamProxyUrlFlow: Flow<String> = context.squadPrefsDataStore.data.map { prefs ->
        val custom = prefs[steamProxyUrlKey]?.trim().orEmpty()
        val fromBuild = BuildConfig.STEAM_PROXY_URL.trim().takeUnless { it.equals("UNCONFIGURED", ignoreCase = true) }.orEmpty()
        custom.ifBlank { fromBuild }
    }

    suspend fun setThemePreset(preset: AppThemePreset) {
        context.squadPrefsDataStore.edit { prefs ->
            prefs[themeKey] = preset.id
        }
    }

    suspend fun setLastActiveFamilyId(familyId: String?) {
        context.squadPrefsDataStore.edit { prefs ->
            if (familyId.isNullOrBlank()) prefs.remove(lastFamilyKey)
            else prefs[lastFamilyKey] = familyId
        }
    }

    suspend fun setSteamProxyUrl(url: String) {
        context.squadPrefsDataStore.edit { prefs ->
            val cleaned = url.trim().trimEnd('/')
            if (cleaned.isBlank()) prefs.remove(steamProxyUrlKey)
            else prefs[steamProxyUrlKey] = cleaned
        }
    }
}
