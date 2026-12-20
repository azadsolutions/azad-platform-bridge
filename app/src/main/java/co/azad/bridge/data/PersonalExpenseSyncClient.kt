package co.azad.bridge.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class PersonalExpenseEntry(
    val clientUuid: String,
    val scope: String = "personal", // personal | home_wfh | office
    val entryType: String = "expense", // expense | income
    val category: String = "Daily Expense",
    val amountMinor: Long,
    val currencyCode: String = "PKR",
    val wfhAllocationPct: Int = 0,
    val expenseDate: String,
    val description: String = "",
    val shareWith: List<String> = emptyList(),
)

/**
 * Syncs personal/home/office daily expense entries and user-to-user shares
 * with Busivio SaaS API (`/api/v1/t/{tenantSlug}/android-bridge/personal-expenses/sync`).
 */
class PersonalExpenseSyncClient(
    private val httpClient: OkHttpClient,
    private val prefs: DevicePrefs,
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun syncExpenses(
        tenantSlug: String,
        userId: String,
        userName: String,
        entries: List<PersonalExpenseEntry>,
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val base = prefs.apiBaseUrl.trimEnd('/')
            val arr = JSONArray()
            for (e in entries) {
                arr.put(
                    JSONObject().apply {
                        put("client_uuid", e.clientUuid)
                        put("scope", e.scope)
                        put("entry_type", e.entryType)
                        put("category", e.category)
                        put("amount_minor", e.amountMinor)
                        put("currency_code", e.currencyCode)
                        put("wfh_allocation_pct", e.wfhAllocationPct)
                        put("expense_date", e.expenseDate)
                        put("description", e.description)
                        put("share_with", JSONArray(e.shareWith))
                    },
                )
            }
            val payload = JSONObject().apply {
                put("device_id", prefs.deviceId)
                put("user_id", userId)
                put("user_name", userName)
                put("entries", arr)
            }
            val req = Request.Builder()
                .url("$base/api/v1/t/$tenantSlug/android-bridge/personal-expenses/sync")
                .addHeader("X-Device-Token", prefs.deviceToken ?: "")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Personal expense sync failed (${resp.code}): $raw")
                }
                JSONObject(raw)
            }
        }
    }
}
