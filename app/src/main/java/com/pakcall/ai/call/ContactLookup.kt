package com.pakcall.ai.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object ContactLookup {
    fun getDisplayName(context: Context, phoneNumber: String): String {
        if (phoneNumber.isBlank() || phoneNumber == "Unknown") return "Unknown Caller"
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return "Unknown Caller"
        }

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "Unknown Caller"
                } else {
                    "Unknown Caller"
                }
            } ?: "Unknown Caller"
        } catch (_: Exception) {
            "Unknown Caller"
        }
    }
}
