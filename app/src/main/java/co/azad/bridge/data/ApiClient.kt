package co.azad.bridge.data

import android.os.Build
import co.azad.bridge.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SimSlotInfo(
    val slot: Int,
    val subId: Int,
    val carrier: String,
    val number: String
)

data class PendingCommand(
    val id: String,
    val commandType: String,
    val payload: JSONObject
)

data class SyncContactItem(
    val externalId: String,
    val displayName: String,
    val company: String,
    val jobTitle: String?,
    val email: String?,
    val phones: List<String>
)

class ApiClient(private val prefs: DevicePrefs) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeApiBase(value: String): String {
        val base = value.trim().trimEnd('/')
        return if (base.equals("https://api.busivio.com", ignoreCase = true)) {
            "https://api.busivio.com"
        } else {
            base
        }
    }

    private fun normalizeRoutePrefix(apiBase: String, value: String): String {
        val prefix = value.trim().trim('/').let { "/$it" }
        return if (prefix == "/api/v1" && normalizeApiBase(apiBase).equals("https://api.busivio.com", ignoreCase = true)) {
            "/api/v1/t/azad"
        } else {
            prefix
        }
    }

    private fun bridgePath(suffix: String): String =
        "${prefs.apiRoutePrefix.trimEnd('/')}/android-bridge$suffix"

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .pingInterval(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun resetConnections() {
        runCatching { httpClient.connectionPool.evictAll() }
    }

    suspend fun pairDevice(
        apiBase: String,
        pairingCode: String,
        deviceName: String,
        simSlots: List<SimSlotInfo>,
        apiRoutePrefix: String = prefs.apiRoutePrefix
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedBase = normalizeApiBase(apiBase)
            val resolvedPrefix = normalizeRoutePrefix(resolvedBase, apiRoutePrefix)
            val simsJson = JSONArray()
            simSlots.forEach { s ->
                simsJson.put(
                    JSONObject()
                        .put("slot", s.slot)
                        .put("subId", s.subId)
                        .put("carrier", s.carrier)
                        .put("number", s.number)
                )
            }
            val body = JSONObject()
                .put("pairing_code", pairingCode)
                .put("device_name", deviceName)
                .put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("android_version", Build.VERSION.RELEASE)
                .put("app_version", BuildConfig.VERSION_NAME)
                .put("api_prefix", resolvedPrefix)
                .put("sim_slots", simsJson)

            val req = Request.Builder()
                .url("$resolvedBase$resolvedPrefix/android-bridge/pair")
                .post(body.toString().toRequestBody(jsonType))
                .build()

            httpClient.newCall(req).execute().use { res ->
                val text = res.body?.string() ?: ""
                val json = runCatching { JSONObject(text) }.getOrElse {
                    error("Pairing failed (HTTP ${res.code}): ${text.trim().take(180)}")
                }
                if (!res.isSuccessful || !json.optBoolean("ok", false)) {
                    val msg = json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: json.optString("message").takeIf { it.isNotBlank() }
                        ?: "Pairing failed (HTTP ${res.code})"
                    error(msg)
                }
                val data = json.optJSONObject("data")
                    ?: error("Pairing failed: server returned an invalid success response (HTTP ${res.code})")
                val devId = data.getString("device_id")
                val token = data.getString("device_token")
                prefs.apiBaseUrl = normalizeApiBase(data.optString("api_base", resolvedBase))
                prefs.apiRoutePrefix = normalizeRoutePrefix(
                    prefs.apiBaseUrl,
                    data.optString("api_prefix", resolvedPrefix),
                )
                prefs.deviceId = devId
                prefs.deviceToken = token
                prefs.deviceName = deviceName
                devId to token
            }
        }
    }

    fun openWebSocket(listener: WebSocketListener): WebSocket? {
        val token = prefs.deviceToken ?: return null
        val wsUrl = prefs.apiBaseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + bridgePath("/ws")
        val req = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $token")
            .build()
        return httpClient.newWebSocket(req, listener)
    }

    suspend fun sendHeartbeat(
        batteryLevel: Int,
        isCharging: Boolean,
        networkType: String,
        simSlots: List<SimSlotInfo>
    ): Boolean = withContext(Dispatchers.IO) {
        val simsJson = JSONArray()
        simSlots.forEach { s ->
            simsJson.put(
                JSONObject()
                    .put("slot", s.slot)
                    .put("subId", s.subId)
                    .put("carrier", s.carrier)
                    .put("number", s.number)
            )
        }
        val body = JSONObject()
            .put("battery_level", batteryLevel)
            .put("is_charging", isCharging)
            .put("network_type", networkType)
            .put("app_version", BuildConfig.VERSION_NAME)
            .put("sim_slots", simsJson)
        postAuthed(bridgePath("/heartbeat"), body)
    }

    suspend fun postInboundSms(
        from: String,
        bodyText: String,
        simSlot: Int?,
        androidSmsId: String,
        contactName: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("from", from)
            .put("body", bodyText)
            .put("android_sms_id", androidSmsId)
        if (simSlot != null) body.put("sim_slot", simSlot)
        if (!contactName.isNullOrBlank()) body.put("contact_name", contactName)
        postAuthed(bridgePath("/sms/inbound"), body)
    }

    suspend fun postSmsStatus(smsId: String, status: String, errorMessage: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("sms_id", smsId)
                .put("status", status)
            if (!errorMessage.isNullOrBlank()) body.put("error_message", errorMessage)
            postAuthed(bridgePath("/sms/status"), body)
        }

    suspend fun fetchPendingCommands(): List<PendingCommand> = withContext(Dispatchers.IO) {
        val token = prefs.deviceToken ?: return@withContext emptyList()
        val req = Request.Builder()
            .url("${prefs.apiBaseUrl}${bridgePath("/commands/pending")}")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val json = JSONObject(res.body?.string() ?: "{}")
                val arr = json.optJSONArray("data") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        add(
                            PendingCommand(
                                id = item.getString("id"),
                                commandType = item.getString("command_type"),
                                payload = item.optJSONObject("payload") ?: JSONObject()
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun ackCommand(commandId: String, ok: Boolean, error: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("ok", ok)
            if (!error.isNullOrBlank()) body.put("error", error)
            postAuthed(bridgePath("/commands/$commandId/ack"), body)
        }

    suspend fun uploadCallLogs(calls: JSONArray): Boolean = withContext(Dispatchers.IO) {
        val body = JSONObject().put("calls", calls)
        postAuthed(bridgePath("/calls/sync"), body)
    }

    suspend fun uploadSmsHistory(messages: JSONArray): Boolean = withContext(Dispatchers.IO) {
        val body = JSONObject().put("messages", messages)
        postAuthed(bridgePath("/sms/sync"), body)
    }

    suspend fun uploadPhoneContacts(contacts: JSONArray): Boolean = withContext(Dispatchers.IO) {
        val body = JSONObject().put("contacts", contacts)
        postAuthed(bridgePath("/contacts/upload"), body)
    }

    suspend fun fetchContactsForSync(): List<SyncContactItem> = withContext(Dispatchers.IO) {
        val token = prefs.deviceToken ?: return@withContext emptyList()
        val req = Request.Builder()
            .url("${prefs.apiBaseUrl}${bridgePath("/contacts/sync")}")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val json = JSONObject(res.body?.string() ?: "{}")
                val arr = json.optJSONObject("data")?.optJSONArray("contacts") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val phonesArr = item.optJSONArray("phones") ?: JSONArray()
                        val phones = buildList {
                            for (p in 0 until phonesArr.length()) add(phonesArr.getString(p))
                        }
                        add(
                            SyncContactItem(
                                externalId = item.getString("external_id"),
                                displayName = item.getString("display_name"),
                                company = item.optString("company", ""),
                                jobTitle = item.optString("job_title").takeIf { it.isNotBlank() && !item.isNull("job_title") },
                                email = item.optString("email").takeIf { it.isNotBlank() && !item.isNull("email") },
                                phones = phones
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun postAuthed(path: String, body: JSONObject): Boolean {
        val token = prefs.deviceToken ?: return false
        val req = Request.Builder()
            .url("${prefs.apiBaseUrl}$path")
            .header("Authorization", "Bearer $token")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }
}
