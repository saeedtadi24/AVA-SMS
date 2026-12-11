package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract

sealed class OpenContactResult {
    data object OpenedExisting : OpenContactResult()
    data object OpenedAddContact : OpenContactResult()
    data object NonDialableSender : OpenContactResult()
    data object Failed : OpenContactResult()
}

/**
 * Safely opens an existing Android contact profile when the phone number is saved,
 * or launches the system Add-to-Contacts screen when the number is unknown.
 */
object ContactIntentHelper {

    fun openOrAddContact(
        context: Context,
        address: String,
        displayName: String? = null
    ): OpenContactResult {
        val cleanPhone = buildString {
            val normalized = SmartEntityExtractor.normalizeDigitsToLatin(address.trim())
            normalized.forEachIndexed { idx, ch ->
                if (ch.isDigit() || (idx == 0 && ch == '+')) append(ch)
            }
        }
        val digitCount = cleanPhone.count(Char::isDigit)
        if (digitCount < 3) {
            return OpenContactResult.NonDialableSender
        }

        // 1. Try looking up an existing contact by phone number
        val existingUri = lookupContactUri(context, cleanPhone)
        if (existingUri != null) {
            val viewIntent = Intent(Intent.ACTION_VIEW, existingUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(viewIntent) }.isSuccess) {
                return OpenContactResult.OpenedExisting
            }
        }

        // 2. Fallback for unknown numbers: launch system Add-to-Contacts flow
        val insertIntent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, cleanPhone)
            if (!displayName.isNullOrBlank() && displayName != address && displayName != cleanPhone) {
                putExtra(ContactsContract.Intents.Insert.NAME, displayName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(insertIntent) }.isSuccess) {
            return OpenContactResult.OpenedAddContact
        }

        // 3. Secondary fallback: SHOW_OR_CREATE_CONTACT
        val showOrCreateIntent = Intent(
            ContactsContract.Intents.SHOW_OR_CREATE_CONTACT,
            Uri.fromParts("tel", cleanPhone, null)
        ).apply {
            putExtra(ContactsContract.Intents.EXTRA_FORCE_CREATE, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { context.startActivity(showOrCreateIntent) }.isSuccess) {
            OpenContactResult.OpenedAddContact
        } else {
            OpenContactResult.Failed
        }
    }

    private fun lookupContactUri(context: Context, phoneNumber: String): Uri? {
        return runCatching {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup._ID,
                ContactsContract.PhoneLookup.LOOKUP_KEY
            )
            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val contactId = cursor.getLong(0)
                    val lookupKey = cursor.getString(1)
                    if (!lookupKey.isNullOrBlank()) {
                        ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
                    } else {
                        Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId.toString())
                    }
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
