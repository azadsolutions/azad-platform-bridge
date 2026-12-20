package co.azad.bridge.service

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import co.azad.bridge.InCallActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.Instant

data class LiveCallUiState(
    val state: String, // DIALING, RINGING, ACTIVE, HOLDING, DISCONNECTED
    val direction: String, // inbound, outbound
    val phone: String,
    val contactName: String?,
    val muted: Boolean,
    val held: Boolean,
    val audioRoute: String, // BLUETOOTH, EARPIECE, SPEAKER, WIRED_HEADSET
    val bluetoothAvailable: Boolean,
    val bluetoothDeviceName: String?,
    val startedAtIso: String?
)

class BridgeInCallService : InCallService() {

    private var activeCall: Call? = null
    private var activeCallStartedAt: String? = null
    private var autoRoutedBluetooth = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            if (state == Call.STATE_ACTIVE && activeCallStartedAt == null) {
                activeCallStartedAt = Instant.now().toString()
            }
            if ((state == Call.STATE_DIALING || state == Call.STATE_ACTIVE) && preferBluetoothForNextCall && !autoRoutedBluetooth) {
                tryRouteToBluetoothIfAvailable()
            }
            publishCurrentState(call)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            super.onDetailsChanged(call, details)
            publishCurrentState(call)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall?.unregisterCallback(callCallback)
        activeCall = call
        activeCallStartedAt = if (callStateCompat(call) == Call.STATE_ACTIVE) Instant.now().toString() else null
        autoRoutedBluetooth = false
        call.registerCallback(callCallback)

        if (preferBluetoothForNextCall) {
            tryRouteToBluetoothIfAvailable()
        }

        publishCurrentState(call)

        // Launch clean in-call screen on the phone
        runCatching {
            val intent = Intent(this, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        if (activeCall === call) {
            publishDisconnected(call)
            activeCall = null
            activeCallStartedAt = null
            preferBluetoothForNextCall = false
            autoRoutedBluetooth = false
        }
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        activeCall?.let { publishCurrentState(it) }
    }

    private fun tryRouteToBluetoothIfAvailable() {
        val audio = callAudioState ?: return
        val hasBt = (audio.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH) != 0
        if (hasBt) {
            @Suppress("DEPRECATION")
            setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
            autoRoutedBluetooth = true
        }
    }

    private fun callStateCompat(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }
    }

    private fun mapState(state: Int): String = when (state) {
        Call.STATE_RINGING -> "RINGING"
        Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> "DIALING"
        Call.STATE_ACTIVE -> "ACTIVE"
        Call.STATE_HOLDING -> "HOLDING"
        Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> "DISCONNECTED"
        else -> "DIALING"
    }

    private fun mapAudioRoute(route: Int): String = when (route) {
        CallAudioState.ROUTE_BLUETOOTH -> "BLUETOOTH"
        CallAudioState.ROUTE_SPEAKER -> "SPEAKER"
        CallAudioState.ROUTE_WIRED_HEADSET -> "WIRED_HEADSET"
        else -> "EARPIECE"
    }

    private fun publishCurrentState(call: Call) {
        val phone = call.details?.handle?.schemeSpecificPart?.trim().orEmpty().ifBlank { "Unknown" }
        val contactName = PhoneLookupHelper.resolveContactName(this, phone)
            ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
        val stateCode = callStateCompat(call)
        val stateName = mapState(stateCode)
        val direction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            call.details?.callDirection == Call.Details.DIRECTION_INCOMING
        ) "inbound" else if (stateCode == Call.STATE_RINGING) "inbound" else "outbound"

        val audio = callAudioState
        val muted = audio?.isMuted == true
        val route = mapAudioRoute(audio?.route ?: CallAudioState.ROUTE_EARPIECE)
        val btAvailable = ((audio?.supportedRouteMask ?: 0) and CallAudioState.ROUTE_BLUETOOTH) != 0
        val btDeviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { audio?.activeBluetoothDevice?.name ?: audio?.supportedBluetoothDevices?.firstOrNull()?.name }.getOrNull()
        } else null

        val ui = LiveCallUiState(
            state = stateName,
            direction = direction,
            phone = phone,
            contactName = contactName,
            muted = muted,
            held = stateCode == Call.STATE_HOLDING,
            audioRoute = route,
            bluetoothAvailable = btAvailable,
            bluetoothDeviceName = btDeviceName,
            startedAtIso = activeCallStartedAt
        )
        _liveCall.value = ui
        pushToBridge(ui)
    }

    private fun publishDisconnected(call: Call) {
        val phone = call.details?.handle?.schemeSpecificPart?.trim().orEmpty().ifBlank { "Unknown" }
        val prev = _liveCall.value
        val disconnected = LiveCallUiState(
            state = "DISCONNECTED",
            direction = prev?.direction ?: "outbound",
            phone = phone,
            contactName = prev?.contactName,
            muted = false,
            held = false,
            audioRoute = "EARPIECE",
            bluetoothAvailable = false,
            bluetoothDeviceName = null,
            startedAtIso = prev?.startedAtIso
        )
        _liveCall.value = null
        pushToBridge(disconnected)
    }

    private fun pushToBridge(ui: LiveCallUiState) {
        val json = JSONObject()
            .put("state", ui.state)
            .put("direction", ui.direction)
            .put("phone", ui.phone)
            .put("contact_name", ui.contactName)
            .put("muted", ui.muted)
            .put("held", ui.held)
            .put("audio_route", ui.audioRoute)
            .put("bluetooth_available", ui.bluetoothAvailable)
            .put("bluetooth_device_name", ui.bluetoothDeviceName)
            .put("started_at", ui.startedAtIso)
            .put("updated_at", Instant.now().toString())
        BridgeConnectionService.sendLiveCallState(json)
    }

    fun executeAction(action: String, value: String? = null): Boolean {
        val call = activeCall ?: return false
        when (action.lowercase()) {
            "answer" -> {
                if (value.equals("BLUETOOTH", ignoreCase = true)) {
                    preferBluetoothForNextCall = true
                }
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
                if (value.equals("BLUETOOTH", ignoreCase = true)) {
                    tryRouteToBluetoothIfAvailable()
                }
            }
            "reject" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    call.reject(Call.REJECT_REASON_DECLINED)
                } else {
                    @Suppress("DEPRECATION")
                    call.reject(false, null)
                }
            }
            "hangup" -> call.disconnect()
            "mute" -> {
                setMuted(true)
                publishCurrentState(call)
            }
            "unmute" -> {
                setMuted(false)
                publishCurrentState(call)
            }
            "hold" -> call.hold()
            "unhold" -> call.unhold()
            "dtmf" -> {
                val ch = value?.firstOrNull() ?: return false
                call.playDtmfTone(ch)
                call.stopDtmfTone()
            }
            "audio_route" -> {
                val target = when (value?.uppercase()) {
                    "BLUETOOTH" -> CallAudioState.ROUTE_BLUETOOTH
                    "SPEAKER" -> CallAudioState.ROUTE_SPEAKER
                    "WIRED_HEADSET" -> CallAudioState.ROUTE_WIRED_HEADSET
                    else -> CallAudioState.ROUTE_EARPIECE
                }
                @Suppress("DEPRECATION")
                setAudioRoute(target)
                publishCurrentState(call)
            }
            else -> return false
        }
        return true
    }

    companion object {
        @Volatile
        private var instance: BridgeInCallService? = null

        @Volatile
        var preferBluetoothForNextCall: Boolean = false

        private val _liveCall = MutableStateFlow<LiveCallUiState?>(null)
        val liveCall: StateFlow<LiveCallUiState?> = _liveCall

        fun handleRemoteControl(action: String, value: String? = null): Result<Unit> {
            val svc = instance ?: return Result.failure(IllegalStateException("No active InCallService"))
            val ok = svc.executeAction(action, value)
            return if (ok) Result.success(Unit) else Result.failure(IllegalStateException("No active call or unsupported action"))
        }
    }
}
