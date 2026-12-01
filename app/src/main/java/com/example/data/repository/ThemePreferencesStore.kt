package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.squadPrefsDataStore by preferencesDataStore(name = "squadvault_preferences")

data class NotificationPreferences(
    val chatEnabled: Boolean = true,
    val urgentEnabled: Boolean = true,
    val promosEnabled: Boolean = true
)

class ThemePreferencesStore(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_preset_id")
    private val lastFamilyKey = stringPreferencesKey("last_active_family_id")
    private val onboardingDoneKey = booleanPreferencesKey("onboarding_completed")
    private val notifyChatKey = booleanPreferencesKey("notify_chat_enabled")
    private val notifyUrgentKey = booleanPreferencesKey("notify_urgent_enabled")
    private val notifyPromosKey = booleanPreferencesKey("notify_promos_enabled")

    val themePresetFlow: Flow<AppThemePreset> = context.squadPrefsDataStore.data.map { prefs ->
        AppThemePreset.fromId(prefs[themeKey])
    }

    val lastActiveFamilyIdFlow: Flow<String?> = context.squadPrefsDataStore.data.map { prefs ->
        prefs[lastFamilyKey]
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.squadPrefsDataStore.data.map { prefs ->
        prefs[onboardingDoneKey] ?: false
    }

    val notificationPreferencesFlow: Flow<NotificationPreferences> = context.squadPrefsDataStore.data.map { prefs ->
        NotificationPreferences(
            chatEnabled = prefs[notifyChatKey] ?: true,
            urgentEnabled = prefs[notifyUrgentKey] ?: true,
            promosEnabled = prefs[notifyPromosKey] ?: true
        )
    }

    suspend fun getNotificationPreferences(): NotificationPreferences =
        notificationPreferencesFlow.first()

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

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.squadPrefsDataStore.edit { prefs ->
            prefs[onboardingDoneKey] = completed
        }
    }

    suspend fun setChatNotificationsEnabled(enabled: Boolean) {
        context.squadPrefsDataStore.edit { prefs ->
            prefs[notifyChatKey] = enabled
        }
    }

    suspend fun setUrgentNotificationsEnabled(enabled: Boolean) {
        context.squadPrefsDataStore.edit { prefs ->
            prefs[notifyUrgentKey] = enabled
        }
    }

    suspend fun setPromoNotificationsEnabled(enabled: Boolean) {
        context.squadPrefsDataStore.edit { prefs ->
            prefs[notifyPromosKey] = enabled
        }
    }
}
