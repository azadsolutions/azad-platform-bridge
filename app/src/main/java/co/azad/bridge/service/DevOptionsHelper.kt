package co.azad.bridge.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.PowerManager
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat

object DevOptionsHelper {
    private const val PREFS = "dev_mode_widget"
    private const val KEEP_AWAKE = "keep_awake"
    private const val KEEP_UNLOCKED = "keep_unlocked"
    private const val SYNC_TIMEOUTS = "sync_timeouts"
    private const val NORMAL_SCREEN_TIMEOUT_MS = "normal_screen_timeout_ms"
    private const val DEV_SCREEN_TIMEOUT_MS = "dev_screen_timeout_ms"
    private const val NORMAL_LOCK_AFTER_TIMEOUT_MS = "normal_lock_after_timeout_ms"
    private const val DEV_LOCK_AFTER_TIMEOUT_MS = "dev_lock_after_timeout_ms"

    const val DEFAULT_NORMAL_SCREEN_TIMEOUT_MS = 30_000 // 30s
    const val DEFAULT_DEV_SCREEN_TIMEOUT_MS = 1_800_000 // 30m
    const val DEFAULT_NORMAL_LOCK_AFTER_TIMEOUT_MS = 5_000 // 5s
    const val DEFAULT_DEV_LOCK_AFTER_TIMEOUT_MS = 300_000 // 5m

    private var wakeLock: PowerManager.WakeLock? = null

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun keepAwake(context: Context) = prefs(context).getBoolean(KEEP_AWAKE, false)
    fun keepUnlocked(context: Context) = prefs(context).getBoolean(KEEP_UNLOCKED, false)
    fun isTimeoutSyncEnabled(context: Context) = prefs(context).getBoolean(SYNC_TIMEOUTS, true)
    fun setTimeoutSyncEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(SYNC_TIMEOUTS, enabled).apply()
        if (enabled) applyTimeoutSettings(context, isDevOptionsEnabled(context))
    }

    fun getNormalScreenTimeoutMs(context: Context) =
        prefs(context).getInt(NORMAL_SCREEN_TIMEOUT_MS, DEFAULT_NORMAL_SCREEN_TIMEOUT_MS)

    fun setNormalScreenTimeoutMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(NORMAL_SCREEN_TIMEOUT_MS, ms).apply()
        if (isTimeoutSyncEnabled(context) && !isDevOptionsEnabled(context)) {
            applyTimeoutSettings(context, devEnabled = false)
        }
    }

    fun getDevScreenTimeoutMs(context: Context) =
        prefs(context).getInt(DEV_SCREEN_TIMEOUT_MS, DEFAULT_DEV_SCREEN_TIMEOUT_MS)

    fun setDevScreenTimeoutMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(DEV_SCREEN_TIMEOUT_MS, ms).apply()
        if (isTimeoutSyncEnabled(context) && isDevOptionsEnabled(context)) {
            applyTimeoutSettings(context, devEnabled = true)
        }
    }

    fun getNormalLockAfterTimeoutMs(context: Context) =
        prefs(context).getInt(NORMAL_LOCK_AFTER_TIMEOUT_MS, DEFAULT_NORMAL_LOCK_AFTER_TIMEOUT_MS)

    fun setNormalLockAfterTimeoutMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(NORMAL_LOCK_AFTER_TIMEOUT_MS, ms).apply()
        if (isTimeoutSyncEnabled(context) && !isDevOptionsEnabled(context)) {
            applyTimeoutSettings(context, devEnabled = false)
        }
    }

    fun getDevLockAfterTimeoutMs(context: Context) =
        prefs(context).getInt(DEV_LOCK_AFTER_TIMEOUT_MS, DEFAULT_DEV_LOCK_AFTER_TIMEOUT_MS)

    fun setDevLockAfterTimeoutMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(DEV_LOCK_AFTER_TIMEOUT_MS, ms).apply()
        if (isTimeoutSyncEnabled(context) && isDevOptionsEnabled(context)) {
            applyTimeoutSettings(context, devEnabled = true)
        }
    }

    fun canWriteSystemSettings(context: Context): Boolean {
        return runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
    }

    fun openWriteSettingsPermission(context: Context) {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun getCurrentSystemScreenTimeoutMs(context: Context): Int {
        return runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        }.getOrDefault(-1)
    }

    fun getCurrentLockAfterTimeoutMs(context: Context): Int {
        return runCatching {
            Settings.Secure.getInt(context.contentResolver, "lock_screen_lock_after_timeout")
        }.getOrDefault(-1)
    }

    fun formatDuration(ms: Int): String {
        if (ms < 0) return "Unknown"
        if (ms == 0) return "Immediate"
        val sec = ms / 1000
        return if (sec < 60) "${sec}s" else "${sec / 60}m"
    }

    fun applyTimeoutSettings(context: Context, devEnabled: Boolean): Boolean {
        val screenMs = if (devEnabled) getDevScreenTimeoutMs(context) else getNormalScreenTimeoutMs(context)
        val lockMs = if (devEnabled) getDevLockAfterTimeoutMs(context) else getNormalLockAfterTimeoutMs(context)
        var screenOk = false
        var lockOk = false
        if (canWriteSystemSettings(context)) {
            screenOk = runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, screenMs)
                true
            }.getOrDefault(false)
        }
        if (hasPermission(context)) {
            lockOk = runCatching {
                Settings.Secure.putInt(context.contentResolver, "lock_screen_lock_after_timeout", lockMs)
                true
            }.getOrDefault(false)
        }
        return screenOk || lockOk
    }
    fun toggleKeepAwake(context: Context) {
        val next = !keepAwake(context)
        context.getSharedPreferences(PREFS, 0).edit().putBoolean(KEEP_AWAKE, next).apply()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (next) wakeLock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "AzAdBridge:DevMode").apply { acquire() }
        else wakeLock?.let { if (it.isHeld) it.release() }
        DevOptionsWidgetProvider.updateAllWidgets(context)
    }
    fun toggleKeepUnlocked(context: Context) {
        context.getSharedPreferences(PREFS, 0).edit().putBoolean(KEEP_UNLOCKED, !keepUnlocked(context)).apply()
        DevOptionsWidgetProvider.updateAllWidgets(context)
    }

    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isDevOptionsEnabled(context: Context): Boolean {
        return runCatching {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)
    }

    fun isAdbEnabled(context: Context): Boolean {
        return runCatching {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.ADB_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)
    }

    /**
     * Re-applies the wireless-debugging preference after boot or when the app
     * is opened. Android does not expose a public API for silently completing
     * host pairing, so this only keeps the device-side service enabled; the
     * first host still has to be approved in Wireless debugging.
     */
    fun ensureWirelessDebuggingEnabled(context: Context): Boolean {
        if (!hasPermission(context) || !isDevOptionsEnabled(context)) return false
        return runCatching {
            if (!isAdbEnabled(context)) {
                Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
            }
            val wireless = Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
            if (!wireless) {
                Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
            }
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
        }.getOrDefault(false)
    }

    /** Toggles USB debugging without changing the rest of Developer Options. */
    fun toggleUsbDebugging(context: Context, showToast: Boolean = false): Boolean? {
        if (!hasPermission(context)) {
            if (showToast) showPermissionToast(context)
            return null
        }

        val next = !isAdbEnabled(context)
        val changed = runCatching {
            // Android only accepts ADB changes while Developer Options is on.
            if (next) {
                Settings.Global.putInt(
                    context.contentResolver,
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    1
                )
            }
            Settings.Global.putInt(
                context.contentResolver,
                Settings.Global.ADB_ENABLED,
                if (next) 1 else 0
            )
            isAdbEnabled(context) == next
        }.getOrDefault(false)

        if (!changed) {
            if (showToast) Toast.makeText(context, "Unable to change USB debugging", Toast.LENGTH_SHORT).show()
            return null
        }
        DevOptionsWidgetProvider.updateAllWidgets(context)
        if (showToast) {
            Toast.makeText(context, "USB debugging: ${if (next) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
        }
        return next
    }

    /** Toggles wireless debugging independently of USB debugging. */
    fun toggleWirelessDebugging(context: Context, showToast: Boolean = false): Boolean? {
        if (!hasPermission(context)) {
            if (showToast) showPermissionToast(context)
            return null
        }
        if (!isDevOptionsEnabled(context)) {
            if (showToast) Toast.makeText(context, "Enable Developer Options first", Toast.LENGTH_SHORT).show()
            return null
        }

        val next = runCatching {
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) != 1
        }.getOrDefault(true)
        val changed = runCatching {
            Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", if (next) 1 else 0)
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == if (next) 1 else 0
        }.getOrDefault(false)
        if (!changed) {
            if (showToast) Toast.makeText(context, "Unable to change wireless debugging", Toast.LENGTH_SHORT).show()
            return null
        }
        DevOptionsWidgetProvider.updateAllWidgets(context)
        if (showToast) Toast.makeText(context, "Wireless debugging: ${if (next) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
        return next
    }

    /**
     * Toggles Developer Options (and USB Debugging) in 1 tap.
     * Returns the new enabled state if changed, or null if permission is missing.
     */
    fun setDevOptionsEnabled(context: Context, enabled: Boolean, showToast: Boolean = false): Boolean? {
        if (!hasPermission(context)) {
            if (showToast) showPermissionToast(context)
            return null
        }

        val ok = runCatching {
            if (enabled) {
                Settings.Global.putInt(
                    context.contentResolver,
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    1
                )
                Settings.Global.putInt(
                    context.contentResolver,
                    Settings.Global.ADB_ENABLED,
                    1
                )
                // Re-enable wireless debugging without clearing Android's
                // previously paired debugging hosts.
                ensureWirelessDebuggingEnabled(context)
            } else {
                Settings.Global.putInt(
                    context.contentResolver,
                    "adb_wifi_enabled",
                    0
                )
                Settings.Global.putInt(
                    context.contentResolver,
                    Settings.Global.ADB_ENABLED,
                    0
                )
                Settings.Global.putInt(
                    context.contentResolver,
                    Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                    0
                )
            }
            true
        }.getOrDefault(false)

        if (!ok) {
            if (showToast) Toast.makeText(context, "Unable to change Developer Options", Toast.LENGTH_SHORT).show()
            return null
        }

        val current = isDevOptionsEnabled(context)
        if (isTimeoutSyncEnabled(context)) {
            applyTimeoutSettings(context, current)
        }
        DevOptionsWidgetProvider.updateAllWidgets(context)
        runCatching {
            TileService.requestListeningState(
                context,
                ComponentName(context, DevOptionsTileService::class.java)
            )
        }
        if (showToast) {
            val timeoutNote = if (isTimeoutSyncEnabled(context)) {
                val s = formatDuration(if (current) getDevScreenTimeoutMs(context) else getNormalScreenTimeoutMs(context))
                val l = formatDuration(if (current) getDevLockAfterTimeoutMs(context) else getNormalLockAfterTimeoutMs(context))
                " • Screen $s / Lock $l"
            } else ""
            Toast.makeText(
                context,
                (if (current) "Dev Options: ON" else "Dev Options: OFF") + timeoutNote,
                Toast.LENGTH_SHORT
            ).show()
        }
        return current
    }

    fun toggle(context: Context, showToast: Boolean = true): Boolean? {
        val next = !isDevOptionsEnabled(context)
        return setDevOptionsEnabled(context, next, showToast = showToast)
    }

    fun openDevSettingsFallback(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun showPermissionToast(context: Context) {
        Toast.makeText(
            context,
            "Grant WRITE_SECURE_SETTINGS via ADB once to use one-tap controls",
            Toast.LENGTH_LONG
        ).show()
    }
}
