package co.azad.bridge.service

import android.Manifest
import android.content.ContentProviderOperation
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import androidx.core.content.ContextCompat
import co.azad.bridge.data.ApiClient
import co.azad.bridge.data.DevicePrefs
import java.io.ByteArrayOutputStream

/**
 * Strictly READ-ONLY sync of the phone's contacts directory (Google Contacts) into
 * AzAd Platform's separate phone_contacts table for SMS/Call names, photos & search.
 *
 * NEVER writes to or modifies your Android phone's Contacts database, and automatically
 * cleans up any legacy local "AzAd Platform:" RawContacts so mobile contact names stay 100% original.
 */
class ContactsSyncer(
    private val context: Context,
    private val prefs: DevicePrefs,
    private val api: ApiClient
) {
    /**
     * Removes any legacy local RawContacts previously created with a "AzAd Platform:%" note
     * (strictly restricted to ACCOUNT_TYPE IS NULL so Google Contacts are never touched).
     */
    fun purgeAzAdLocalContacts(): Int {
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val canWrite = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!canRead || !canWrite) return 0

        val rawIds = HashSet<Long>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Note.NOTE} LIKE ?",
                arrayOf(ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE, "AzAd Platform:%"),
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                while (cursor.moveToNext()) {
                    if (idx >= 0) rawIds.add(cursor.getLong(idx))
                }
            }
        }

        if (rawIds.isEmpty()) return 0

        var deleted = 0
        for (rawId in rawIds) {
            runCatching {
                val count = context.contentResolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts._ID} = ? AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} IS NULL",
                    arrayOf(rawId.toString())
                )
                if (count > 0) deleted += count
            }
        }
        return deleted
    }

    /**
     * Kept as a safe read-only sync entrypoint: purges any legacy AzAd local contacts
     * and uploads the phone's directory to AzAd Platform without writing to the phonebook.
     */
    suspend fun syncAll(): Int {
        purgeAzAdLocalContacts()
        return uploadPhoneContactsDirectory()
    }

    /**
     * Uploads the phone's full contacts directory (including Google Contacts, thumbnail photos,
     * and Android starred favorites) to AzAd Platform's read-only phone_contacts table.
     */
    suspend fun uploadPhoneContactsDirectory(): Int {
        if (!prefs.isPaired) return 0
        val canRead = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!canRead) return 0

        val seen = HashSet<String>()
        val photoCache = HashMap<String, String?>()

        data class RawPhoneEntry(
            val contactId: Long,
            val name: String,
            val number: String,
            val normalizedKey: String,
            val photoDataUrl: String?,
            val starred: Boolean,
            val isSuperPrimary: Boolean,
            val isPrimary: Boolean,
            val isMobile: Boolean
        )

        val entries = ArrayList<RawPhoneEntry>()

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.STARRED,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.TYPE
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val cidIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
            val starredIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
            val superPrimIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
            val primIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_PRIMARY)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)

            while (cursor.moveToNext()) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim() else null
                val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim() else null
                if (name.isNullOrEmpty() || number.isNullOrEmpty()) continue
                val key = number.replace(Regex("[^0-9+]"), "")
                if (key.length < 7 || !seen.add(key)) continue

                val contactId = if (cidIdx >= 0) cursor.getLong(cidIdx) else key.hashCode().toLong()
                val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx)?.trim() else null
                val photoDataUrl = if (!photoUri.isNullOrEmpty()) {
                    photoCache.getOrPut(photoUri) { loadThumbnailDataUrl(photoUri) }
                } else {
                    null
                }
                val starred = if (starredIdx >= 0) cursor.getInt(starredIdx) == 1 else false
                val isSuperPrimary = if (superPrimIdx >= 0) cursor.getInt(superPrimIdx) == 1 else false
                val isPrimary = if (primIdx >= 0) cursor.getInt(primIdx) == 1 else false
                val phoneType = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                val digits = key.filter { it.isDigit() }
                val looksPkMobile = (digits.startsWith("03") && digits.length == 11) ||
                    (digits.startsWith("923") && digits.length == 12)
                val isMobile = phoneType == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE || looksPkMobile

                entries.add(
                    RawPhoneEntry(
                        contactId = contactId,
                        name = name,
                        number = number,
                        normalizedKey = key,
                        photoDataUrl = photoDataUrl,
                        starred = starred,
                        isSuperPrimary = isSuperPrimary,
                        isPrimary = isPrimary,
                        isMobile = isMobile
                    )
                )
            }
        }

        // For starred contacts with multiple numbers, pick ONLY the single best primary/mobile number as favorite
        val bestFavKeyByContact = HashMap<Long, String>()
        entries.filter { it.starred }.groupBy { it.contactId }.forEach { (cid, list) ->
            val best = list.sortedWith(
                compareByDescending<RawPhoneEntry> { it.isSuperPrimary }
                    .thenByDescending { it.isPrimary }
                    .thenByDescending { it.isMobile }
            ).firstOrNull()
            if (best != null) {
                bestFavKeyByContact[cid] = best.normalizedKey
            }
        }

        var batch = org.json.JSONArray()
        var total = 0
        for (entry in entries) {
            val isFavorite = entry.starred && bestFavKeyByContact[entry.contactId] == entry.normalizedKey
            val item = org.json.JSONObject()
                .put("name", entry.name)
                .put("phone", entry.number)
                .put("is_favorite", isFavorite)
            if (entry.photoDataUrl != null) {
                item.put("photo_data_url", entry.photoDataUrl)
            }

            batch.put(item)
            if (batch.length() >= 50) {
                if (api.uploadPhoneContacts(batch)) total += batch.length()
                batch = org.json.JSONArray()
            }
        }

        if (batch.length() > 0) {
            if (api.uploadPhoneContacts(batch)) total += batch.length()
        }
        return total
    }

    private fun loadThumbnailDataUrl(uriString: String): String? {
        return runCatching {
            val stream = context.contentResolver.openInputStream(Uri.parse(uriString)) ?: return null
            val raw = stream.use { BitmapFactory.decodeStream(it) } ?: return null
            val maxDim = 64
            val scaled = if (raw.width > maxDim || raw.height > maxDim) {
                val scale = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height)
                val w = maxOf(1, (raw.width * scale).toInt())
                val h = maxOf(1, (raw.height * scale).toInt())
                Bitmap.createScaledBitmap(raw, w, h, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else {
                raw
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
            scaled.recycle()
            val bytes = out.toByteArray()
            if (bytes.isEmpty() || bytes.size > 16_000) return null
            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }
}
