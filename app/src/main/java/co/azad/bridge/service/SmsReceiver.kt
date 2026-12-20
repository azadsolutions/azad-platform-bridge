package co.azad.bridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val prefs = DevicePrefs(context)
        if (!prefs.isPaired || !prefs.smsSyncEnabled) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Reassemble multipart SMS PDUs by originating address
        val grouped = LinkedHashMap<String, StringBuilder>()
        var timestamp = System.currentTimeMillis()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "unknown"
            grouped.getOrPut(sender) { StringBuilder() }.append(sms.messageBody ?: "")
            timestamp = sms.timestampMillis
        }

        val subId = intent.getIntExtra("subscription", -1)
        val simSlot = if (subId >= 0) {
            SimHelper.getSimSlots(context).firstOrNull { it.subId == subId }?.slot
        } else null

        val pendingResult = goAsync()
        val api = ApiClient(prefs)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for ((sender, bodyBuilder) in grouped) {
                    val body = bodyBuilder.toString()
                    val dedupId = "${sender}_${timestamp}_${body.hashCode()}"
                    val contactName = PhoneLookupHelper.resolveContactName(context, sender)
                    var ok = api.postInboundSms(sender, body, simSlot, dedupId, contactName)
                    if (!ok) {
                        kotlinx.coroutines.delay(4_000)
                        ok = api.postInboundSms(sender, body, simSlot, dedupId, contactName)
                    }
                    BridgeConnectionService.appendLog(
                        if (ok) "SMS received from $sender" else "SMS upload pending for $sender"
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
