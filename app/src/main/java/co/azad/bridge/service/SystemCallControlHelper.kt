package co.azad.bridge.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.time.Instant

/**
 * Tracks live call state and provides Mute, Speaker, Bluetooth HFP Audio Handoff,
 * Answer, and Hangup controls WITHOUT requiring AzAd Bridge to replace the phone's
 * default Phone/Dialer app.
 */
class SystemCallControlHelper(private val context: Context) {

    @Volatile
    private var lastDialedPhone: String? = null

    @Volatile
    private var lastDialedName: String? = null

    @Volatile
    private var currentCallState: String = "DISCONNECTED"

    @Volatile
    private var activeStartedAt: String? = null

    @Volatile
    private var preferBluetooth: Boolean = true

    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null

    fun noteOutboundDial(phone: String, preferBt: Boolean) {
        lastDialedPhone = phone
        lastDialedName = PhoneLookupHelper.resolveContactName(context, phone)
        preferBluetooth = preferBt
        currentCallState = "DIALING"
        activeStartedAt = Instant.now().toString()
        publishState()
    }

    fun register() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleTelephonyState(state, null)
                }
            }
            runCatching {
                tm.registerTelephonyCallback(context.mainExecutor, cb)
                telephonyCallback = cb
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleTelephonyState(state, phoneNumber)
                }
            }
            @Suppress("DEPRECATION")
            runCatching {
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                legacyListener = listener
            }
        }
    }

    fun unregister() {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (telephonyCallback as? TelephonyCallback)?.let {
                runCatching { tm.unregisterTelephonyCallback(it) }
            }
            telephonyCallback = null
        } else {
            @Suppress("DEPRECATION")
            legacyListener?.let {
                runCatching { tm.listen(it, PhoneStateListener.LISTEN_NONE) }
            }
            legacyListener = null
        }
    }

    private fun handleTelephonyState(state: Int, incomingNumber: String?) {
        // If BridgeInCallService is actively handling the call (user chose default dialer), avoid duplicate frames
        if (BridgeInCallService.liveCall.value != null) return

        if (!incomingNumber.isNullOrBlank()) {
            lastDialedPhone = incomingNumber
            lastDialedName = PhoneLookupHelper.resolveContactName(context, incomingNumber)
        }

        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                currentCallState = "RINGING"
                activeStartedAt = null
                publishState()
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                val wasRinging = currentCallState == "RINGING"
                currentCallState = "ACTIVE"
                if (activeStartedAt == null) activeStartedAt = Instant.now().toString()
                if (!wasRinging && preferBluetooth) {
                    setAudioRoute("BLUETOOTH")
                }
                publishState()
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                if (currentCallState != "DISCONNECTED") {
                    currentCallState = "DISCONNECTED"
                    publishState()
                    lastDialedPhone = null
                    lastDialedName = null
                    activeStartedAt = null
                }
            }
        }
    }

    private fun audioManager(): AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private fun findBluetoothCommDevice(am: AudioManager): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            am.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        }.getOrNull()
    }

    private fun currentAudioRoute(am: AudioManager): Triple<String, Boolean, String?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val btDev = findBluetoothCommDevice(am)
            val current = runCatching { am.communicationDevice }.getOrNull()
            val route = when (current?.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLUETOOTH"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "SPEAKER"
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "WIRED_HEADSET"
                else -> "EARPIECE"
            }
            return Triple(route, btDev != null, btDev?.productName?.toString())
        }
        @Suppress("DEPRECATION")
        val route = when {
            am.isBluetoothScoOn -> "BLUETOOTH"
            am.isSpeakerphoneOn -> "SPEAKER"
            else -> "EARPIECE"
        }
        return Triple(route, true, null)
    }

    private fun setAudioRoute(target: String) {
        val am = audioManager() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = runCatching { am.availableCommunicationDevices }.getOrNull().orEmpty()
            val desired = when (target.uppercase()) {
                "BLUETOOTH" -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                "SPEAKER" -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                else -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            }
            runCatching {
                if (desired != null) am.setCommunicationDevice(desired)
                else am.clearCommunicationDevice()
            }
        } else {
            @Suppress("DEPRECATION")
            when (target.uppercase()) {
                "BLUETOOTH" -> {
                    am.isSpeakerphoneOn = false
                    am.startBluetoothSco()
                    am.isBluetoothScoOn = true
                }
                "SPEAKER" -> {
                    am.stopBluetoothSco()
                    am.isBluetoothScoOn = false
                    am.isSpeakerphoneOn = true
                }
                else -> {
                    am.stopBluetoothSco()
                    am.isBluetoothScoOn = false
                    am.isSpeakerphoneOn = false
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun executeControl(action: String, value: String?): Result<Unit> = runCatching {
        val am = audioManager()
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val hasAnswerPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED

        when (action.lowercase()) {
            "mute" -> am?.isMicrophoneMute = true
            "unmute" -> am?.isMicrophoneMute = false
            "audio_route" -> setAudioRoute(value ?: "EARPIECE")
            "answer" -> {
                if (hasAnswerPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    telecom?.acceptRingingCall()
                }
                if (value.equals("BLUETOOTH", ignoreCase = true)) {
                    setAudioRoute("BLUETOOTH")
                }
            }
            "hangup", "reject" -> {
                if (hasAnswerPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    @Suppress("DEPRECATION")
                    telecom?.endCall()
                }
                currentCallState = "DISCONNECTED"
            }
        }
        publishState()
    }

    fun publishState() {
        val am = audioManager()
        val (route, btAvail, btName) = if (am != null) currentAudioRoute(am) else Triple("EARPIECE", false, null)
        val json = JSONObject()
            .put("state", currentCallState)
            .put("direction", if (currentCallState == "RINGING") "inbound" else "outbound")
            .put("phone", lastDialedPhone ?: "Active Call")
            .put("contact_name", lastDialedName)
            .put("muted", am?.isMicrophoneMute == true)
            .put("held", false)
            .put("audio_route", route)
            .put("bluetooth_available", btAvail)
            .put("bluetooth_device_name", btName)
            .put("started_at", activeStartedAt)
            .put("updated_at", Instant.now().toString())
        BridgeConnectionService.sendLiveCallState(json)
    }
}
