package co.azad.bridge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.CallLog
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import co.azad.bridge.MainActivity
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import co.azad.bridge.data.PendingCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

class BridgeConnectionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: DevicePrefs
    private lateinit var api: ApiClient
    private lateinit var smsSender: SmsSender
    private lateinit var smsHistorySyncer: SmsHistorySyncer
    private lateinit var callLogSyncer: CallLogSyncer
    private lateinit var contactsSyncer: ContactsSyncer
    private lateinit var systemCallControl: SystemCallControlHelper

    private var webSocket: WebSocket? = null
    private var reconnectAttempt = 0
    private var reconnectJob: Job? = null
    private val wsGeneration = AtomicLong(0L)
    private var lastFullSyncMs = 0L
    private var callObserver: ContentObserver? = null
    private var smsObserver: ContentObserver? = null
    private var smsObserverJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var initialized = false

    override fun onCreate() {
        super.onCreate()
        activeService = this
        // Call startForeground immediately on main thread to prevent ANR on slow devices
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Connecting to AzAd Platform…"))

        serviceScope.launch {
            InfraNotificationHelper.init(this@BridgeConnectionService)
            prefs = DevicePrefs(this@BridgeConnectionService)
            api = ApiClient(prefs)
            smsSender = SmsSender(this@BridgeConnectionService, api, serviceScope)
            smsHistorySyncer = SmsHistorySyncer(this@BridgeConnectionService, prefs, api)
            callLogSyncer = CallLogSyncer(this@BridgeConnectionService, prefs, api)
            contactsSyncer = ContactsSyncer(this@BridgeConnectionService, prefs, api)
            systemCallControl = SystemCallControlHelper(this@BridgeConnectionService)
            initialized = true

            if (!prefs.isPaired) {
                stopSelf()
                return@launch
            }

            registerCallLogObserver()
            registerSmsObserver()
            registerNetworkCallback()
            systemCallControl.register()
            startHeartbeatLoop()
            connectWebSocket()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (initialized) {
            if (!prefs.isPaired) {
                stopSelf()
                return START_NOT_STICKY
            }
            if (_connectionState.value != "Online") {
                serviceScope.launch {
                    reconnectAttempt = 0
                    api.resetConnections()
                    connectWebSocket()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (activeService === this) activeService = null
        if (::systemCallControl.isInitialized) systemCallControl.unregister()
        callObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        smsObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        smsObserverJob?.cancel()
        networkCallback?.let { cb ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
        }
        reconnectJob?.cancel()
        wsGeneration.incrementAndGet()
        webSocket?.close(1000, "Service stopped")
        serviceScope.cancel()
        _connectionState.value = "Disconnected"
        super.onDestroy()
    }

    private fun hasActiveInternet(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // Immediately recover when switching Wi-Fi <-> 4G/Mobile Data!
                serviceScope.launch {
                    delay(800) // allow cellular route & DNS to settle
                    if (!initialized || !prefs.isPaired) return@launch
                    appendLog("Network changed — reconnecting")
                    api.resetConnections()
                    reconnectAttempt = 0
                    connectWebSocket()
                }
            }

            override fun onLost(network: Network) {
                serviceScope.launch {
                    delay(1500)
                    if (!hasActiveInternet()) {
                        reconnectJob?.cancel()
                        _connectionState.value = "Offline"
                        updateNotification("Waiting for network…")
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun connectWebSocket() {
        if (!initialized || !prefs.isPaired) return
        if (!hasActiveInternet()) {
            _connectionState.value = "Offline"
            updateNotification("Waiting for network…")
            return
        }
        reconnectJob?.cancel()
        val gen = wsGeneration.incrementAndGet()
        _connectionState.value = "Connecting…"
        updateNotification("Connecting to AzAd Platform…")

        webSocket?.cancel()
        webSocket = api.openWebSocket(object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (wsGeneration.get() != gen) {
                    ws.close(1000, "Superseded")
                    return
                }
                reconnectAttempt = 0
                _connectionState.value = "Online"
                appendLog("Connected to AzAd Platform")
                updateNotification("Connected · Ready for SMS & Calls")

                // Always pull pending commands immediately; throttle heavy full syncs to once per 12h
                // so slow mobile data & Cloudflare Workers stay fast and low-cost!
                serviceScope.launch {
                    val pending = api.fetchPendingCommands()
                    pending.forEach { handleCommand(it) }
                    val now = System.currentTimeMillis()
                    if (now - lastFullSyncMs > 12L * 60 * 60 * 1000L) {
                        lastFullSyncMs = now
                        val purged = contactsSyncer.purgeAzAdLocalContacts()
                        if (purged > 0) appendLog("Restored mobile contacts (removed $purged AzAd local entries)")
                        val dirCount = contactsSyncer.uploadPhoneContactsDirectory()
                        if (dirCount > 0) appendLog("Synced $dirCount phone contacts")
                        val smsCount = smsHistorySyncer.syncAllSms(500)
                        if (smsCount > 0) appendLog("Synced $smsCount SMS messages")
                    } else {
                        // Fast lightweight delta sync so any SMS received while offline appears immediately
                        val deltaSms = smsHistorySyncer.syncAllSms(25)
                        if (deltaSms > 0) appendLog("Synced $deltaSms recent SMS")
                    }
                    callLogSyncer.syncRecentCalls()
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (wsGeneration.get() != gen) return
                runCatching {
                    val json = JSONObject(text)
                    if (json.optString("type") == "command") {
                        val cmdObj = json.getJSONObject("command")
                        val cmd = PendingCommand(
                            id = cmdObj.getString("id"),
                            commandType = cmdObj.getString("command_type"),
                            payload = cmdObj.optJSONObject("payload") ?: JSONObject()
                        )
                        serviceScope.launch { handleCommand(cmd) }
                    }
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (wsGeneration.get() != gen) return
                scheduleReconnect("Closed ($code)")
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (wsGeneration.get() != gen) return
                val detail = response?.let { "HTTP ${it.code}" } ?: (t.message ?: "Connection lost")
                scheduleReconnect(detail)
            }
        })
    }

    private fun scheduleReconnect(reason: String) {
        if (!hasActiveInternet()) {
            _connectionState.value = "Offline"
            updateNotification("Waiting for network…")
            return
        }
        _connectionState.value = "Reconnecting…"
        appendLog("Disconnected: $reason")
        updateNotification("Reconnecting to AzAd Platform…")

        val delayMs = minOf(60_000L, 3_000L * (1L shl minOf(reconnectAttempt, 4)))
        reconnectAttempt += 1
        reconnectJob?.cancel()
        reconnectJob = serviceScope.launch {
            delay(delayMs)
            api.resetConnections()
            connectWebSocket()
        }
    }

    private suspend fun handleCommand(cmd: PendingCommand) {
        appendLog("Command: ${cmd.commandType}")
        val result: Result<Unit> = when (cmd.commandType) {
            "send_sms" -> {
                val smsId = cmd.payload.getString("sms_id")
                val to = cmd.payload.getString("to")
                val body = cmd.payload.getString("body")
                val simSlot = if (cmd.payload.has("sim_slot") && !cmd.payload.isNull("sim_slot")) {
                    cmd.payload.getInt("sim_slot")
                } else null
                smsSender.sendSms(smsId, to, body, simSlot)
            }
            "dial_call" -> {
                val to = cmd.payload.getString("to")
                val simSlot = if (cmd.payload.has("sim_slot") && !cmd.payload.isNull("sim_slot")) {
                    cmd.payload.getInt("sim_slot")
                } else null
                val preferBt = cmd.payload.optBoolean("prefer_bluetooth", true)
                BridgeInCallService.preferBluetoothForNextCall = preferBt
                systemCallControl.noteOutboundDial(to, preferBt)
                DialerHelper.dial(this, prefs, to, simSlot)
            }
            "call_control" -> {
                val action = cmd.payload.optString("action", "")
                val value = if (cmd.payload.has("value") && !cmd.payload.isNull("value")) {
                    cmd.payload.optString("value")
                } else null
                val inCallRes = BridgeInCallService.handleRemoteControl(action, value)
                if (inCallRes.isSuccess) inCallRes else systemCallControl.executeControl(action, value)
            }
            "sync_contacts" -> {
                runCatching {
                    val count = contactsSyncer.syncAll()
                    appendLog("Synced $count new AzAd contacts")
                }
            }
            "push_notification" -> {
                val alertId = cmd.payload.optString("alert_id", "")
                val title = cmd.payload.optString("title", "AzAd Infra Alert")
                val body = cmd.payload.optString("body", title)
                val priority = cmd.payload.optInt("priority", 3)
                val source = cmd.payload.optString("source", "infra")
                val clickUrl = cmd.payload.optString("click_url", "https://infra.azad.co").takeIf { it.isNotBlank() }
                appendLog("Infra alert (P$priority): $title")
                InfraNotificationHelper.show(this, alertId, title, body, priority, source, clickUrl)
            }
            "ping" -> Result.success(Unit)
            else -> Result.failure(IllegalArgumentException("Unknown command ${cmd.commandType}"))
        }

        val ok = result.isSuccess
        val err = result.exceptionOrNull()?.message
        if (!ok) appendLog("Command failed: $err")

        // Ack over WebSocket and HTTPS (skip D1 HTTP ack for ephemeral rt_* real-time commands)
        if (!cmd.id.startsWith("rt_")) {
            webSocket?.send(
                JSONObject()
                    .put("type", "ack")
                    .put("command_id", cmd.id)
                    .put("ok", ok)
                    .put("error", err)
                    .toString()
            )
            api.ackCommand(cmd.id, ok, err)
        }
    }

    private fun startHeartbeatLoop() {
        serviceScope.launch {
            while (true) {
                if (prefs.isPaired) {
                    val (battery, charging) = SimHelper.getBatteryInfo(this@BridgeConnectionService)
                    val network = SimHelper.getNetworkType(this@BridgeConnectionService)
                    val sims = SimHelper.getSimSlots(this@BridgeConnectionService)
                    api.sendHeartbeat(battery, charging, network, sims)
                    webSocket?.send(JSONObject().put("type", "ping").toString())
                }
                delay(5 * 60 * 1000L) // every 5 minutes
            }
        }
    }

    private fun registerSmsObserver() {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                smsObserverJob?.cancel()
                smsObserverJob = serviceScope.launch {
                    delay(1_500)
                    val synced = smsHistorySyncer.syncAllSms(15)
                    if (synced > 0) appendLog("Live-synced $synced recent SMS")
                }
            }
        }
        runCatching {
            contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
            smsObserver = observer
        }
    }

    private fun registerCallLogObserver() {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                serviceScope.launch {
                    delay(2_000)
                    val synced = callLogSyncer.syncRecentCalls()
                    if (synced > 0) appendLog("Synced $synced call log(s)")
                }
            }
        }
        runCatching {
            contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
            callObserver = observer
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            // Remove legacy higher-importance channel so Android applies the compact minimized bar immediately
            runCatching { nm.deleteNotificationChannel("azad_bridge_channel") }
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AzAd Bridge Status",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Compact persistent connection status for AzAd Platform Bridge"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val compactTitle = when {
            text.contains("Connected", ignoreCase = true) || text.contains("Online", ignoreCase = true) ->
                "Online · SMS, Calls & Infra Alerts"
            text.contains("Reconnect", ignoreCase = true) ->
                "Reconnecting…"
            text.contains("Connecting", ignoreCase = true) ->
                "Connecting…"
            else -> text
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(compactTitle)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setColor(0xFF2F76CF.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "azad_bridge_status_min"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "co.azad.bridge.ACTION_STOP"

        private val _connectionState = MutableStateFlow("Disconnected")
        val connectionState: StateFlow<String> = _connectionState

        private val _activityLogs = MutableStateFlow<List<String>>(emptyList())
        val activityLogs: StateFlow<List<String>> = _activityLogs

        @Volatile
        private var activeService: BridgeConnectionService? = null

        fun sendLiveCallState(callJson: JSONObject) {
            val frame = JSONObject()
                .put("type", "call_state")
                .put("call", callJson)
                .toString()
            runCatching { activeService?.webSocket?.send(frame) }
        }

        fun appendLog(msg: String) {
            val entry = "${java.time.LocalTime.now().toString().take(8)}  $msg"
            _activityLogs.value = (listOf(entry) + _activityLogs.value).take(40)
        }

        fun start(context: Context) {
            val intent = Intent(context, BridgeConnectionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BridgeConnectionService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
