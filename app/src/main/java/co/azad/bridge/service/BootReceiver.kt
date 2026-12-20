package co.azad.bridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.azad.bridge.data.DevicePrefs

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            DevOptionsHelper.ensureWirelessDebuggingEnabled(context)
            val prefs = DevicePrefs(context)
            if (prefs.isPaired) {
                BridgeConnectionService.start(context)
            }
        }
    }
}
