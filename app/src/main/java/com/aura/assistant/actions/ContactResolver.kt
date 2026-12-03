package com.aura.assistant.actions

import android.content.Context
import android.provider.ContactsContract

data class ResolvedContact(
    val id: String,
    val displayName: String,
    val phoneNumber: String
)

class ContactResolver(private val context: Context) {

    fun findContactsByName(query: String): List<ResolvedContact> {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return emptyList()

        val results = mutableListOf<ResolvedContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$cleaned%")

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val seenNumbers = mutableSetOf<String>()

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx)
                val name = cursor.getString(nameIdx) ?: continue
                val number = cursor.getString(numIdx)?.trim() ?: continue
                val normalizedNum = number.replace(Regex("[^+0-9]"), "")
                if (seenNumbers.add("$name:$normalizedNum")) {
                    results.add(ResolvedContact(id, name, number))
                }
            }
        }
        return results
    }
}
