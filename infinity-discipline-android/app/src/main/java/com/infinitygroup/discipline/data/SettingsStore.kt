package com.infinitygroup.discipline.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

enum class ThemeMode { DARK, LIGHT, SYSTEM }

data class AppSettings(
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.DARK,
    /** Encrypted salt and hash of the PIN, or null when the app lock is off. */
    val pinRecord: String? = null,
    val biometric: Boolean = false,
    val autoLockMinutes: Int = 1,
    val blockScreenshots: Boolean = false,
    val failedPins: Int = 0,
    val pinBlockedUntil: Long = 0,
)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.store

    val settings = store.data.map { p ->
        AppSettings(
            onboarded = p[ONBOARDED] ?: false,
            theme = p[THEME]?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } } ?: ThemeMode.DARK,
            pinRecord = p[PIN],
            biometric = p[BIOMETRIC] ?: false,
            autoLockMinutes = p[AUTO_LOCK] ?: 1,
            blockScreenshots = p[SCREENSHOTS] ?: false,
            failedPins = p[FAILED] ?: 0,
            pinBlockedUntil = p[BLOCKED] ?: 0,
        )
    }

    suspend fun now() = settings.first()

    suspend fun setOnboarded(value: Boolean) = store.edit { it[ONBOARDED] = value }
    suspend fun setTheme(value: ThemeMode) = store.edit { it[THEME] = value.name }
    suspend fun setBiometric(value: Boolean) = store.edit { it[BIOMETRIC] = value }
    suspend fun setAutoLock(minutes: Int) = store.edit { it[AUTO_LOCK] = minutes }
    suspend fun setBlockScreenshots(value: Boolean) = store.edit { it[SCREENSHOTS] = value }

    suspend fun setPin(record: String?) = store.edit {
        if (record == null) {
            it.remove(PIN)
            it[BIOMETRIC] = false
        } else it[PIN] = record
        it[FAILED] = 0
        it[BLOCKED] = 0
    }

    suspend fun setPinFailures(count: Int, blockedUntil: Long) = store.edit {
        it[FAILED] = count
        it[BLOCKED] = blockedUntil
    }

    /** Returns false when this reminder has already been delivered for the same slot. */
    suspend fun claimDelivery(key: String, slot: String): Boolean {
        var fresh = false
        store.edit {
            val pref = stringPreferencesKey("delivered_$key")
            fresh = it[pref] != slot
            it[pref] = slot
        }
        return fresh
    }

    suspend fun clear() = store.edit { it.clear() }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val THEME = stringPreferencesKey("theme")
        val PIN = stringPreferencesKey("pin")
        val BIOMETRIC = booleanPreferencesKey("biometric")
        val AUTO_LOCK = intPreferencesKey("auto_lock")
        val SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val FAILED = intPreferencesKey("failed_pins")
        val BLOCKED = longPreferencesKey("pin_blocked_until")
    }
}
