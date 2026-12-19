package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.walletFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "walletflow_settings"
)

data class AppSettings(
    val isDarkTheme: Boolean = true,
    val isBalanceMasked: Boolean = false,
    val isPinEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val lastBackupMillis: Long = 0L,
    val backupNudgeDismissedAtMillis: Long = 0L,
    val isNotificationCaptureEnabled: Boolean = false,
    val hiddenTabs: Set<String> = emptySet(),
    val cardUtilizationAlertPercent: Int = 30
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val BALANCE_MASKED = booleanPreferencesKey("balance_masked")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val BACKUP_NUDGE_DISMISSED_AT = longPreferencesKey("backup_nudge_dismissed_at")
        val NOTIFICATION_CAPTURE_ENABLED = booleanPreferencesKey("notification_capture_enabled")
        val HIDDEN_TABS = stringSetPreferencesKey("hidden_tabs")
        val CARD_UTIL_ALERT_PERCENT = intPreferencesKey("card_util_alert_percent")
    }

    val settingsFlow: Flow<AppSettings> = context.walletFlowDataStore.data.map { prefs ->
        AppSettings(
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            isBalanceMasked = prefs[Keys.BALANCE_MASKED] ?: false,
            isPinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            hasPinConfigured = !prefs[Keys.PIN_HASH].isNullOrBlank(),
            isBiometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            lastBackupMillis = prefs[Keys.LAST_BACKUP_MILLIS] ?: 0L,
            backupNudgeDismissedAtMillis = prefs[Keys.BACKUP_NUDGE_DISMISSED_AT] ?: 0L,
            isNotificationCaptureEnabled = prefs[Keys.NOTIFICATION_CAPTURE_ENABLED] ?: false,
            hiddenTabs = prefs[Keys.HIDDEN_TABS] ?: emptySet(),
            cardUtilizationAlertPercent = prefs[Keys.CARD_UTIL_ALERT_PERCENT] ?: 30
        )
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = isDark
        }
    }

    suspend fun toggleBalanceMasked() {
        context.walletFlowDataStore.edit { prefs ->
            val current = prefs[Keys.BALANCE_MASKED] ?: false
            prefs[Keys.BALANCE_MASKED] = !current
        }
    }

    suspend fun setPinLock(pin: String) {
        val saltBytes = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        val hash = sha256Hex("$salt:$pin")
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_ENABLED] = true
        }
    }

    suspend fun disablePinLock() {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.PIN_ENABLED] = false
            prefs[Keys.BIOMETRIC_ENABLED] = false
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun recordBackupExported(timestampMillis: Long = System.currentTimeMillis()) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_MILLIS] = timestampMillis
        }
    }

    suspend fun dismissBackupNudge(timestampMillis: Long = System.currentTimeMillis()) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.BACKUP_NUDGE_DISMISSED_AT] = timestampMillis
        }
    }

    suspend fun setNotificationCaptureEnabled(enabled: Boolean) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_CAPTURE_ENABLED] = enabled
        }
    }

    suspend fun isNotificationCaptureEnabledNow(): Boolean {
        return context.walletFlowDataStore.data.first()[Keys.NOTIFICATION_CAPTURE_ENABLED] ?: false
    }

    suspend fun setTabVisible(tabKey: String, visible: Boolean) {
        if (tabKey == "OVERVIEW") return
        context.walletFlowDataStore.edit { prefs ->
            val current = (prefs[Keys.HIDDEN_TABS] ?: emptySet()).toMutableSet()
            if (visible) {
                current.remove(tabKey)
            } else {
                current.add(tabKey)
            }
            prefs[Keys.HIDDEN_TABS] = current
        }
    }

    suspend fun resetHiddenTabs() {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.HIDDEN_TABS] = emptySet()
        }
    }

    suspend fun setCardUtilizationAlertPercent(percent: Int) {
        context.walletFlowDataStore.edit { prefs ->
            prefs[Keys.CARD_UTIL_ALERT_PERCENT] = percent.coerceIn(0, 100)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.walletFlowDataStore.data.first()
        val storedHash = prefs[Keys.PIN_HASH] ?: return false
        val salt = prefs[Keys.PIN_SALT].orEmpty()
        val candidate = if (salt.isNotEmpty()) sha256Hex("$salt:$pin") else sha256Hex(pin)
        return MessageDigest.isEqual(storedHash.toByteArray(), candidate.toByteArray())
    }

    companion object {
        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
