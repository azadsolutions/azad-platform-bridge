package co.azad.bridge.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import co.azad.bridge.data.DevicePrefs

object DialerHelper {

    @SuppressLint("MissingPermission")
    private fun resolvePhoneAccountHandle(
        context: Context,
        telecom: TelecomManager,
        simSlot: Int?
    ): PhoneAccountHandle? {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return null

        val accounts = runCatching { telecom.callCapablePhoneAccounts }.getOrNull().orEmpty()
        if (accounts.isEmpty()) return null

        val targetSlot = (simSlot ?: 0).coerceAtLeast(0)

        // Match via SubscriptionManager (handles both subId-based and iccId-based OEM PhoneAccountHandle IDs)
        val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        val subInfo = runCatching { subMgr?.activeSubscriptionInfoList }
            .getOrNull()
            ?.firstOrNull { it.simSlotIndex == targetSlot }

        if (subInfo != null) {
            val subIdStr = subInfo.subscriptionId.toString()
            val iccId = runCatching { subInfo.iccId }.getOrNull().orEmpty()

            accounts.firstOrNull { h ->
                val id = h.id ?: ""
                id == subIdStr ||
                    (iccId.isNotEmpty() && id.equals(iccId, ignoreCase = true)) ||
                    id.endsWith(subIdStr) ||
                    (iccId.length >= 8 && id.contains(iccId.take(12), ignoreCase = true))
            }?.let { return it }
        }

        // Fallback to slot index order in callCapablePhoneAccounts
        return accounts.getOrNull(targetSlot) ?: accounts.firstOrNull()
    }

    @SuppressLint("MissingPermission")
    fun dial(context: Context, prefs: DevicePrefs, phone: String, simSlot: Int? = null): Result<Unit> = runCatching {
        val cleanPhone = phone.trim()
        require(cleanPhone.isNotEmpty()) { "Phone number is empty" }

        val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

        // Briefly wake the display so the call UI lights up on lock screen
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wl = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "AzAdBridge:ClickToCall"
            )
            wl?.acquire(5_000L)
        }

        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val accountHandle = if (telecom != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            resolvePhoneAccountHandle(context, telecom, simSlot)
        } else null

        // TelecomManager.placeCall() with EXTRA_PHONE_ACCOUNT_HANDLE dials directly on the chosen SIM
        // with NO dual-SIM picker popup and works reliably even when the phone is locked.
        if (canCall && prefs.autoDialDirectly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && telecom != null) {
            val uri = Uri.fromParts("tel", cleanPhone, null)
            val extras = Bundle().apply {
                if (accountHandle != null) {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
                }
            }
            telecom.placeCall(uri, extras)
            return@runCatching
        }

        val action = if (prefs.autoDialDirectly && canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(cleanPhone)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (accountHandle != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
            }
            if (simSlot != null) {
                putExtra("com.android.phone.extra.slot", simSlot)
                putExtra("simSlot", simSlot)
            }
        }
        context.startActivity(intent)
    }
}
