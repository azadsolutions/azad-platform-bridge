package co.azad.bridge.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger

data class InfraAlertItem(
    val id: String,
    val title: String,
    val body: String,
    val priority: Int,
    val source: String,
    val clickUrl: String?,
    val time: String
)

/**
 * Posts native Android notifications for AzAd Infra (infra.azad.co) alerts
 * routed over the AzAd Platform Bridge WebSocket, replacing ntfy.
 * Alerts are persisted in SharedPreferences so they survive disconnects and app restarts.
 */
object InfraNotificationHelper {
    private const val CHANNEL_CRITICAL = "azad_infra_critical"
    private const val CHANNEL_DEFAULT = "azad_infra_default"
    private const val CHANNEL_LOW = "azad_infra_low"
    private const val PREFS_NAME = "azad_infra_alerts_store"
    private const val KEY_ALERTS_JSON = "alerts_v1"
    private const val MAX_STORED_ALERTS = 100

    private val notifCounter = AtomicInteger(2000)

    @Volatile
    private var loaded = false

    private val _alerts = MutableStateFlow<List<InfraAlertItem>>(emptyList())
    val alerts: StateFlow<List<InfraAlertItem>> = _alerts

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val saved = readPersisted(context.applicationContext)
            if (saved.isNotEmpty() && _alerts.value.isEmpty()) {
                _alerts.value = saved
            }
            loaded = true
        }
    }

    private fun readPersisted(context: Context): List<InfraAlertItem> = runCatching {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_ALERTS_JSON, null) ?: return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    InfraAlertItem(
                        id = o.optString("id", "alert-$i"),
                        title = o.optString("title", "AzAd Infra Alert"),
                        body = o.optString("body", ""),
                        priority = o.optInt("priority", 3).coerceIn(1, 5),
                        source = o.optString("source", "infra"),
                        clickUrl = o.optString("clickUrl", "").takeIf { it.isNotBlank() },
                        time = o.optString("time", "")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun persist(context: Context, list: List<InfraAlertItem>) {
        runCatching {
            val arr = JSONArray()
            list.take(MAX_STORED_ALERTS).forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("body", item.body)
                        .put("priority", item.priority)
                        .put("source", item.source)
                        .put("clickUrl", item.clickUrl ?: "")
                        .put("time", item.time)
                )
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ALERTS_JSON, arr.toString())
                .apply()
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val critical = NotificationChannel(
            CHANNEL_CRITICAL,
            "AzAd Infra — Critical Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Urgent outages, budget thresholds, and down monitors from infra.azad.co"
            enableVibration(true)
            enableLights(true)
        }

        val normal = NotificationChannel(
            CHANNEL_DEFAULT,
            "AzAd Infra — Alerts & Warnings",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Standard operational alerts and notifications from infra.azad.co"
            enableVibration(true)
        }

        val low = NotificationChannel(
            CHANNEL_LOW,
            "AzAd Infra — Info",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Low-priority informational notices from infra.azad.co"
        }

        nm.createNotificationChannel(critical)
        nm.createNotificationChannel(normal)
        nm.createNotificationChannel(low)
    }

    fun show(
        context: Context,
        id: String,
        title: String,
        body: String,
        priority: Int,
        source: String,
        clickUrl: String?
    ): Result<Unit> = runCatching {
        init(context)
        ensureChannels(context)

        val item = InfraAlertItem(
            id = id.ifBlank { "alert-${System.currentTimeMillis()}" },
            title = title.ifBlank { "AzAd Infra Alert" },
            body = body.ifBlank { title },
            priority = priority.coerceIn(1, 5),
            source = source.ifBlank { "infra" },
            clickUrl = clickUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
            time = LocalTime.now().toString().take(8)
        )
        val updated = (listOf(item) + _alerts.value.filterNot { it.id == item.id }).take(MAX_STORED_ALERTS)
        _alerts.value = updated
        persist(context, updated)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return@runCatching
        }

        val channelId = when {
            item.priority >= 4 -> CHANNEL_CRITICAL
            item.priority == 3 -> CHANNEL_DEFAULT
            else -> CHANNEL_LOW
        }
        val compatPriority = when {
            item.priority >= 4 -> NotificationCompat.PRIORITY_HIGH
            item.priority == 3 -> NotificationCompat.PRIORITY_DEFAULT
            else -> NotificationCompat.PRIORITY_LOW
        }

        val tapIntent = if (item.clickUrl != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(item.clickUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(context, co.azad.bridge.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }

        val notifId = notifCounter.incrementAndGet()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(item.title)
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setSubText("AzAd Infra · ${item.source}")
            .setPriority(compatPriority)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.notify(notifId, notification)
    }

    fun clearAll(context: Context? = null) {
        _alerts.value = emptyList()
        if (context != null) {
            persist(context, emptyList())
        }
    }
}
