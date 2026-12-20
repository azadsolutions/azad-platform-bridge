package co.azad.bridge.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import co.azad.bridge.data.SimSlotInfo

object SimHelper {
    @SuppressLint("MissingPermission")
    fun getSimSlots(context: Context): List<SimSlotInfo> {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return emptyList()

        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return emptyList()
        val list = runCatching { subManager.activeSubscriptionInfoList }.getOrNull() ?: return emptyList()

        return list.sortedBy { it.simSlotIndex }.map { info ->
            @Suppress("DEPRECATION")
            val number = runCatching { info.number ?: "" }.getOrDefault("")
            SimSlotInfo(
                slot = info.simSlotIndex,
                subId = info.subscriptionId,
                carrier = info.carrierName?.toString() ?: "SIM ${info.simSlotIndex + 1}",
                number = number
            )
        }
    }

    fun getSubscriptionIdForSlot(context: Context, slot: Int): Int? {
        return getSimSlots(context).firstOrNull { it.slot == slot }?.subId
    }

    fun getBatteryInfo(context: Context): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    fun getNetworkType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "unknown"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            else -> "Other"
        }
    }
}
