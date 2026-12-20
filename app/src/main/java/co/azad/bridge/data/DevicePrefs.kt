package co.azad.bridge.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class DevicePrefs(context: Context) {
    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "azad_bridge_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var apiBaseUrl: String
        get() = prefs.getString(KEY_API_BASE, "https://api.platform.azad.co") ?: "https://api.platform.azad.co"
        set(value) = prefs.edit().putString(KEY_API_BASE, value.trimEnd('/')).apply()

    var apiRoutePrefix: String
        get() = prefs.getString(KEY_API_ROUTE_PREFIX, "/api/v1") ?: "/api/v1"
        set(value) = prefs.edit().putString(KEY_API_ROUTE_PREFIX, value.trim('/').let { "/$it" }).apply()

    var deviceId: String?
        get() = prefs.getString(KEY_DEVICE_ID, null)
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value).apply()

    var deviceToken: String?
        get() = prefs.getString(KEY_DEVICE_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_DEVICE_TOKEN, value).apply()

    var deviceName: String
        get() = prefs.getString(KEY_DEVICE_NAME, "My Android Phone") ?: "My Android Phone"
        set(value) = prefs.edit().putString(KEY_DEVICE_NAME, value).apply()

    var smsSyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SMS_ENABLED, value).apply()

    var callSyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALL_SYNC, true)
        set(value) = prefs.edit().putBoolean(KEY_CALL_SYNC, value).apply()

    var contactsSyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_CONTACTS_SYNC, true)
        set(value) = prefs.edit().putBoolean(KEY_CONTACTS_SYNC, value).apply()

    var autoDialDirectly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DIAL, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DIAL, value).apply()

    var lastCallSyncTs: Long
        get() = prefs.getLong(KEY_LAST_CALL_TS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CALL_TS, value).apply()

    val isPaired: Boolean
        get() = !deviceToken.isNullOrBlank() && !deviceId.isNullOrBlank()

    fun clearPairing() {
        prefs.edit()
            .remove(KEY_DEVICE_ID)
            .remove(KEY_DEVICE_TOKEN)
            .apply()
    }

    companion object {
        private const val KEY_API_BASE = "api_base"
        private const val KEY_API_ROUTE_PREFIX = "api_route_prefix"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_TOKEN = "device_token"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_SMS_ENABLED = "sms_enabled"
        private const val KEY_CALL_SYNC = "call_sync"
        private const val KEY_CONTACTS_SYNC = "contacts_sync"
        private const val KEY_AUTO_DIAL = "auto_dial"
        private const val KEY_LAST_CALL_TS = "last_call_ts"
    }
}
