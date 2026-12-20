package co.azad.bridge.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import co.azad.bridge.R

class DevOptionsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) {
            DevOptionsHelper.toggle(context, showToast = true)
            updateAllWidgets(context)
        } else if (intent.action == ACTION_USB) {
            DevOptionsHelper.toggleUsbDebugging(context, showToast = true)
            updateAllWidgets(context)
        } else if (intent.action == ACTION_WIRELESS) {
            DevOptionsHelper.toggleWirelessDebugging(context, showToast = true)
            updateAllWidgets(context)
        } else if (intent.action == ACTION_AWAKE) {
            DevOptionsHelper.toggleKeepAwake(context)
        } else if (intent.action == ACTION_UNLOCKED) {
            DevOptionsHelper.toggleKeepUnlocked(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "co.azad.bridge.ACTION_TOGGLE_DEV_OPTIONS"
        const val ACTION_USB = "co.azad.bridge.ACTION_TOGGLE_USB_DEBUGGING"
        const val ACTION_WIRELESS = "co.azad.bridge.ACTION_TOGGLE_WIRELESS_DEBUGGING"
        const val ACTION_AWAKE = "co.azad.bridge.ACTION_TOGGLE_KEEP_AWAKE"
        const val ACTION_UNLOCKED = "co.azad.bridge.ACTION_TOGGLE_KEEP_UNLOCKED"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, DevOptionsWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val enabled = DevOptionsHelper.isDevOptionsEnabled(context)
            val views = RemoteViews(context.packageName, R.layout.widget_dev_options)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (enabled) R.drawable.widget_dev_bg_on else R.drawable.widget_dev_bg_off
            )
            views.setTextViewText(R.id.widget_status, if (enabled) "DEV ON" else "DEV OFF")
            val wireless = runCatching { android.provider.Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1 }.getOrDefault(false)
            views.setTextViewText(R.id.widget_usb, "USB debugging: ${if (DevOptionsHelper.isAdbEnabled(context)) "Connected" else "Off"}")
            views.setTextViewText(R.id.widget_wireless, "Wireless debugging: ${if (wireless) "On" else "Off"}")
            views.setTextViewText(R.id.widget_awake, "Keep screen awake: ${if (DevOptionsHelper.keepAwake(context)) "On" else "Off"}")
            views.setTextViewText(R.id.widget_unlocked, "Keep unlocked while connected: ${if (DevOptionsHelper.keepUnlocked(context)) "On" else "Off"}")

            val toggleIntent = Intent(context, DevOptionsWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            // RemoteViews child views do not inherit the root click handler on
            // several launchers. Bind the Dev Mode/status area explicitly so
            // it always broadcasts the toggle instead of opening MainActivity.
            views.setOnClickPendingIntent(R.id.widget_icon, pendingIntent)
            views.setOnClickPendingIntent(R.id.widget_status, pendingIntent)
            views.setOnClickPendingIntent(R.id.widget_usb, actionIntent(context, ACTION_USB, appWidgetId + 3000))
            views.setOnClickPendingIntent(R.id.widget_wireless, actionIntent(context, ACTION_WIRELESS, appWidgetId + 4000))
            views.setOnClickPendingIntent(R.id.widget_awake, actionIntent(context, ACTION_AWAKE, appWidgetId + 1000))
            views.setOnClickPendingIntent(R.id.widget_unlocked, actionIntent(context, ACTION_UNLOCKED, appWidgetId + 2000))
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(context, requestCode, Intent(context, DevOptionsWidgetProvider::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
