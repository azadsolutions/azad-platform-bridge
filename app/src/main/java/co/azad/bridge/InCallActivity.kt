package co.azad.bridge

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.azad.bridge.service.BridgeInCallService
import kotlinx.coroutines.delay
import java.time.Instant

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContent {
            MaterialTheme {
                InCallScreen(onFinished = { finish() })
            }
        }
    }
}

@Composable
private fun InCallScreen(onFinished: () -> Unit) {
    val call by BridgeInCallService.liveCall.collectAsState()
    var showKeypad by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(call) {
        if (call == null) {
            delay(350)
            if (BridgeInCallService.liveCall.value == null) onFinished()
        }
    }

    LaunchedEffect(call?.startedAtIso, call?.state) {
        val startIso = call?.startedAtIso
        if (startIso != null && call?.state == "ACTIVE") {
            val startMs = runCatching { Instant.parse(startIso).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                delay(1000)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val current = call ?: return
    val timerText = if (current.state == "ACTIVE") {
        "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60)
    } else {
        when (current.state) {
            "RINGING" -> "Incoming Call…"
            "DIALING" -> "Dialing…"
            "HOLDING" -> "On Hold"
            else -> current.state
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B))))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top caller info
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 28.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (current.audioRoute == "BLUETOOTH") Color(0xFF2563EB).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f)
                ) {
                    Text(
                        when (current.audioRoute) {
                            "BLUETOOTH" -> "Desktop / Bluetooth Audio${current.bluetoothDeviceName?.let { " · $it" } ?: ""}"
                            "SPEAKER" -> "Phone Speakerphone"
                            else -> "AzAd Bridge · Phone Handset"
                        },
                        color = if (current.audioRoute == "BLUETOOTH") Color(0xFF93C5FD) else Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2F76CF)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        (current.contactName ?: current.phone).take(2).uppercase(),
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    current.contactName ?: current.phone,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (current.contactName != null) {
                    Text(current.phone, color = Color(0xFF94A3B8), fontSize = 14.sp)
                }
                Text(
                    timerText,
                    color = if (current.state == "HOLDING") Color(0xFFFBBF24) else Color(0xFF4ADE80),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Optional DTMF Keypad
            if (showKeypad) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("*", "0", "#")
                    ).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { digit ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier.size(56.dp),
                                    onClick = { BridgeInCallService.handleRemoteControl("dtmf", digit) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(digit, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Call Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.padding(bottom = 18.dp)
            ) {
                if (current.state == "RINGING") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallRoundBtn(Icons.Rounded.CallEnd, "Decline", Color(0xFFDC2626)) {
                            BridgeInCallService.handleRemoteControl("reject")
                        }
                        CallRoundBtn(Icons.Rounded.Call, "Answer", Color(0xFF16A34A)) {
                            BridgeInCallService.handleRemoteControl("answer")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallToggleBtn(
                            icon = if (current.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (current.muted) "Unmute" else "Mute",
                            active = current.muted
                        ) {
                            BridgeInCallService.handleRemoteControl(if (current.muted) "unmute" else "mute")
                        }
                        CallToggleBtn(
                            icon = Icons.Rounded.Dialpad,
                            label = "Keypad",
                            active = showKeypad
                        ) {
                            showKeypad = !showKeypad
                        }
                        CallToggleBtn(
                            icon = if (current.held) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (current.held) "Resume" else "Hold",
                            active = current.held
                        ) {
                            BridgeInCallService.handleRemoteControl(if (current.held) "unhold" else "hold")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallToggleBtn(
                            icon = Icons.Rounded.VolumeUp,
                            label = "Speaker",
                            active = current.audioRoute == "SPEAKER"
                        ) {
                            BridgeInCallService.handleRemoteControl(
                                "audio_route",
                                if (current.audioRoute == "SPEAKER") "EARPIECE" else "SPEAKER"
                            )
                        }
                        CallToggleBtn(
                            icon = if (current.audioRoute == "BLUETOOTH") Icons.Rounded.BluetoothAudio else Icons.Rounded.PhoneInTalk,
                            label = if (current.audioRoute == "BLUETOOTH") "PC Audio" else "Handset",
                            active = current.audioRoute == "BLUETOOTH"
                        ) {
                            val next = if (current.audioRoute == "BLUETOOTH") "EARPIECE" else "BLUETOOTH"
                            BridgeInCallService.handleRemoteControl("audio_route", next)
                        }
                    }
                    CallRoundBtn(Icons.Rounded.CallEnd, "End Call", Color(0xFFDC2626)) {
                        BridgeInCallService.handleRemoteControl("hangup")
                    }
                }
            }
        }
    }
}

@Composable
private fun CallToggleBtn(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.14f))
        ) {
            Icon(icon, contentDescription = label, tint = if (active) Color(0xFF0F172A) else Color.White, modifier = Modifier.size(24.dp))
        }
        Text(label, color = Color(0xFFCBD5E1), fontSize = 11.sp)
    }
}

@Composable
private fun CallRoundBtn(icon: ImageVector, label: String, bg: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(bg)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
    }
}
