package co.azad.bridge.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

class CallLogSyncer(
    private val context: Context,
    private val prefs: DevicePrefs,
    private val api: ApiClient
) {
    suspend fun syncRecentCalls(forceRecentResync: Boolean = false): Int {
        if (!prefs.isPaired || !prefs.callSyncEnabled) return 0
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return 0

        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val since = if (!forceRecentResync && prefs.lastCallSyncTs > 0L) prefs.lastCallSyncTs else sevenDaysAgo
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.CACHED_NAME
        )

        val calls = JSONArray()
        var maxDate = since

        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            "${CallLog.Calls.DATE} > ?",
            arrayOf(since.toString()),
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val numIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val durIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
            val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)

            while (cursor.moveToNext() && calls.length() < 100) {
                val id = cursor.getString(idIdx) ?: continue
                val number = cursor.getString(numIdx)?.trim() ?: continue
                if (number.isEmpty()) continue
                val typeInt = cursor.getInt(typeIdx)
                val dateMs = cursor.getLong(dateIdx)
                val duration = cursor.getInt(durIdx)
                val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
                val contactName = cachedName?.takeIf { it.isNotEmpty() }
                    ?: PhoneLookupHelper.resolveContactName(context, number)

                val direction = when (typeInt) {
                    CallLog.Calls.OUTGOING_TYPE -> "outbound"
                    CallLog.Calls.MISSED_TYPE -> "missed"
                    CallLog.Calls.REJECTED_TYPE -> "rejected"
                    else -> "inbound"
                }

                val obj = JSONObject()
                    .put("android_call_id", id)
                    .put("phone", number)
                    .put("direction", direction)
                    .put("duration_seconds", duration)
                    .put("started_at", Instant.ofEpochMilli(dateMs).toString())
                if (!contactName.isNullOrBlank()) {
                    obj.put("contact_name", contactName)
                }
                calls.put(obj)
                if (dateMs > maxDate) maxDate = dateMs
            }
        }

        if (calls.length() == 0) return 0
        val ok = api.uploadCallLogs(calls)
        if (ok) {
            if (maxDate > prefs.lastCallSyncTs) prefs.lastCallSyncTs = maxDate
            return calls.length()
        }
        return 0
    }
}
