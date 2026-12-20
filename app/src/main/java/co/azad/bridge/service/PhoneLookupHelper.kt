package co.azad.bridge.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object PhoneLookupHelper {
    /**
     * Read-only lookup of the contact display name (including Google Contacts)
     * for any phone number on the device.
     */
    fun resolveContactName(context: Context, phone: String?): String? {
        val raw = phone?.trim()
        if (raw.isNullOrEmpty()) return null
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!canRead) return null

        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(raw))
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                } else null
            }
        }.getOrNull()
    }
}
