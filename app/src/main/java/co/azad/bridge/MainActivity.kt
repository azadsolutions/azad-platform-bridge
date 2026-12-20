package co.azad.bridge

import android.Manifest
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PhoneCallback
import androidx.compose.material.icons.automirrored.rounded.PhoneForwarded
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import co.azad.bridge.service.BridgeConnectionService
import co.azad.bridge.service.CallLogSyncer
import co.azad.bridge.service.ContactsSyncer
import co.azad.bridge.service.DevOptionsHelper
import co.azad.bridge.service.DevOptionsWidgetProvider
import co.azad.bridge.service.InfraNotificationHelper
import co.azad.bridge.service.SimHelper
import co.azad.bridge.service.SmsHistorySyncer
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import org.json.JSONObject

private val AzadBlue = Color(0xFF2F76CF)
private val AzadBlueLight = Color(0xFFEAF2FC)
private val AzadIndigo = Color(0xFF4F46E5)
private val DarkSlate = Color(0xFF0F172A)
private val HeroStart = Color(0xFF0F172A)
private val HeroEnd = Color(0xFF1E3A5F)
private val StatusGreen = Color(0xFF16A34A)
private val StatusGreenBg = Color(0xFFDCFCE7)
private val StatusAmber = Color(0xFFD97706)
private val StatusAmberBg = Color(0xFFFEF3C7)
private val StatusRed = Color(0xFFDC2626)
private val StatusRedBg = Color(0xFFFEE2E2)
private val SurfaceBg = Color(0xFFF3F6FB)
private val CardBg = Color(0xFFFFFFFF)
private val MutedText = Color(0xFF64748B)
private val BorderLight = Color(0xFFE2E8F0)

private val AzadTypography = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 17.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 18.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 10.5.sp, lineHeight = 13.sp),
)

private val AzadColorScheme = lightColorScheme(
    primary = AzadBlue,
    onPrimary = Color.White,
    primaryContainer = AzadBlueLight,
    onPrimaryContainer = Color(0xFF123768),
    background = SurfaceBg,
    surface = CardBg,
    surfaceVariant = Color(0xFFEFF3F8),
    onSurface = DarkSlate,
    onSurfaceVariant = MutedText,
)

private enum class BridgeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val accent: Color
) {
    Home("Home", Icons.Rounded.SpaceDashboard, Icons.Outlined.SpaceDashboard, AzadBlue),
    Alerts("Alerts", Icons.Rounded.NotificationsActive, Icons.Outlined.NotificationsActive, StatusAmber),
    Controls("Controls", Icons.Rounded.Tune, Icons.Outlined.Tune, AzadIndigo),
    Health("Health", Icons.Rounded.HealthAndSafety, Icons.Outlined.HealthAndSafety, StatusGreen),
    Activity("Activity", Icons.Rounded.Terminal, Icons.Outlined.Terminal, DarkSlate)
}

private enum class ConfirmAction {
    Reconnect, Pause, Unpair
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        InfraNotificationHelper.init(this)
        DevOptionsHelper.ensureWirelessDebuggingEnabled(this)
        val prefs = DevicePrefs(this)
        if (prefs.isPaired) {
            BridgeConnectionService.start(this)
        }
        setContent {
            MaterialTheme(colorScheme = AzadColorScheme, typography = AzadTypography) {
                BridgeApp(prefs)
            }
        }
    }
}

@Composable
fun BridgeApp(prefs: DevicePrefs) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val api = remember { ApiClient(prefs) }

    var isPaired by remember { mutableStateOf(prefs.isPaired) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var apiBase by remember { mutableStateOf(prefs.apiBaseUrl) }
    var apiRoutePrefix by remember { mutableStateOf(prefs.apiRoutePrefix) }
    var pairingCode by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf(prefs.deviceName) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var syncingAction by remember { mutableStateOf<String?>(null) }
    var pendingConfirm by remember { mutableStateOf<ConfirmAction?>(null) }
    var alertFilter by remember { mutableStateOf("all") }
    var expandedAlertId by remember { mutableStateOf<String?>(null) }

    var smsEnabled by remember { mutableStateOf(prefs.smsSyncEnabled) }
    var callSyncEnabled by remember { mutableStateOf(prefs.callSyncEnabled) }
    var contactsSyncEnabled by remember { mutableStateOf(prefs.contactsSyncEnabled) }
    var autoDial by remember { mutableStateOf(prefs.autoDialDirectly) }
    var devOptionsEnabled by remember { mutableStateOf(DevOptionsHelper.isDevOptionsEnabled(context)) }
    val hasDevTogglePerm = remember(selectedTab) { DevOptionsHelper.hasPermission(context) }
    var canWriteSettings by remember(selectedTab) { mutableStateOf(DevOptionsHelper.canWriteSystemSettings(context)) }
    var timeoutSyncEnabled by remember { mutableStateOf(DevOptionsHelper.isTimeoutSyncEnabled(context)) }
    var normalScreenTimeoutMs by remember { mutableIntStateOf(DevOptionsHelper.getNormalScreenTimeoutMs(context)) }
    var devScreenTimeoutMs by remember { mutableIntStateOf(DevOptionsHelper.getDevScreenTimeoutMs(context)) }
    var normalLockAfterMs by remember { mutableIntStateOf(DevOptionsHelper.getNormalLockAfterTimeoutMs(context)) }
    var devLockAfterMs by remember { mutableIntStateOf(DevOptionsHelper.getDevLockAfterTimeoutMs(context)) }
    var currentSystemScreenMs by remember(selectedTab) { mutableIntStateOf(DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)) }
    var currentSystemLockMs by remember(selectedTab) { mutableIntStateOf(DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)) }

    val writeSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        canWriteSettings = DevOptionsHelper.canWriteSystemSettings(context)
        if (canWriteSettings && timeoutSyncEnabled) {
            DevOptionsHelper.applyTimeoutSettings(context, devOptionsEnabled)
            currentSystemScreenMs = DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)
            currentSystemLockMs = DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)
        }
    }

    val connectionState by BridgeConnectionService.connectionState.collectAsState()
    val logs by BridgeConnectionService.activityLogs.collectAsState()
    val infraAlerts by InfraNotificationHelper.alerts.collectAsState()

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    var permsGrantedCount by remember {
        mutableIntStateOf(
            requiredPermissions.count {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val allPermsGranted = permsGrantedCount == requiredPermissions.size

    var batteryOptDisabled by remember {
        mutableStateOf(
            context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true
        )
    }

    var isDefaultDialer by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
            } else {
                context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName
            }
        )
    }

    val dialerRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultDialer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName
        }
        statusMessage = if (isDefaultDialer) {
            "Desktop Call Controls & Bluetooth HFP handoff enabled!"
        } else {
            "Default Phone role not granted (live Mute/Hold/Bluetooth controls require it)."
        }
    }

    val simSlots = remember(permsGrantedCount) { SimHelper.getSimSlots(context) }
    val (batteryPct, isCharging) = remember(connectionState) { SimHelper.getBatteryInfo(context) }
    val networkType = remember(connectionState) { SimHelper.getNetworkType(context) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permsGrantedCount = requiredPermissions.count {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        val denied = results.filterValues { !it }.keys
        statusMessage = if (denied.isEmpty()) {
            "All ${requiredPermissions.size} permissions granted."
        } else {
            "${denied.size} permission(s) remaining. On Android 13+, enable 'Allow restricted settings' in App Info."
        }
    }

    val tabs = BridgeTab.entries

    // Confirmation Popups for Reconnect, Pause, and Unpair
    pendingConfirm?.let { action ->
        val (dialogIcon, iconTint, title, message, confirmText, confirmColor) = when (action) {
            ConfirmAction.Reconnect -> DialogSpec(
                icon = Icons.Rounded.Sync,
                tint = AzadBlue,
                title = "Reconnect AzAd Bridge?",
                body = "This will restart the live WebSocket tunnel and refresh your connection to AzAd Platform.",
                confirmLabel = "Reconnect",
                confirmBg = AzadBlue
            )
            ConfirmAction.Pause -> DialogSpec(
                icon = Icons.Rounded.PauseCircle,
                tint = StatusAmber,
                title = "Pause AzAd Bridge?",
                body = "SMS sync, Call Log sync, Click-to-Call, and AzAd Infra push alerts will pause until you reconnect.",
                confirmLabel = "Pause Bridge",
                confirmBg = StatusAmber
            )
            ConfirmAction.Unpair -> DialogSpec(
                icon = Icons.Rounded.LinkOff,
                tint = StatusRed,
                title = "Unpair This Phone?",
                body = "This disconnects ${Build.MODEL} from AzAd Platform. You will need to scan a new pairing QR code to reconnect.",
                confirmLabel = "Unpair",
                confirmBg = StatusRed
            )
        }
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            containerColor = CardBg,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Surface(
                    shape = CircleShape,
                    color = iconTint.copy(alpha = 0.12f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(dialogIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                    }
                }
            },
            title = {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = DarkSlate)
            },
            text = {
                Text(message, style = MaterialTheme.typography.bodySmall, color = MutedText, lineHeight = 19.sp)
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text("Cancel", color = MutedText, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirm = null
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        when (action) {
                            ConfirmAction.Reconnect -> {
                                BridgeConnectionService.start(context)
                                statusMessage = "Reconnecting bridge service…"
                            }
                            ConfirmAction.Pause -> {
                                BridgeConnectionService.stop(context)
                                statusMessage = "Bridge paused."
                            }
                            ConfirmAction.Unpair -> {
                                BridgeConnectionService.stop(context)
                                prefs.clearPairing()
                                isPaired = false
                                statusMessage = "Device unpaired."
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = confirmColor, contentColor = Color.White)
                ) {
                    Text(confirmText, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    Scaffold(
        containerColor = SurfaceBg,
        topBar = {
            Surface(
                color = CardBg,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.azad_bridge_logo),
                            contentDescription = "AzAd Platform Bridge",
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                "AzAd Platform Bridge",
                                style = MaterialTheme.typography.titleMedium,
                                color = DarkSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (isPaired) tabs[selectedTab].label else "Edge Node Setup",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isPaired) {
                            Spacer(Modifier.width(8.dp))
                            StatusPill(connectionState)
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = BorderLight)
                }
            }
        },
        bottomBar = {
            if (isPaired) {
                ModernIconFooter(
                    tabs = tabs,
                    selectedTab = selectedTab,
                    alertCount = infraAlerts.size,
                    onSelect = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = idx
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = statusMessage != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkSlate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { statusMessage = null },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("OK", style = MaterialTheme.typography.labelSmall, color = Color(0xFF93C5FD))
                            }
                        }
                    }
                }
            }

            if (!isPaired) {
                // Modern Pairing Screen
                SectionCard {
                    Text(
                        "Pair with AzAd Platform",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DarkSlate
                    )
                    Text(
                        "Open platform.azad.co → Communications → Devices, tap Pair Another Phone, and scan the QR code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText
                    )

                    Button(
                        onClick = {
                            val scanner = GmsBarcodeScanning.getClient(context)
                            scanner.startScan()
                                .addOnSuccessListener { barcode ->
                                    val raw = barcode.rawValue ?: return@addOnSuccessListener
                                    runCatching {
                                        val json = JSONObject(raw)
                                        apiBase = json.optString("api_base", apiBase)
                                        apiRoutePrefix = json.optString("api_prefix", apiRoutePrefix)
                                        pairingCode = json.getString("pairing_code")
                                        deviceName = json.optString("device_name", deviceName)
                                        statusMessage = "QR scanned! Tap Pair Device to connect."
                                    }.onFailure {
                                        pairingCode = raw
                                    }
                                }
                                .addOnFailureListener { e ->
                                    statusMessage = "QR scan unavailable (${e.message}). Enter pairing code below."
                                }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkSlate, contentColor = Color.White)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan Pairing QR", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    OutlinedTextField(
                        value = apiBase,
                        onValueChange = { apiBase = it },
                        label = { Text("API URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = { pairingCode = it },
                        label = { Text("Pairing Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !busy && pairingCode.isNotBlank(),
                        onClick = {
                            busy = true
                            statusMessage = null
                            scope.launch {
                                val sims = SimHelper.getSimSlots(context)
                                val res = api.pairDevice(apiBase, pairingCode.trim(), deviceName.trim(), sims, apiRoutePrefix)
                                busy = false
                                res.onSuccess {
                                    isPaired = true
                                    selectedTab = 0
                                    statusMessage = "Paired! Starting background bridge…"
                                    BridgeConnectionService.start(context)
                                }.onFailure { err ->
                                    statusMessage = "Pairing error: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (busy) "Pairing…" else "Pair Device", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            } else {
                when (tabs[selectedTab]) {
                    BridgeTab.Home -> {
                        // Modern Dark-Slate Gradient Hero Telemetry Card
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Brush.linearGradient(listOf(HeroStart, HeroEnd)))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            Build.MODEL,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            prefs.apiBaseUrl.removePrefix("https://"),
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (allPermsGranted && batteryOptDisabled) {
                                            Color(0xFF16A34A).copy(alpha = 0.22f)
                                        } else {
                                            Color(0xFFF59E0B).copy(alpha = 0.22f)
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { selectedTab = BridgeTab.Health.ordinal }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (allPermsGranted && batteryOptDisabled) Icons.Rounded.CheckCircle else Icons.Rounded.GppMaybe,
                                                contentDescription = null,
                                                tint = if (allPermsGranted && batteryOptDisabled) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                if (allPermsGranted && batteryOptDisabled) "Ready" else "Health",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (allPermsGranted && batteryOptDisabled) Color(0xFF86EFAC) else Color(0xFFFDE68A)
                                            )
                                        }
                                    }
                                }

                                // Translucent Telemetry Chips
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GlassTelemetryChip(
                                            icon = Icons.Rounded.BatteryChargingFull,
                                            iconTint = Color(0xFF4ADE80),
                                            label = "Battery",
                                            value = "$batteryPct%${if (isCharging) " ⚡" else ""}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        GlassTelemetryChip(
                                            icon = Icons.Rounded.Wifi,
                                            iconTint = Color(0xFF60A5FA),
                                            label = "Network",
                                            value = networkType,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (simSlots.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            simSlots.forEach { sim ->
                                                GlassTelemetryChip(
                                                    icon = Icons.Rounded.SimCard,
                                                    iconTint = if (sim.slot == 0) Color(0xFF34D399) else Color(0xFFA78BFA),
                                                    label = "SIM ${sim.slot + 1}",
                                                    value = sim.carrier,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Reconnect & Pause — both trigger confirmation popup!
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { pendingConfirm = ConfirmAction.Reconnect },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AzadBlue,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reconnect", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { pendingConfirm = ConfirmAction.Pause },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(11.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White.copy(alpha = 0.08f),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.PauseCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pause", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Modern Manual Sync Card
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Manual Sync",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkSlate
                                )
                                Surface(shape = RoundedCornerShape(999.dp), color = AzadBlueLight) {
                                    Text(
                                        "Read-Only",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AzadBlue,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SyncActionButton(
                                    icon = Icons.Rounded.Sms,
                                    accent = AzadBlue,
                                    label = if (syncingAction == "sms") "Syncing…" else "Sync SMS",
                                    loading = syncingAction == "sms",
                                    enabled = syncingAction == null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    syncingAction = "sms"
                                    scope.launch {
                                        val count = SmsHistorySyncer(context, prefs, api).syncAllSms(2000)
                                        statusMessage = "Synced $count SMS messages."
                                        syncingAction = null
                                    }
                                }
                                SyncActionButton(
                                    icon = Icons.Rounded.Call,
                                    accent = StatusGreen,
                                    label = if (syncingAction == "calls") "Syncing…" else "Sync Calls",
                                    loading = syncingAction == "calls",
                                    enabled = syncingAction == null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    syncingAction = "calls"
                                    scope.launch {
                                        val count = CallLogSyncer(context, prefs, api).syncRecentCalls(forceRecentResync = true)
                                        statusMessage = "Synced $count call log(s)."
                                        syncingAction = null
                                    }
                                }
                            }

                            SyncActionButton(
                                icon = Icons.Rounded.ContactPhone,
                                accent = AzadIndigo,
                                label = if (syncingAction == "contacts") "Syncing Contacts & Photos…" else "Sync Contacts & Photos",
                                loading = syncingAction == "contacts",
                                enabled = syncingAction == null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                syncingAction = "contacts"
                                scope.launch {
                                    val syncer = ContactsSyncer(context, prefs, api)
                                    val uploaded = syncer.uploadPhoneContactsDirectory()
                                    statusMessage = "Synced $uploaded contacts & photos to AzAd Platform."
                                    syncingAction = null
                                }
                            }
                        }
                    }

                    BridgeTab.Alerts -> {
                        // Ultra-compact Alert Feed Header + Priority Filter Chips
                        val filteredAlerts = remember(infraAlerts, alertFilter) {
                            when (alertFilter) {
                                "critical" -> infraAlerts.filter { it.priority >= 4 }
                                "warn" -> infraAlerts.filter { it.priority == 3 }
                                "info" -> infraAlerts.filter { it.priority <= 2 }
                                else -> infraAlerts
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    "all" to "All (${infraAlerts.size})",
                                    "critical" to "Crit",
                                    "warn" to "Warn",
                                    "info" to "Info"
                                ).forEach { (key, label) ->
                                    val active = alertFilter == key
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) DarkSlate else CardBg,
                                        border = if (active) null else BorderStroke(1.dp, BorderLight),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { alertFilter = key }
                                    ) {
                                        Text(
                                            label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) Color.White else MutedText,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (infraAlerts.isNotEmpty()) {
                                IconButton(
                                    onClick = { InfraNotificationHelper.clearAll(context) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteSweep,
                                        contentDescription = "Clear all alerts",
                                        tint = MutedText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = CardBg),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            if (filteredAlerts.isEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsNone,
                                        contentDescription = null,
                                        tint = MutedText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        if (infraAlerts.isEmpty()) "Listening for infra.azad.co alerts…" else "No alerts in this filter.",
                                        fontSize = 12.5.sp,
                                        color = MutedText
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    filteredAlerts.forEachIndexed { idx, alert ->
                                        val isExpanded = expandedAlertId == alert.id
                                        val (pBg, pFg) = when {
                                            alert.priority >= 4 -> StatusRedBg to StatusRed
                                            alert.priority == 3 -> StatusAmberBg to StatusAmber
                                            else -> AzadBlueLight to AzadBlue
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedAlertId = if (isExpanded) null else alert.id
                                                }
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            // Thin priority accent bar
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .width(3.dp)
                                                    .height(if (isExpanded) 38.dp else 28.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(pFg)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(1.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                    ) {
                                                        Surface(shape = RoundedCornerShape(4.dp), color = pBg) {
                                                            Text(
                                                                "P${alert.priority}",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = pFg,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                        Text(
                                                            alert.title,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = DarkSlate,
                                                            maxLines = if (isExpanded) 3 else 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        alert.time,
                                                        fontSize = 10.sp,
                                                        color = MutedText,
                                                        maxLines = 1
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        alert.body,
                                                        fontSize = 11.5.sp,
                                                        color = Color(0xFF475569),
                                                        maxLines = if (isExpanded) 6 else 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        alert.source,
                                                        fontSize = 9.5.sp,
                                                        color = MutedText,
                                                        maxLines = 1
                                                    )
                                                }
                                                if (isExpanded && alert.clickUrl != null) {
                                                    Row(
                                                        modifier = Modifier.padding(top = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = AzadBlueLight,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .clickable {
                                                                    runCatching {
                                                                        context.startActivity(
                                                                            Intent(Intent.ACTION_VIEW, Uri.parse(alert.clickUrl))
                                                                        )
                                                                    }
                                                                }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Icon(
                                                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                                                    contentDescription = null,
                                                                    tint = AzadBlue,
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                                Text(
                                                                    "Open in AzAd Infra",
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = AzadBlue
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (idx < filteredAlerts.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color(0xFFF1F5F9),
                                                modifier = Modifier.padding(start = 21.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    BridgeTab.Controls -> {
                        SectionCard {
                            Text(
                                "Bridge Features",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkSlate
                            )
                            ToggleRow(
                                icon = Icons.Rounded.Sms,
                                accent = AzadBlue,
                                label = "Two-way SMS Sync",
                                subtitle = "Send & receive SMS via AzAd Platform",
                                checked = smsEnabled
                            ) {
                                smsEnabled = it
                                prefs.smsSyncEnabled = it
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            ToggleRow(
                                icon = Icons.AutoMirrored.Rounded.PhoneCallback,
                                accent = StatusGreen,
                                label = "Call Log Sync",
                                subtitle = "Auto-log calls to client timelines",
                                checked = callSyncEnabled
                            ) {
                                callSyncEnabled = it
                                prefs.callSyncEnabled = it
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            ToggleRow(
                                icon = Icons.Rounded.ContactPhone,
                                accent = AzadIndigo,
                                label = "Contacts Sync",
                                subtitle = "Read-only upload of directory & photos",
                                checked = contactsSyncEnabled
                            ) {
                                contactsSyncEnabled = it
                                prefs.contactsSyncEnabled = it
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            ToggleRow(
                                icon = Icons.AutoMirrored.Rounded.PhoneForwarded,
                                accent = StatusAmber,
                                label = "Lock-Screen Calling",
                                subtitle = "Dial directly via TelecomManager",
                                checked = autoDial
                            ) {
                                autoDial = it
                                prefs.autoDialDirectly = it
                            }
                        }

                        SectionCard {
                            Text(
                                "Developer Quick Toggle",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DarkSlate
                            )
                            ToggleRow(
                                icon = Icons.Rounded.Code,
                                accent = if (devOptionsEnabled) StatusGreen else MutedText,
                                label = "Developer Options",
                                subtitle = if (hasDevTogglePerm) {
                                    if (devOptionsEnabled) "Enabled (USB Debugging ON)" else "Disabled (banking apps friendly)"
                                } else {
                                    "Grant WRITE_SECURE_SETTINGS via ADB for 1-tap toggle"
                                },
                                checked = devOptionsEnabled
                            ) { next ->
                                val result = DevOptionsHelper.setDevOptionsEnabled(context, next, showToast = true)
                                if (result != null) {
                                    devOptionsEnabled = result
                                    currentSystemScreenMs = DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)
                                    currentSystemLockMs = DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            ToggleRow(
                                icon = Icons.Rounded.Tune,
                                accent = if (timeoutSyncEnabled) AzadBlue else MutedText,
                                label = "Auto Screen Timeout & Lock",
                                subtitle = "Switch screen timeout & lock delay with Dev Options",
                                checked = timeoutSyncEnabled
                            ) { next ->
                                timeoutSyncEnabled = next
                                DevOptionsHelper.setTimeoutSyncEnabled(context, next)
                                currentSystemScreenMs = DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)
                                currentSystemLockMs = DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)
                            }
                            AnimatedVisibility(visible = timeoutSyncEnabled) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                ) {
                                    if (!canWriteSettings) {
                                        OutlinedButton(
                                            onClick = {
                                                writeSettingsLauncher.launch(
                                                    Intent(
                                                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                                        Uri.parse("package:${context.packageName}")
                                                    )
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth().height(40.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, StatusAmber),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = StatusAmberBg,
                                                contentColor = DarkSlate
                                            )
                                        ) {
                                            Icon(Icons.Rounded.GppMaybe, contentDescription = null, tint = StatusAmber, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Allow 'Modify System Settings'", style = MaterialTheme.typography.labelLarge, color = DarkSlate, maxLines = 1)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SurfaceBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "Current: ${DevOptionsHelper.formatDuration(currentSystemScreenMs)} screen  •  ${DevOptionsHelper.formatDuration(currentSystemLockMs)} lock",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedText,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                    TimeoutChipRow(
                                        title = "Normal screen timeout",
                                        options = listOf(15_000, 30_000, 60_000, 120_000, 300_000),
                                        selectedMs = normalScreenTimeoutMs
                                    ) { ms ->
                                        normalScreenTimeoutMs = ms
                                        DevOptionsHelper.setNormalScreenTimeoutMs(context, ms)
                                        currentSystemScreenMs = DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)
                                    }
                                    TimeoutChipRow(
                                        title = "Developer screen timeout",
                                        options = listOf(120_000, 300_000, 600_000, 900_000, 1_800_000),
                                        selectedMs = devScreenTimeoutMs
                                    ) { ms ->
                                        devScreenTimeoutMs = ms
                                        DevOptionsHelper.setDevScreenTimeoutMs(context, ms)
                                        currentSystemScreenMs = DevOptionsHelper.getCurrentSystemScreenTimeoutMs(context)
                                    }
                                    TimeoutChipRow(
                                        title = "Normal lock delay",
                                        options = listOf(0, 5_000, 15_000, 30_000, 60_000, 300_000),
                                        selectedMs = normalLockAfterMs
                                    ) { ms ->
                                        normalLockAfterMs = ms
                                        DevOptionsHelper.setNormalLockAfterTimeoutMs(context, ms)
                                        currentSystemLockMs = DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)
                                    }
                                    TimeoutChipRow(
                                        title = "Developer lock delay",
                                        options = listOf(0, 5_000, 30_000, 60_000, 300_000, 600_000, 1_800_000),
                                        selectedMs = devLockAfterMs
                                    ) { ms ->
                                        devLockAfterMs = ms
                                        DevOptionsHelper.setDevLockAfterTimeoutMs(context, ms)
                                        currentSystemLockMs = DevOptionsHelper.getCurrentLockAfterTimeoutMs(context)
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val mgr = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, DevOptionsWidgetProvider::class.java)
                                    if (mgr.isRequestPinAppWidgetSupported) {
                                        mgr.requestPinAppWidget(provider, null, null)
                                    } else {
                                        statusMessage = "Long-press your Home Screen → Widgets → AzAd Bridge → Dev Options Toggle."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderLight),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = SurfaceBg,
                                    contentColor = DarkSlate
                                )
                            ) {
                                Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, tint = AzadBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add 1-Tap Widget to Home Screen", style = MaterialTheme.typography.labelLarge, color = DarkSlate, maxLines = 1)
                            }
                        }

                        SectionCard {
                            Text(
                                "Device Pairing",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkSlate
                            )
                            Text(
                                "Paired as ${Build.MODEL} → ${prefs.apiBaseUrl.removePrefix("https://")}",
                                fontSize = 12.sp,
                                color = MutedText
                            )
                            OutlinedButton(
                                onClick = { pendingConfirm = ConfirmAction.Unpair },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, StatusRedBg),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = StatusRedBg.copy(alpha = 0.35f),
                                    contentColor = StatusRed
                                )
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unpair This Phone", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }

                    BridgeTab.Health -> {
                        val passedChecks = (if (allPermsGranted) 1 else 0) + (if (batteryOptDisabled) 1 else 0)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = if (passedChecks == 2) StatusGreenBg else StatusAmberBg
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (passedChecks == 2) Icons.Rounded.VerifiedUser else Icons.Rounded.GppMaybe,
                                            contentDescription = null,
                                            tint = if (passedChecks == 2) StatusGreen else StatusAmber,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (passedChecks == 2) "System Healthy ($passedChecks/2)" else "Action Recommended ($passedChecks/2)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DarkSlate
                                    )
                                    Text(
                                        if (passedChecks == 2) "All permissions & background uptime checks passed." else "Complete the checks below for 24/7 reliability.",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF334155)
                                    )
                                }
                            }
                        }

                        SectionCard {
                            StatusChecklistRow(
                                icon = Icons.Rounded.AdminPanelSettings,
                                title = "Runtime Permissions",
                                subtitle = "$permsGrantedCount / ${requiredPermissions.size} granted",
                                ok = allPermsGranted,
                                actionLabel = if (allPermsGranted) "Recheck" else "Grant"
                            ) {
                                permLauncher.launch(requiredPermissions)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            StatusChecklistRow(
                                icon = Icons.Rounded.BatteryChargingFull,
                                title = "Battery Optimization",
                                subtitle = if (batteryOptDisabled) "Unrestricted (keeps bridge awake)" else "Optimized (may sleep in background)",
                                ok = batteryOptDisabled,
                                actionLabel = if (batteryOptDisabled) "Done" else "Disable"
                            ) {
                                val pm = context.getSystemService(PowerManager::class.java)
                                val ignored = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                                batteryOptDisabled = ignored
                                if (!ignored) {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } else {
                                    statusMessage = "Battery optimization is already disabled."
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            StatusChecklistRow(
                                icon = Icons.Rounded.Call,
                                title = "Desktop Call Controls",
                                subtitle = if (isDefaultDialer) "Full mode (Default Phone app)" else "Active with your stock Phone app (Mute/BT/End Call)",
                                ok = true,
                                actionLabel = if (isDefaultDialer) "Full" else "Optional"
                            ) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    val rm = context.getSystemService(RoleManager::class.java)
                                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
                                        dialerRoleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                                    } else {
                                        statusMessage = "Desktop Call Controls are already active."
                                    }
                                } else {
                                    val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                                        putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                                    }
                                    dialerRoleLauncher.launch(intent)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF1F5F9))
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = AzadBlue,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                )
                                Text(
                                    "Disable RCS Chats in Google Messages for contacts you want bridged via standard cellular SMS.",
                                    fontSize = 11.5.sp,
                                    color = MutedText,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    BridgeTab.Activity -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Live Activity Feed",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkSlate
                            )
                            Surface(shape = RoundedCornerShape(999.dp), color = CardBg, border = BorderStroke(1.dp, BorderLight)) {
                                Text(
                                    "${logs.size} events",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MutedText,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = CardBg),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            if (logs.isEmpty()) {
                                Text(
                                    "Connected and listening for SMS, calls & commands.",
                                    fontSize = 12.sp,
                                    color = MutedText,
                                    modifier = Modifier.padding(14.dp)
                                )
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    logs.take(40).forEachIndexed { idx, line ->
                                        val lower = line.lowercase()
                                        val dotColor = when {
                                            lower.contains("error") || lower.contains("fail") || lower.contains("offline") -> StatusRed
                                            lower.contains("connected") || lower.contains("synced") || lower.contains("sent") || lower.contains("acked") -> StatusGreen
                                            lower.contains("push") || lower.contains("alert") -> StatusAmber
                                            else -> AzadBlue
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                line,
                                                fontSize = 11.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = DarkSlate,
                                                lineHeight = 15.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (idx < minOf(logs.size, 40) - 1) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color(0xFFF1F5F9),
                                                modifier = Modifier.padding(start = 24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private data class DialogSpec(
    val icon: ImageVector,
    val tint: Color,
    val title: String,
    val body: String,
    val confirmLabel: String,
    val confirmBg: Color
)

@Composable
private fun ModernIconFooter(
    tabs: List<BridgeTab>,
    selectedTab: Int,
    alertCount: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        color = CardBg,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = BorderLight)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = selectedTab == idx
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = when {
                            pressed -> 0.86f
                            selected -> 1.12f
                            else -> 1.0f
                        },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "tabScale"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) tab.accent.copy(alpha = 0.13f) else Color.Transparent,
                        label = "tabPill"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) tab.accent else MutedText,
                        label = "tabTint"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = false, radius = 26.dp, color = tab.accent),
                                onClick = { onSelect(idx) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .scale(scale)
                                .clip(RoundedCornerShape(14.dp))
                                .background(pillColor)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier.size(27.dp)
                            )
                            if (tab == BridgeTab.Alerts && alertCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(StatusRed)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassTelemetryChip(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 10.sp, color = Color(0xFF94A3B8), maxLines = 1)
                Text(
                    value,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SyncActionButton(
    icon: ImageVector,
    accent: Color,
    label: String,
    loading: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, BorderLight),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceBg,
            contentColor = DarkSlate
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = accent,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = DarkSlate,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun StatusPill(state: String) {
    val (bg, fg) = when {
        state.equals("Online", ignoreCase = true) -> StatusGreenBg to StatusGreen
        state.contains("Connect", ignoreCase = true) -> StatusAmberBg to StatusAmber
        else -> StatusRedBg to StatusRed
    }
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                state,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    accent: Color,
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.11f),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = DarkSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AzadBlue)
        )
    }
}

@Composable
private fun StatusChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ok: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = (if (ok) StatusGreen else StatusAmber).copy(alpha = 0.12f),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (ok) StatusGreen else StatusAmber,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = DarkSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, BorderLight),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkSlate),
            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
        ) {
            Text(actionLabel, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun TimeoutChipRow(
    title: String,
    options: List<Int>,
    selectedMs: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            options.forEach { ms ->
                val selected = ms == selectedMs
                Surface(
                    onClick = { onSelect(ms) },
                    shape = RoundedCornerShape(7.dp),
                    color = if (selected) AzadBlue else SurfaceBg,
                    border = BorderStroke(1.dp, if (selected) AzadBlue else BorderLight)
                ) {
                    Text(
                        DevOptionsHelper.formatDuration(ms),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else DarkSlate,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
