package com.pakcall.ai.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactMatch(
    val displayName: String,
    val phoneNumber: String
)

object ContactLookup {
    fun getDisplayName(context: Context, phoneNumber: String): String {
        if (phoneNumber.isBlank() || phoneNumber == "Unknown") return "Unknown Caller"
        if (!hasContactsPermission(context)) return "Unknown Caller"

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

    fun findContactByName(context: Context, nameQuery: String): ContactMatch? {
        val clean = nameQuery.trim()
        if (clean.isEmpty() || !hasContactsPermission(context)) return null

        return try {
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("%$clean%")
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty()
                    val number = cursor.getString(1).orEmpty()
                    if (number.isNotBlank()) ContactMatch(name, number) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
