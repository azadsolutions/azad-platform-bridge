package co.azad.bridge.service

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import co.azad.bridge.data.ApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsSender(
    private val context: Context,
    private val api: ApiClient,
    private val scope: CoroutineScope
) {
    fun sendSms(smsId: String, to: String, body: String, simSlot: Int?): Result<Unit> = runCatching {
        val subId = simSlot?.let { SimHelper.getSubscriptionIdForSlot(context, it) }
        val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subId != null) base.createForSubscriptionId(subId) else base
        } else {
            @Suppress("DEPRECATION")
            if (subId != null) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }

        val sentAction = "co.azad.bridge.SMS_SENT.$smsId"
        val deliveredAction = "co.azad.bridge.SMS_DELIVERED.$smsId"

        val sentReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                runCatching { context.unregisterReceiver(this) }
                val ok = resultCode == Activity.RESULT_OK
                scope.launch(Dispatchers.IO) {
                    if (ok) {
                        api.postSmsStatus(smsId, "sent")
                    } else {
                        api.postSmsStatus(smsId, "failed", "Android SmsManager error code $resultCode")
                    }
                }
            }
        }

        val deliveredReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                runCatching { context.unregisterReceiver(this) }
                if (resultCode == Activity.RESULT_OK) {
                    scope.launch(Dispatchers.IO) {
                        api.postSmsStatus(smsId, "delivered")
                    }
                }
            }
        }

        ContextCompat.registerReceiver(context, sentReceiver, IntentFilter(sentAction), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(context, deliveredReceiver, IntentFilter(deliveredAction), ContextCompat.RECEIVER_NOT_EXPORTED)

        val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        val sentIntent = PendingIntent.getBroadcast(context, smsId.hashCode(), Intent(sentAction).setPackage(context.packageName), flags)
        val deliveredIntent = PendingIntent.getBroadcast(context, smsId.hashCode() + 1, Intent(deliveredAction).setPackage(context.packageName), flags)

        val parts = smsManager.divideMessage(body)
        if (parts.size > 1) {
            val sentIntents = ArrayList<PendingIntent>().apply {
                for (i in parts.indices) add(if (i == 0) sentIntent else PendingIntent.getBroadcast(context, smsId.hashCode() + i + 10, Intent(sentAction).setPackage(context.packageName), flags))
            }
            val deliveredIntents = ArrayList<PendingIntent>().apply {
                for (i in parts.indices) add(if (i == 0) deliveredIntent else PendingIntent.getBroadcast(context, smsId.hashCode() + i + 100, Intent(deliveredAction).setPackage(context.packageName), flags))
            }
            smsManager.sendMultipartTextMessage(to, null, parts, sentIntents, deliveredIntents)
        } else {
            smsManager.sendTextMessage(to, null, body, sentIntent, deliveredIntent)
        }
    }
}
