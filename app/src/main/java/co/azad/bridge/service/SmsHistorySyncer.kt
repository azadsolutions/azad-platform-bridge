package co.azad.bridge.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

class SmsHistorySyncer(
    private val context: Context,
    private val prefs: DevicePrefs,
    private val api: ApiClient
) {
    /**
     * Syncs up to `maxTotal` SMS messages (inbox + sent) in safe chunks of 100.
     */
    suspend fun syncAllSms(maxTotal: Int = 2000): Int {
        if (!prefs.isPaired || !prefs.smsSyncEnabled) return 0
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return 0

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.TYPE,
            Telephony.Sms.DATE
        )

        var totalUploaded = 0
        var batch = JSONArray()
        val nameCache = HashMap<String, String?>()

        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            "${Telephony.Sms.TYPE} IN (?, ?)",
            arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString(), Telephony.Sms.MESSAGE_TYPE_SENT.toString()),
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

            var count = 0
            while (cursor.moveToNext() && count < maxTotal) {
                val id = cursor.getString(idIdx) ?: continue
                val address = cursor.getString(addrIdx)?.trim() ?: continue
                val body = cursor.getString(bodyIdx)?.trim() ?: continue
                if (address.isEmpty() || body.isEmpty()) continue

                val type = cursor.getInt(typeIdx)
                val dateMs = cursor.getLong(dateIdx)
                val direction = if (type == Telephony.Sms.MESSAGE_TYPE_SENT) "outbound" else "inbound"

                val contactName = nameCache.getOrPut(address) {
                    PhoneLookupHelper.resolveContactName(context, address)
                }

                val obj = JSONObject()
                    .put("android_sms_id", "hist_$id")
                    .put("address", address)
                    .put("body", body)
                    .put("direction", direction)
                    .put("created_at", Instant.ofEpochMilli(dateMs).toString())
                if (!contactName.isNullOrBlank()) {
                    obj.put("contact_name", contactName)
                }
                batch.put(obj)
                count += 1

                if (batch.length() >= 100) {
                    if (api.uploadSmsHistory(batch)) totalUploaded += batch.length()
                    batch = JSONArray()
                }
            }
        }

        if (batch.length() > 0) {
            if (api.uploadSmsHistory(batch)) totalUploaded += batch.length()
        }

        return totalUploaded
    }
}
